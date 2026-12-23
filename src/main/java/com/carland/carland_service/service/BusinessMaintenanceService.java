package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.BusinessMaintenanceEditRequest;
import com.carland.carland_service.dto.request.PercentageRequest;
import com.carland.carland_service.dto.response.BusinessMaintenancePageResponse;
import com.carland.carland_service.dto.response.CarServicePercentageResponse;
import com.carland.carland_service.dto.response.PercentageResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.CarRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BusinessMaintenanceService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 20;

    private final BusinessCustomerResolver businessCustomerResolver;
    private final CarService carService;
    private final CarRepository carRepository;
    private final RedisCacheService redisCacheService;
    private final PhotoService photoService;

    public BusinessMaintenancePageResponse listAll(String phoneNumber, String businessUserId, String acceptLanguage,
                                                   Integer page, Integer pageSize) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        int safePage = page == null || page < 0 ? 0 : page;
        int size = pageSize == null || pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        Page<Car> cars = carRepository.findByBusinessCustomerIdOrderByCreatedAtDesc(
                owner.getId(), PageRequest.of(safePage, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        List<PercentageResponse> items = new ArrayList<>();
        for (Car car : cars.getContent()) {
            if (car.getMaintenanceTemplate() == null) {
                items.add(PercentageResponse.builder()
                        .carId(car.getCarId())
                        .vin(car.getVin())
                        .responseList(List.of())
                        .build());
            } else {
                items.add(carService.listMaintenance(car, acceptLanguage));
            }
        }
        return BusinessMaintenancePageResponse.builder()
                .page(safePage)
                .pageSize(size)
                .total(cars.getTotalElements())
                .items(items)
                .build();
    }

    public PercentageResponse list(Long carId, String phoneNumber, String businessUserId, String acceptLanguage) {
        Car car = ownedCar(carId, phoneNumber, businessUserId, acceptLanguage);
        return carService.listMaintenance(car, acceptLanguage);
    }

    public PercentageResponse calculate(Long carId, String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        PercentageResponse response = carService.calculateMaintenance(
                car, BusinessCustomerResolver.appUserId(car), acceptLanguage, false);
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        return response;
    }

    public ResponseEntity<byte[]> icon(Long serviceId, String phoneNumber, String businessUserId, String acceptLanguage) {
        businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        if (serviceId == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        return photoService.getPercentagePhoto(serviceId);
    }

    public ResponseEntity<byte[]> emptyIcon(String phoneNumber, String businessUserId, String acceptLanguage) {
        businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return photoService.getPercentageEmptyPhoto();
    }

    public CarServicePercentageResponse edit(Long carId, Long percentageId, BusinessMaintenanceEditRequest request,
                                             String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        PercentageRequest percentageRequest = PercentageRequest.builder()
                .carId(car.getCarId())
                .percentageId(percentageId)
                .lastServiceDate(request.getLastServiceDate())
                .lastServiceKm(request.getLastServiceKm())
                .lastServiceMile(request.getLastServiceMile())
                .nextServiceDate(request.getNextServiceDate())
                .nextServiceKm(request.getNextServiceKm())
                .nextServiceMile(request.getNextServiceMile())
                .build();
        CarServicePercentageResponse response = carService.editMaintenance(
                car, percentageRequest, BusinessCustomerResolver.appUserId(car), acceptLanguage);
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        return response;
    }

    private Car ownedCar(Long carId, String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
    }
}
