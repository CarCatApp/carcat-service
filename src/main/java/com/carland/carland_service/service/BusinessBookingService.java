package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingDetailResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackSubmitRequest;
import com.carland.carland_service.dto.booking.BookingMineResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.repository.CarRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class BusinessBookingService {

    private final BusinessCustomerResolver businessCustomerResolver;
    private final CarRepository carRepository;
    private final BookingMineService bookingMineService;
    private final BookingFeedbackService bookingFeedbackService;

    public BusinessBookingService(
            BusinessCustomerResolver businessCustomerResolver,
            CarRepository carRepository,
            BookingMineService bookingMineService,
            BookingFeedbackService bookingFeedbackService) {
        this.businessCustomerResolver = businessCustomerResolver;
        this.carRepository = carRepository;
        this.bookingMineService = bookingMineService;
        this.bookingFeedbackService = bookingFeedbackService;
    }

    public BookingMineResponse list(String phoneNumber, String businessUserId, String acceptLanguage,
                                    String status, Integer page, Integer pageSize) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return bookingMineService.listByCarIds(carIds(owner), status, page, pageSize, acceptLanguage);
    }

    public BookingMineResponse listForCar(Long carId, String phoneNumber, String businessUserId, String acceptLanguage,
                                          String status, Integer page, Integer pageSize) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        return bookingMineService.listByCarIds(List.of(car.getCarId()), status, page, pageSize, acceptLanguage);
    }

    public BookingDetailResponse detail(String bookingId, String phoneNumber, String businessUserId,
                                        String acceptLanguage) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return bookingMineService.detailByCarIds(carIds(owner), bookingId, acceptLanguage);
    }

    public BookingFeedbackResponse submitFeedback(String bookingId, String phoneNumber, String businessUserId,
                                                  String acceptLanguage, BookingFeedbackSubmitRequest request) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        return bookingFeedbackService.submitByCarIds(carIds(owner), bookingId, request);
    }

    private List<Long> carIds(BusinessCustomer owner) {
        List<Long> ids = new ArrayList<>();
        for (Car car : carRepository.findByBusinessCustomerIdOrderByCreatedAtDesc(owner.getId())) {
            if (car.getCarId() != null) {
                ids.add(car.getCarId());
            }
        }
        return ids;
    }
}
