package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.GeneratePhotoResponse;
import com.carland.carland_service.dto.response.PhotoResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class BusinessPhotoService {

    private final BusinessCustomerResolver businessCustomerResolver;
    private final PhotoService photoService;
    private final RedisCacheService redisCacheService;

    public GeneratePhotoResponse generateCarPhoto(Long carId, String phoneNumber, String businessUserId,
                                                  String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        GeneratePhotoResponse response = photoService.startCarPhotoGeneration(
                car, BusinessCustomerResolver.appUserId(car), acceptLanguage);
        redisCacheService.evictBusinessCarListAfterCommit(String.valueOf(owner.getId()));
        return response;
    }

    public ResponseEntity<byte[]> carPhoto(Long carId, String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        return photoService.readCarPhoto(car.getCarId(), acceptLanguage);
    }

    public ResponseEntity<byte[]> profilePhoto(String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return photoService.readOwnerPhoto(
                owner.getBusinessUserId(), owner.getPhoneNumber(), PhotoOwner.BUSINESS, cacheKey(owner), acceptLanguage);
    }

    public PhotoResponse uploadProfilePhoto(MultipartFile file, String phoneNumber, String businessUserId,
                                            String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return photoService.saveOwnerPhoto(
                file, owner.getBusinessUserId(), owner.getPhoneNumber(), PhotoOwner.BUSINESS, cacheKey(owner), acceptLanguage);
    }

    public PhotoResponse deleteProfilePhoto(String phoneNumber, String businessUserId, String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return photoService.deleteOwnerPhoto(
                owner.getBusinessUserId(), owner.getPhoneNumber(), PhotoOwner.BUSINESS, cacheKey(owner), acceptLanguage);
    }

    private static String cacheKey(BusinessCustomer owner) {
        return "b:" + owner.getBusinessUserId();
    }
}
