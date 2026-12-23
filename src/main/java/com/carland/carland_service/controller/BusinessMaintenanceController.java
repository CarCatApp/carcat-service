package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.BusinessMaintenanceEditRequest;
import com.carland.carland_service.dto.response.BusinessMaintenancePageResponse;
import com.carland.carland_service.dto.response.CarServicePercentageResponse;
import com.carland.carland_service.dto.response.PercentageResponse;
import com.carland.carland_service.service.BusinessMaintenanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/business/car")
@RequiredArgsConstructor
public class BusinessMaintenanceController {

    private final BusinessMaintenanceService businessMaintenanceService;

    @GetMapping(value = "/maintenance/icon/empty", produces = MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> emptyIcon(@RequestHeader("phoneNumber") String phoneNumber,
                                            @RequestHeader("X-Business-User-Id") String businessUserId,
                                            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.emptyIcon(phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping(value = "/maintenance/icon/{serviceId}", produces = MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> icon(@PathVariable Long serviceId,
                                       @RequestHeader("phoneNumber") String phoneNumber,
                                       @RequestHeader("X-Business-User-Id") String businessUserId,
                                       @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.icon(serviceId, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping("/maintenance")
    public BusinessMaintenancePageResponse listAll(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize,
                                                   @RequestHeader("phoneNumber") String phoneNumber,
                                                   @RequestHeader("X-Business-User-Id") String businessUserId,
                                                   @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.listAll(phoneNumber, businessUserId, acceptLanguage, page, pageSize);
    }

    @GetMapping("/{carId}/maintenance")
    public PercentageResponse list(@PathVariable Long carId,
                                   @RequestHeader("phoneNumber") String phoneNumber,
                                   @RequestHeader("X-Business-User-Id") String businessUserId,
                                   @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.list(carId, phoneNumber, businessUserId, acceptLanguage);
    }

    @PutMapping("/{carId}/maintenance/calculate")
    public PercentageResponse calculate(@PathVariable Long carId,
                                        @RequestHeader("phoneNumber") String phoneNumber,
                                        @RequestHeader("X-Business-User-Id") String businessUserId,
                                        @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.calculate(carId, phoneNumber, businessUserId, acceptLanguage);
    }

    @PutMapping("/{carId}/maintenance/{percentageId}")
    public CarServicePercentageResponse edit(@PathVariable Long carId,
                                             @PathVariable Long percentageId,
                                             @Valid @RequestBody BusinessMaintenanceEditRequest request,
                                             @RequestHeader("phoneNumber") String phoneNumber,
                                             @RequestHeader("X-Business-User-Id") String businessUserId,
                                             @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessMaintenanceService.edit(
                carId, percentageId, request, phoneNumber, businessUserId, acceptLanguage);
    }
}
