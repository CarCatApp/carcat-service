package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.BusinessCarEditRequest;
import com.carland.carland_service.dto.request.BusinessCarMileageRequest;
import com.carland.carland_service.dto.request.BusinessCarRequest;
import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.entity.BodyType;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.Brand;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.entity.Model;
import com.carland.carland_service.entity.ModelYear;
import com.carland.carland_service.entity.TransmissionType;
import com.carland.carland_service.service.BusinessCarService;
import com.carland.carland_service.service.GroupByService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/business/car")
@RequiredArgsConstructor
public class BusinessController {

    private final BusinessCarService businessCarService;
    private final GroupByService groupByService;

    @PostMapping("/add")
    public CarResponse addCar(@Valid @RequestBody BusinessCarRequest carRequest,
                              @RequestHeader("phoneNumber") String phoneNumber,
                              @RequestHeader("X-Business-User-Id") String businessUserId,
                              @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.add(carRequest, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping("/check/vin")
    public CarResponse checkVin(@RequestParam String vin,
                                @RequestHeader("phoneNumber") String phoneNumber,
                                @RequestHeader("X-Business-User-Id") String businessUserId,
                                @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.checkVin(vin, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping("/list")
    public List<CarResponse> list(@RequestHeader("phoneNumber") String phoneNumber,
                                  @RequestHeader("X-Business-User-Id") String businessUserId,
                                  @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.list(phoneNumber, businessUserId, acceptLanguage);
    }

    @PutMapping("/{carId}/details")
    public CarResponse editDetails(@PathVariable Long carId,
                                   @Valid @RequestBody BusinessCarEditRequest request,
                                   @RequestHeader("phoneNumber") String phoneNumber,
                                   @RequestHeader("X-Business-User-Id") String businessUserId,
                                   @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.editDetails(carId, request, phoneNumber, businessUserId, acceptLanguage);
    }

    @DeleteMapping("/{carId}")
    public CarResponse remove(@PathVariable Long carId,
                              @RequestHeader("phoneNumber") String phoneNumber,
                              @RequestHeader("X-Business-User-Id") String businessUserId,
                              @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.remove(carId, phoneNumber, businessUserId, acceptLanguage);
    }

    @PutMapping("/mileage")
    public CarResponse updateMileage(@Valid @RequestBody BusinessCarMileageRequest request,
                                     @RequestHeader("phoneNumber") String phoneNumber,
                                     @RequestHeader("X-Business-User-Id") String businessUserId,
                                     @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.updateMileage(request, phoneNumber, businessUserId, acceptLanguage);
    }

    @GetMapping("/colors")
    public List<Color> colors(@RequestHeader("Accept-Language") String acceptLanguage) {
        return businessCarService.colors(acceptLanguage);
    }

    @GetMapping("/brands")
    public List<Brand> brands(@RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getAllBrands(null, acceptLanguage);
    }

    @GetMapping("/brands/with-models")
    public List<Brand> brandsWithModels() {
        return groupByService.getAllBrandsWithModels();
    }

    @GetMapping("/brands/{brandId}/models")
    public List<Model> models(@PathVariable Long brandId,
                              @RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getModelsByBrand(brandId, null, acceptLanguage);
    }

    @GetMapping("/body-types")
    public List<BodyType> bodyTypes(@RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getBodyTypes(null, acceptLanguage);
    }

    @GetMapping("/transmissions")
    public List<TransmissionType> transmissions(@RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getTransmissionTypes(null, acceptLanguage);
    }

    @GetMapping("/engine-types")
    public List<EngineType> engineTypes(@RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getEngineTypes(null, acceptLanguage);
    }

    @GetMapping("/years")
    public List<ModelYear> years(@RequestHeader("Accept-Language") String acceptLanguage) {
        return groupByService.getYearList(null, acceptLanguage);
    }
}
