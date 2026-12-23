package com.carland.carland_service.service;

import com.carland.carland_service.entity.Car;
import com.carland.carland_service.enums.MileageUnit;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * tr: Yalnız müştərinin öz km yazışı tarixi yeniləyir. Staff, Hyper və booking tamamlanması çağırmır.
 *     Km ve mil her yazımda birlikte durur.
 * en: Only the customer's own mileage write moves the date. Staff, Hyper and booking completion do not call this.
 *     Km and mile are stored together on every write.
 */
public final class CarMileage {

    public static final ZoneId BAKU = ZoneId.of("Asia/Baku");

    private CarMileage() {
    }

    public static void writtenByCustomer(Car car, Long mileage) {
        writtenByCustomer(car, DistanceUnits.fromKm(mileage));
    }

    public static void writtenByCustomer(Car car, DistanceUnits.Distance distance) {
        if (car == null || distance == null || distance.km() == null) {
            return;
        }
        apply(car, distance);
        if (distance.unit() != null) {
            car.setAddCarMileageUnit(distance.unit().name());
        }
        car.setLastMileageUpdateAt(LocalDateTime.now(BAKU));
    }

    /** Staff, Hyper, panel: km and mile together. Customer unit and date stay. */
    public static void writtenKm(Car car, Long mileage) {
        written(car, DistanceUnits.fromKm(mileage));
    }

    public static void written(Car car, DistanceUnits.Distance distance) {
        if (car == null || distance == null || distance.km() == null) {
            return;
        }
        apply(car, distance);
    }

    public static void clear(Car car) {
        if (car == null) {
            return;
        }
        car.setMileage(null);
        car.setMileageMile(null);
    }

    private static void apply(Car car, DistanceUnits.Distance distance) {
        car.setMileage(distance.km());
        car.setMileageMile(distance.mile());
    }

    public static MileageUnit unitOf(Car car) {
        return car == null ? null : MileageUnit.fromStored(car.getAddCarMileageUnit());
    }
}
