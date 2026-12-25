package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.VisitHistoryResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import org.springframework.stereotype.Service;

@Service
public class BusinessServiceHistoryService {

    private final BusinessCustomerResolver businessCustomerResolver;
    private final VisitHistoryService visitHistoryService;

    public BusinessServiceHistoryService(
            BusinessCustomerResolver businessCustomerResolver,
            VisitHistoryService visitHistoryService) {
        this.businessCustomerResolver = businessCustomerResolver;
        this.visitHistoryService = visitHistoryService;
    }

    public VisitHistoryResponse history(Long carId, String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        return visitHistoryService.getServiceHistoryForCar(car, acceptLanguage);
    }
}
