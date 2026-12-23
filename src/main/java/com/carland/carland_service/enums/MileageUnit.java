package com.carland.carland_service.enums;

/**
 * tr: Add car ve sonraki yürüyüş yazımında seçilen birim. {@code cars.add_car_mileage_unit}.
 * en: Unit chosen on add car and later mileage writes. {@code cars.add_car_mileage_unit}.
 */
public enum MileageUnit {
    KM,
    MILE;

    public static MileageUnit fromStored(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return MileageUnit.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
