package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.CascoRequestBody;
import com.carland.carland_service.dto.response.CascoRequestResponse;
import com.carland.carland_service.dto.response.VisitHistoryItemResponse;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.CascoRequest;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CascoRequestRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.util.PlateNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * tr: Seçilmiş avtomobilin kasko sorğusu. Yalnız o carId-nin sahibi göndərə bilər.
 *     Məktub saxlandıqdan sonra gedir; Redis yazılmır.
 * en: Casco request for the chosen car. Only that car's owner can send it.
 *     The letter goes after the row is saved; Redis is not written.
 */
@Service
@RequiredArgsConstructor
public class CascoRequestService {

    private final CustomerRepository customerRepository;
    private final CarRepository carRepository;
    private final ColorRepository colorRepository;
    private final CascoRequestRepository cascoRequestRepository;
    private final VisitHistoryService visitHistoryService;
    private final CascoRequestMailService cascoRequestMailService;

    @Transactional
    public CascoRequestResponse create(CascoRequestBody body, Long customerUserId, String acceptLanguage) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        if (body == null || body.getCarId() == null) {
            throw MissingFieldException.required("carId");
        }
        Customer customer = customerRepository.findByUserId(customerUserId);
        if (customer == null) {
            throw new ResourceNotFoundException("customer not found");
        }
        Car car = carRepository.findByCarIdAndCustomer(body.getCarId(), customer);
        if (car == null) {
            throw new ResourceNotFoundException("car not found");
        }

        String lang = langOf(acceptLanguage);
        List<VisitHistoryItemResponse> visits = visitHistoryService.listStoredByCar(car, lang);
        CascoRequest saved = savePending(customer, car);
        CascoRequestMailService.Notice notice = notice(saved, customer, car, visits, lang);
        boolean mailed = cascoRequestMailService.send(notice);
        CascoRequest done = mark(saved.getId(), mailed);
        return response(done, lang);
    }

    CascoRequest savePending(Customer customer, Car car) {
        CascoRequest row = CascoRequest.builder()
                .customerUserId(customer.getUserId())
                .carId(car.getCarId())
                .requestType(CascoRequest.TYPE_RENEWAL)
                .status(CascoRequest.PENDING)
                .customerName(customer.getName())
                .customerSurname(customer.getSurname())
                .customerPhone(customer.getPhoneNumber())
                .customerMail(customer.getMail())
                .vin(car.getVin())
                .plateNumber(car.getPlateNumber())
                .brand(car.getBrand())
                .model(car.getModel())
                .build();
        return cascoRequestRepository.save(row);
    }

    CascoRequest mark(Long id, boolean mailed) {
        CascoRequest row = cascoRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("casco request not found"));
        row.setStatus(mailed ? CascoRequest.SENT : CascoRequest.MAIL_FAILED);
        row.setMailedAt(LocalDateTime.now());
        if (!mailed) {
            row.setMailError("mail send failed");
        }
        return cascoRequestRepository.save(row);
    }

    private CascoRequestMailService.Notice notice(
            CascoRequest saved,
            Customer customer,
            Car car,
            List<VisitHistoryItemResponse> visits,
            String lang
    ) {
        return new CascoRequestMailService.Notice(
                saved.getId(),
                saved.getCreatedAt(),
                customer.getUserId(),
                customer.getName(),
                customer.getSurname(),
                customer.getPhoneNumber(),
                customer.getMail(),
                customer.getPin(),
                customer.getGender(),
                PlateNumbers.format(car.getPlateNumber()),
                car.getVin(),
                car.getBrand(),
                car.getModel(),
                car.getModelYear() == null ? null : String.valueOf(car.getModelYear()),
                colorName(car, lang),
                car.getEngineType(),
                car.getEngineVolume() == null ? null : car.getEngineVolume() + " sm³",
                car.getTransmissionType(),
                car.getBodyType(),
                mileage(car),
                car.getDriveType(),
                car.getTransmissionVariant(),
                timingBelt(car.getTimingBeltChoice()),
                visits
        );
    }

    private String colorName(Car car, String lang) {
        if (car.getColorId() != null) {
            Color color = colorRepository.findByColorId(car.getColorId());
            if (color != null) {
                return color.nameForLang(lang);
            }
        }
        return car.getIddaColor();
    }

    static String mileage(Car car) {
        if (car == null) {
            return null;
        }
        String unit = car.getAddCarMileageUnit();
        if (unit != null && "MILE".equalsIgnoreCase(unit.trim()) && car.getMileageMile() != null) {
            return car.getMileageMile() + " mil";
        }
        if (car.getMileage() != null) {
            return car.getMileage() + " km";
        }
        if (car.getMileageMile() != null) {
            return car.getMileageMile() + " mil";
        }
        return null;
    }

    static String timingBelt(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toUpperCase()) {
            case "BELT" -> "Kəmər";
            case "CHAIN" -> "Zəncir";
            default -> raw.trim();
        };
    }

    static String langOf(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return "az";
        }
        String key = acceptLanguage.trim().toLowerCase();
        if (key.startsWith("en")) {
            return "en";
        }
        if (key.startsWith("ru")) {
            return "ru";
        }
        return "az";
    }

    static CascoRequestResponse response(CascoRequest row, String lang) {
        boolean sent = CascoRequest.SENT.equals(row.getStatus());
        return CascoRequestResponse.builder()
                .id(row.getId())
                .carId(row.getCarId())
                .status(row.getStatus())
                .message(sent ? success(lang) : fail(lang))
                .build();
    }

    private static String success(String lang) {
        if ("en".equals(lang)) {
            return "Casco request sent.";
        }
        if ("ru".equals(lang)) {
            return "Запрос на каско отправлен.";
        }
        return "Kasko sorğusu göndərildi.";
    }

    private static String fail(String lang) {
        if ("en".equals(lang)) {
            return "Casco request was saved, but the e-mail was not sent.";
        }
        if ("ru".equals(lang)) {
            return "Запрос на каско сохранён, но письмо не отправлено.";
        }
        return "Kasko sorğusu saxlanıldı, e-mail göndərilmədi.";
    }
}
