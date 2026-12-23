package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.CarDriveTypeRequest;
import com.carland.carland_service.dto.request.CarTransmissionVariantRequest;
import com.carland.carland_service.dto.request.TimingBeltChoiceRequest;
import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.dto.response.LabeledOptionResponse;
import com.carland.carland_service.service.BusinessTechnicalProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/business/car/technical-profile")
@RequiredArgsConstructor
public class BusinessTechnicalProfileController {

    private final BusinessTechnicalProfileService businessTechnicalProfileService;

    @GetMapping("/drive-types")
    public List<LabeledOptionResponse> driveTypes(@RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.driveTypes(acceptLanguage);
    }

    @GetMapping("/transmission-variants")
    public List<LabeledOptionResponse> transmissionVariants(
            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.transmissionVariants(acceptLanguage);
    }

    @GetMapping("/timing-belt-choices")
    public List<LabeledOptionResponse> timingBeltChoices(
            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.timingBeltChoices(acceptLanguage);
    }

    @PostMapping("/drive-type")
    public CarResponse setDriveType(@RequestBody CarDriveTypeRequest request,
                                    @RequestHeader("phoneNumber") String phoneNumber,
                                    @RequestHeader("X-Business-User-Id") String businessUserId,
                                    @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.setDriveType(request, phoneNumber, businessUserId, acceptLanguage);
    }

    @PostMapping("/transmission-variant")
    public CarResponse setTransmissionVariant(@RequestBody CarTransmissionVariantRequest request,
                                              @RequestHeader("phoneNumber") String phoneNumber,
                                              @RequestHeader("X-Business-User-Id") String businessUserId,
                                              @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.setTransmissionVariant(
                request, phoneNumber, businessUserId, acceptLanguage);
    }

    @PostMapping("/timing-belt-choice")
    public CarResponse setTimingBeltChoice(@RequestBody TimingBeltChoiceRequest request,
                                           @RequestHeader("phoneNumber") String phoneNumber,
                                           @RequestHeader("X-Business-User-Id") String businessUserId,
                                           @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessTechnicalProfileService.setTimingBeltChoice(
                request, phoneNumber, businessUserId, acceptLanguage);
    }
}
