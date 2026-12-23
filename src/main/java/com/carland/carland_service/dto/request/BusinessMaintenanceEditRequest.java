package com.carland.carland_service.dto.request;

import jakarta.validation.constraints.Min;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BusinessMaintenanceEditRequest {

    LocalDate lastServiceDate;

    @Min(0)
    Integer lastServiceKm;

    @Min(0)
    Integer lastServiceMile;

    LocalDate nextServiceDate;

    @Min(0)
    Integer nextServiceKm;

    @Min(0)
    Integer nextServiceMile;
}
