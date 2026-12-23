package com.carland.carland_service.dto.request;

import jakarta.validation.constraints.Min;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BusinessCarEditRequest {

    String brand;
    String model;
    String plateNumber;
    Integer modelYear;
    Long colorId;
    Long engineTypeId;
    Integer engineVolume;
    String transmissionType;
    String bodyType;

    @Min(0)
    Long mileage;

    @Min(0)
    Long mileageMile;
}
