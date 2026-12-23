package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.CarDriveTypeRequest;
import com.carland.carland_service.dto.request.CarTransmissionVariantRequest;
import com.carland.carland_service.dto.request.TimingBeltChoiceRequest;
import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.dto.response.LabeledOptionResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.enums.CarDriveType;
import com.carland.carland_service.enums.CarTransmissionVariant;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.enums.TimingBeltChoice;
import com.carland.carland_service.exceptions.AlreadyExistsException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.service.technicalprofile.CarTechnicalProfileService;
import com.carland.carland_service.service.technicalprofile.KiaBrand;
import com.carland.carland_service.service.technicalprofile.KiaPercentageProfileService;
import com.carland.carland_service.service.technicalprofile.TechnicalProfileOptions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BusinessTechnicalProfileService {

    private final BusinessCustomerResolver businessCustomerResolver;
    private final CarTechnicalProfileService carTechnicalProfileService;
    private final KiaPercentageProfileService kiaPercentageProfileService;
    private final BusinessCarService businessCarService;
    private final CarRepository carRepository;
    private final RedisCacheService redisCacheService;

    public List<LabeledOptionResponse> driveTypes(String acceptLanguage) {
        return carTechnicalProfileService.driveTypeOptions(acceptLanguage);
    }

    public List<LabeledOptionResponse> transmissionVariants(String acceptLanguage) {
        return carTechnicalProfileService.transmissionVariantOptions(acceptLanguage);
    }

    public List<LabeledOptionResponse> timingBeltChoices(String acceptLanguage) {
        return carTechnicalProfileService.timingBeltChoiceOptions(acceptLanguage);
    }

    @Transactional
    public CarResponse setDriveType(CarDriveTypeRequest request, String phoneNumber, String businessUserId,
                                    String acceptLanguage) {
        if (request == null || request.getCarId() == null
                || request.getDriveType() == null || request.getDriveType().isBlank()) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(request.getCarId(), owner, acceptLanguage);
        if (!KiaBrand.isKia(car.getBrand())) {
            throw new MissingFieldException("drive type is only for Kia cars");
        }
        if (car.getDriveType() != null && !car.getDriveType().isBlank()) {
            throw new AlreadyExistsException("drive type already set");
        }
        CarDriveType driveType;
        try {
            driveType = CarDriveType.fromStored(request.getDriveType());
        } catch (RuntimeException e) {
            throw new MissingFieldException("invalid driveType");
        }
        if (driveType == null) {
            throw new MissingFieldException("invalid driveType");
        }
        car.setDriveType(driveType.name());
        carRepository.save(car);
        kiaPercentageProfileService.applyDriveType(car, driveType);
        evictLists(owner, car);
        CarResponse response = businessCarService.carResponse(car, owner.getId(), acceptLanguage);
        response.setInfo(TechnicalProfileOptions.driveTypeSelectedInfo(driveType, acceptLanguage));
        return response;
    }

    @Transactional
    public CarResponse setTransmissionVariant(CarTransmissionVariantRequest request, String phoneNumber,
                                              String businessUserId, String acceptLanguage) {
        if (request == null || request.getCarId() == null
                || request.getTransmissionVariant() == null || request.getTransmissionVariant().isBlank()) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(request.getCarId(), owner, acceptLanguage);
        if (!KiaBrand.isKia(car.getBrand())) {
            throw new MissingFieldException("transmission variant is only for Kia cars");
        }
        if (car.getTransmissionVariant() != null && !car.getTransmissionVariant().isBlank()) {
            throw new AlreadyExistsException("transmission variant already set");
        }
        CarTransmissionVariant variant;
        try {
            variant = CarTransmissionVariant.fromStored(request.getTransmissionVariant());
        } catch (RuntimeException e) {
            throw new MissingFieldException("invalid transmissionVariant");
        }
        if (variant == null) {
            throw new MissingFieldException("invalid transmissionVariant");
        }
        car.setTransmissionVariant(variant.name());
        carRepository.save(car);
        kiaPercentageProfileService.applyTransmissionVariant(car, variant);
        evictLists(owner, car);
        return businessCarService.carResponse(car, owner.getId(), acceptLanguage);
    }

    @Transactional
    public CarResponse setTimingBeltChoice(TimingBeltChoiceRequest request, String phoneNumber,
                                           String businessUserId, String acceptLanguage) {
        if (request == null || request.getCarId() == null
                || request.getTimingBeltChoice() == null || request.getTimingBeltChoice().isBlank()) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(request.getCarId(), owner, acceptLanguage);
        if (car.getTimingBeltChoice() != null && !car.getTimingBeltChoice().isBlank()) {
            throw new AlreadyExistsException("timing belt choice already set");
        }
        TimingBeltChoice choice;
        try {
            choice = TimingBeltChoice.fromStored(request.getTimingBeltChoice());
        } catch (RuntimeException e) {
            throw new MissingFieldException("invalid timingBeltChoice");
        }
        if (choice == null) {
            throw new MissingFieldException("invalid timingBeltChoice");
        }
        car.setTimingBeltChoice(choice.name());
        carRepository.save(car);
        kiaPercentageProfileService.applyTimingBeltChoice(car, choice);
        evictLists(owner, car);
        return businessCarService.carResponse(car, owner.getId(), acceptLanguage);
    }

    private void evictLists(BusinessCustomer owner, Car car) {
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        String appUserId = BusinessCustomerResolver.appUserId(car);
        if (appUserId != null) {
            redisCacheService.evictCarListAfterCommit(appUserId);
        }
    }
}
