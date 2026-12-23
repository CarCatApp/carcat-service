package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.BusinessCarEditRequest;
import com.carland.carland_service.dto.request.BusinessCarMileageRequest;
import com.carland.carland_service.dto.request.BusinessCarRequest;
import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.CustomerServiceRecord;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.entity.MaintenanceTemplate;
import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.entity.ServiceEntity;
import com.carland.carland_service.enums.BodyTypeTranslation;
import com.carland.carland_service.enums.EngineTypeTranslation;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.enums.PercentageStatus;
import com.carland.carland_service.enums.TimingBeltChoice;
import com.carland.carland_service.enums.UserStatus;
import com.carland.carland_service.exceptions.AlreadyExistsException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.exceptions.UserNotFoundException;
import com.carland.carland_service.messaging.BusinessCustomerEnsurePublisher;
import com.carland.carland_service.repository.BusinessCustomerRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CustomerServiceRecordRepository;
import com.carland.carland_service.repository.EngineTypeRepository;
import com.carland.carland_service.repository.MaintenanceTemplateRepository;
import com.carland.carland_service.repository.PercentageRepository;
import com.carland.carland_service.service.technicalprofile.KiaBrand;
import com.carland.carland_service.service.technicalprofile.KiaPercentageProfileService;
import com.carland.carland_service.util.PlateNumbers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BusinessCarService {

    private final CarRepository carRepository;
    private final BusinessCustomerRepository businessCustomerRepository;
    private final BusinessCustomerEnsureService businessCustomerEnsureService;
    private final BusinessCustomerEnsurePublisher businessCustomerEnsurePublisher;
    private final ColorRepository colorRepository;
    private final EngineTypeRepository engineTypeRepository;
    private final MaintenanceTemplateRepository maintenanceTemplateRepository;
    private final PercentageRepository percentageRepository;
    private final CustomerServiceRecordRepository customerServiceRecordRepository;
    private final KiaPercentageProfileService kiaPercentageProfileService;
    private final RedisCacheService redisCacheService;
    private final CarService carService;

    public CarResponse checkVin(String vin, String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
        requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);
        Car car = carRepository.findByVin(vin);
        if (car != null && car.getBusinessCustomer() != null) {
            throw new AlreadyExistsException(MessagesLangValues.CAR_ALREADY_EXISTS.getMessageByLang(acceptLanguage));
        }
        if (car != null) {
            return toResponse(car, null, acceptLanguage, "fromDb");
        }
        CarResponse response = carService.checkVin(vin, acceptLanguage);
        response.setFromIdda(null);
        response.setIddaColor(null);
        response.setIddaProvidedFields(null);
        response.setIddaStatusCode(null);
        response.setIddaStatusName(null);
        response.setIddaStatusMessage(null);
        return response;
    }

    public List<CarResponse> list(String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
        BusinessCustomer owner = requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);
        List<Car> cars = carRepository.findByBusinessCustomerIdOrderByCreatedAtDesc(owner.getId());
        if (cars == null || cars.isEmpty()) {
            throw new ResourceNotFoundException(MessagesLangValues.CAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        return cars.stream().map(car -> toResponse(car, owner.getId(), acceptLanguage, "null")).toList();
    }

    @Transactional
    public CarResponse editDetails(Long carId, BusinessCarEditRequest request, String phoneNumber,
                                   String businessUserIdHeader, String acceptLanguage) {
        BusinessCustomer owner = requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);
        Car car = requireBusinessCar(carId, owner, acceptLanguage);
        applyEdit(car, request, acceptLanguage);
        car.setUpdatedAt(LocalDateTime.now());
        carRepository.save(car);
        evictLists(owner, car);
        return toResponse(car, owner.getId(), acceptLanguage, "null");
    }

    @Transactional
    public CarResponse remove(Long carId, String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
        BusinessCustomer owner = requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);
        Car car = requireBusinessCar(carId, owner, acceptLanguage);
        car.setBusinessCustomer(null);
        car.setUpdatedAt(LocalDateTime.now());
        carRepository.save(car);
        evictLists(owner, car);
        return CarResponse.builder()
                .carId(car.getCarId())
                .message(MessagesLangValues.SUCCESS.getMessageByLang(acceptLanguage))
                .build();
    }

    @Transactional
    public CarResponse updateMileage(BusinessCarMileageRequest request, String phoneNumber,
                                     String businessUserIdHeader, String acceptLanguage) {
        BusinessCustomer owner = requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);
        Car car = carRepository.findByVinAndBusinessCustomerId(request.getVin().trim(), owner.getId());
        if (car == null) {
            throw new ResourceNotFoundException(MessagesLangValues.CAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        CarMileage.writtenByCustomer(car, DistanceUnits.requireOne(
                request.getMileage(), request.getMileageMile(),
                MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage)));
        car.setUpdatedAt(LocalDateTime.now());
        carRepository.save(car);
        evictLists(owner, car);
        return toResponse(car, owner.getId(), acceptLanguage, "null");
    }

    public List<Color> colors(String acceptLanguage) {
        return carService.getColors(acceptLanguage);
    }

    @Transactional
    public CarResponse add(BusinessCarRequest carRequest, String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
        String vin = carRequest.getVin().trim();
        String plateNumber = carRequest.getPlateNumber().trim();
        BusinessCustomer owner = requireOwner(phoneNumber, businessUserIdHeader, acceptLanguage);

        if (carRequest.getColorId() != null && colorRepository.findByColorId(carRequest.getColorId()) == null) {
            throw new ResourceNotFoundException(MessagesLangValues.COLOR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }

        DistanceUnits.requireOne(
                carRequest.getMileage(), carRequest.getMileageMile(),
                MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        Car existingCar = carRepository.findByVin(vin);
        if (existingCar != null && existingCar.getBusinessCustomer() != null) {
            throw new AlreadyExistsException(MessagesLangValues.CAR_ALREADY_EXISTS.getMessageByLang(acceptLanguage));
        }
        if (existingCar != null) {
            existingCar.setBusinessCustomer(owner);
            applyRequest(existingCar, carRequest, plateNumber, acceptLanguage);
            carRepository.save(existingCar);
            redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
            if (existingCar.getCustomer() != null && existingCar.getCustomer().getUserId() != null) {
                redisCacheService.evictCarListAfterCommit(String.valueOf(existingCar.getCustomer().getUserId()));
            }
            log.info("[businessAddCar] linked ownerless carId={} businessCustomerId={}", existingCar.getCarId(), owner.getId());
            return toResponse(existingCar, owner.getId(), acceptLanguage, "fromDb");
        }

        DistanceUnits.Distance distance = DistanceUnits.requireOne(
                carRequest.getMileage(), carRequest.getMileageMile(),
                MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        EngineType engineType = engineTypeRepository.findByEngineTypeId(carRequest.getEngineTypeId());
        if (engineType == null) {
            throw new ResourceNotFoundException(MessagesLangValues.ENGINE_TYPE_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        MaintenanceTemplate maintenanceTemplate = maintenanceTemplateRepository.findByEngineType(engineType).orElse(null);
        List<ServiceEntity> templateServices = maintenanceTemplate == null ? null : maintenanceTemplate.getServices();
        if (maintenanceTemplate == null || templateServices == null || templateServices.isEmpty()) {
            throw new ResourceNotFoundException(MessagesLangValues.TEMPLATE_NOT_FOUND.getMessageByLang(acceptLanguage));
        }

        Car newCar = Car.builder()
                .vin(vin)
                .plateNumber(plateNumber)
                .brand(carRequest.getBrand())
                .isKia(KiaBrand.isKia(carRequest.getBrand()))
                .isHyundai(KiaBrand.isHyundai(carRequest.getBrand()))
                .model(carRequest.getModel())
                .modelYear(carRequest.getModelYear())
                .engineType(engineType.getEngineType())
                .engineTypeId(engineType.getEngineTypeId())
                .engineVolume(carRequest.getEngineVolume())
                .transmissionType(carRequest.getTransmissionType())
                .bodyType(carRequest.getBodyType())
                .mileage(distance.km())
                .mileageMile(distance.mile())
                .addCarMileageUnit(distance.unit().name())
                .lastMileageUpdateAt(LocalDateTime.now(CarMileage.BAKU))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .customer(null)
                .businessCustomer(owner)
                .maintenanceTemplate(maintenanceTemplate)
                .colorId(carRequest.getColorId())
                .vinProvidedFields(carRequest.getVinProvidedFields())
                .path(Car.PATH_VIN)
                .build();

        try {
            carRepository.save(newCar);
        } catch (DataIntegrityViolationException e) {
            String cause = e.getMostSpecificCause().getMessage();
            boolean plateClash = cause != null && cause.toLowerCase().contains("plate");
            throw new AlreadyExistsException(plateClash
                    ? MessagesLangValues.PLATE_NUMBER_ALREADY_EXISTS.getMessageByLang(acceptLanguage)
                    : MessagesLangValues.CAR_ALREADY_EXISTS.getMessageByLang(acceptLanguage));
        }

        List<Percentage> percentagesToCreate = new ArrayList<>(templateServices.size());
        List<CustomerServiceRecord> recordsToCreate = new ArrayList<>(templateServices.size());
        for (ServiceEntity serviceEntity : templateServices) {
            if (serviceEntity == null || serviceEntity.getServiceName() == null || serviceEntity.getServiceName().isBlank()) {
                throw new ResourceNotFoundException(MessagesLangValues.TEMPLATE_NOT_FOUND.getMessageByLang(acceptLanguage));
            }
            percentagesToCreate.add(Percentage.builder()
                    .intervalKm(serviceEntity.getIntervalKm())
                    .intervalMile(serviceEntity.getIntervalMile() != null
                            ? serviceEntity.getIntervalMile()
                            : DistanceUnits.kmToMile(serviceEntity.getIntervalKm()))
                    .intervalMonth(serviceEntity.getIntervalMonth())
                    .serviceName(serviceEntity.getServiceName())
                    .serviceNameAz(serviceEntity.getNameAz())
                    .serviceNameEn(serviceEntity.getNameEn())
                    .serviceNameRu(serviceEntity.getNameRu())
                    .actionType(serviceEntity.getActionType())
                    .serviceId(serviceEntity.getId())
                    .important(serviceEntity.isImportant())
                    .status(PercentageStatus.CREATED.name())
                    .carId(newCar.getCarId())
                    .build());
            recordsToCreate.add(CustomerServiceRecord.builder()
                    .serviceName(serviceEntity.getServiceName())
                    .serviceNameAz(serviceEntity.getNameAz())
                    .serviceNameEn(serviceEntity.getNameEn())
                    .serviceNameRu(serviceEntity.getNameRu())
                    .actionType(serviceEntity.getActionType())
                    .serviceId(serviceEntity.getId())
                    .car(newCar)
                    .build());
        }
        percentageRepository.saveAll(percentagesToCreate);
        customerServiceRecordRepository.saveAll(recordsToCreate);
        kiaPercentageProfileService.bootstrapAfterAdd(newCar);
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        log.info("[businessAddCar] created carId={} vin={} businessCustomerId={}", newCar.getCarId(), vin, owner.getId());
        return toResponse(newCar, owner.getId(), acceptLanguage, "fromDecoderTool");
    }

    private BusinessCustomer requireOwner(String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
        if (phoneNumber == null || phoneNumber.isBlank()
                || businessUserIdHeader == null || businessUserIdHeader.isBlank()) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        Long businessUserId;
        try {
            businessUserId = Long.valueOf(businessUserIdHeader.trim());
        } catch (NumberFormatException e) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        String phone = phoneNumber.trim();
        BusinessCustomer owner = businessCustomerRepository.findByBusinessUserIdAndPhoneNumberAndStatus(
                businessUserId, phone, UserStatus.ACTIVE.name());
        if (owner == null) {
            try {
                businessCustomerEnsureService.ensure(businessUserId, phone, null, null, acceptLanguage);
            } catch (Exception ensureEx) {
                log.warn("[businessAddCar] lazy ensure failed | businessUserId={} err={}", businessUserId, ensureEx.toString());
            }
            owner = businessCustomerRepository.findByBusinessUserIdAndPhoneNumberAndStatus(
                    businessUserId, phone, UserStatus.ACTIVE.name());
        }
        if (owner == null) {
            businessCustomerEnsurePublisher.publish(businessUserId, phone, null, null, acceptLanguage);
            throw new UserNotFoundException(MessagesLangValues.USER_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        return owner;
    }

    private Car requireBusinessCar(Long carId, BusinessCustomer owner, String acceptLanguage) {
        Car car = carRepository.findByCarIdAndBusinessCustomerId(carId, owner.getId());
        if (car == null) {
            throw new ResourceNotFoundException(MessagesLangValues.CAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        return car;
    }

    private void evictLists(BusinessCustomer owner, Car car) {
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        if (car.getCustomer() != null && car.getCustomer().getUserId() != null) {
            redisCacheService.evictCarListAfterCommit(String.valueOf(car.getCustomer().getUserId()));
        }
    }

    private void applyEdit(Car car, BusinessCarEditRequest request, String acceptLanguage) {
        String brand = text(request.getBrand());
        if (brand != null) {
            car.setBrand(brand);
            car.setIsKia(KiaBrand.isKia(brand));
            car.setIsHyundai(KiaBrand.isHyundai(brand));
        }
        String model = text(request.getModel());
        if (model != null) {
            car.setModel(model);
        }
        String plateNumber = text(request.getPlateNumber());
        if (plateNumber != null) {
            car.setPlateNumber(plateNumber);
        }
        if (request.getModelYear() != null) {
            car.setModelYear(request.getModelYear());
        }
        if (request.getColorId() != null) {
            if (colorRepository.findByColorId(request.getColorId()) == null) {
                throw new ResourceNotFoundException(MessagesLangValues.COLOR_NOT_FOUND.getMessageByLang(acceptLanguage));
            }
            car.setColorId(request.getColorId());
        }
        if (request.getEngineTypeId() != null) {
            EngineType engineType = engineTypeRepository.findByEngineTypeId(request.getEngineTypeId());
            if (engineType == null) {
                throw new ResourceNotFoundException(MessagesLangValues.ENGINE_TYPE_NOT_FOUND.getMessageByLang(acceptLanguage));
            }
            car.setEngineType(engineType.getEngineType());
            car.setEngineTypeId(engineType.getEngineTypeId());
        }
        if (request.getEngineVolume() != null) {
            car.setEngineVolume(request.getEngineVolume());
        }
        String transmissionType = text(request.getTransmissionType());
        if (transmissionType != null) {
            car.setTransmissionType(transmissionType);
        }
        String bodyType = text(request.getBodyType());
        if (bodyType != null) {
            car.setBodyType(bodyType);
        }
        DistanceUnits.Distance editDistance = DistanceUnits.optionalOne(
                request.getMileage(), request.getMileageMile(),
                MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        if (editDistance != null) {
            CarMileage.writtenByCustomer(car, editDistance);
        }
    }

    private static String text(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void applyRequest(Car car, BusinessCarRequest carRequest, String plateNumber, String acceptLanguage) {
        EngineType engineType = engineTypeRepository.findByEngineTypeId(carRequest.getEngineTypeId());
        if (engineType == null) {
            throw new ResourceNotFoundException(MessagesLangValues.ENGINE_TYPE_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        car.setPlateNumber(plateNumber);
        if (carRequest.getBrand() != null && !carRequest.getBrand().isBlank()) {
            car.setBrand(carRequest.getBrand());
            car.setIsKia(KiaBrand.isKia(carRequest.getBrand()));
            car.setIsHyundai(KiaBrand.isHyundai(carRequest.getBrand()));
        }
        if (carRequest.getModel() != null && !carRequest.getModel().isBlank()) {
            car.setModel(carRequest.getModel());
        }
        if (carRequest.getModelYear() != null) {
            car.setModelYear(carRequest.getModelYear());
        }
        if (carRequest.getColorId() != null) {
            car.setColorId(carRequest.getColorId());
        }
        if (car.getCustomer() == null) {
            car.setIddaColor(null);
            car.setFromIdda(null);
            car.setIddaProvidedFields(null);
            car.setPath(Car.PATH_VIN);
        }
        CarMileage.writtenByCustomer(car, DistanceUnits.requireOne(
                carRequest.getMileage(), carRequest.getMileageMile(),
                MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage)));
        car.setEngineType(engineType.getEngineType());
        car.setEngineTypeId(engineType.getEngineTypeId());
        if (carRequest.getEngineVolume() != null) {
            car.setEngineVolume(carRequest.getEngineVolume());
        }
        if (carRequest.getTransmissionType() != null) {
            car.setTransmissionType(carRequest.getTransmissionType());
        }
        if (carRequest.getBodyType() != null) {
            car.setBodyType(carRequest.getBodyType());
        }
        if (carRequest.getVinProvidedFields() != null) {
            car.setVinProvidedFields(carRequest.getVinProvidedFields());
        }
        car.setUpdatedAt(LocalDateTime.now());
    }

    public CarResponse carResponse(Car car, Long businessCustomerId, String acceptLanguage) {
        return toResponse(car, businessCustomerId, acceptLanguage, "null");
    }

    private CarResponse toResponse(Car car, Long businessCustomerId, String acceptLanguage, String resource) {
        Color color = car.getColorId() == null ? null : colorRepository.findByColorId(car.getColorId());
        return CarResponse.builder()
                .carId(car.getCarId())
                .businessCustomerId(businessCustomerId)
                .vin(car.getVin())
                .plateNumber(PlateNumbers.format(car.getPlateNumber()))
                .brand(car.getBrand())
                .model(car.getModel())
                .modelYear(car.getModelYear())
                .color(color == null ? null : color.nameForLang(acceptLanguage))
                .colorId(car.getColorId())
                .engineType(EngineTypeTranslation.translate(car.getEngineType(), acceptLanguage))
                .engineTypeId(car.getEngineTypeId())
                .engineVolume(car.getEngineVolume())
                .transmissionType(car.getTransmissionType())
                .mileage(car.getMileage())
                .mileageMile(car.getMileageMile())
                .addCarMileageUnit(car.getAddCarMileageUnit())
                .distanceUnits(true)
                .updatedAt(car.getUpdatedAt())
                .createdAt(car.getCreatedAt())
                .bodyType(BodyTypeTranslation.translate(car.getBodyType(), acceptLanguage))
                .message(MessagesLangValues.SUCCESS.getMessageByLang(acceptLanguage))
                .vinProvidedFields(car.getVinProvidedFields())
                .resource(resource)
                .isKia(Boolean.TRUE.equals(car.getIsKia()))
                .isHyundai(Boolean.TRUE.equals(car.getIsHyundai()))
                .driveIsSet(car.getDriveType() != null && !car.getDriveType().isBlank())
                .driveType(blankToNull(car.getDriveType()))
                .transmissionVariantIsSet(car.getTransmissionVariant() != null
                        && !car.getTransmissionVariant().isBlank())
                .transmissionVariant(blankToNull(car.getTransmissionVariant()))
                .timingBeltChoiceIsSet(car.getTimingBeltChoice() != null
                        && !car.getTimingBeltChoice().isBlank())
                .hasTimingBelt(hasTimingBeltFlag(car.getTimingBeltChoice()))
                .build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Boolean hasTimingBeltFlag(String timingBeltChoice) {
        TimingBeltChoice choice = TimingBeltChoice.fromStored(timingBeltChoice);
        if (choice == null) {
            return null;
        }
        return choice == TimingBeltChoice.BELT;
    }
}
