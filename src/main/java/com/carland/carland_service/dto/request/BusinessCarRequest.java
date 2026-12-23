package com.carland.carland_service.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BusinessCarRequest {

    @NotBlank
    String vin;

    @NotBlank
    String plateNumber;

    String brand;
    String model;
    Integer modelYear;
    Long colorId;

    @NotNull
    Long engineTypeId;

    Integer engineVolume;
    String transmissionType;
    String bodyType;

    @Min(0)
    Long mileage;

    @Min(0)
    Long mileageMile;

    List<String> vinProvidedFields;
}
