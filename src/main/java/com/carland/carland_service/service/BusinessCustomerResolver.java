package com.carland.carland_service.service;

import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.enums.UserStatus;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.exceptions.UserNotFoundException;
import com.carland.carland_service.messaging.BusinessCustomerEnsurePublisher;
import com.carland.carland_service.repository.BusinessCustomerRepository;
import com.carland.carland_service.repository.CarRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BusinessCustomerResolver {

    private final BusinessCustomerRepository businessCustomerRepository;
    private final BusinessCustomerEnsureService businessCustomerEnsureService;
    private final BusinessCustomerEnsurePublisher businessCustomerEnsurePublisher;
    private final CarRepository carRepository;

    public BusinessCustomer requireOwner(String phoneNumber, String businessUserIdHeader, String acceptLanguage) {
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
                log.warn("[businessOwner] lazy ensure failed | businessUserId={} err={}", businessUserId, ensureEx.toString());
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

    public Car requireCar(Long carId, BusinessCustomer owner, String acceptLanguage) {
        if (carId == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        Car car = carRepository.findByCarIdAndBusinessCustomerId(carId, owner.getId());
        if (car == null) {
            throw new ResourceNotFoundException(MessagesLangValues.CAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        return car;
    }

    public static String appUserId(Car car) {
        if (car.getCustomer() == null || car.getCustomer().getUserId() == null) {
            return null;
        }
        return String.valueOf(car.getCustomer().getUserId());
    }
}
