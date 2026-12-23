package com.carland.carland_service.service;

import com.carland.carland_service.enums.MileageUnit;
import com.carland.carland_service.exceptions.MissingFieldException;

/**
 * tr: Km ve mil çevirisi. 1 mil = 1.609344 km, en yakın tam sayı.
 *     İstekte aynı mesafe için yalnız bir birim gelir. Yazma anında diğeri dolar.
 * en: Km and mile conversion. 1 mile = 1.609344 km, nearest integer.
 *     A request carries only one unit for the same distance. The write fills the other.
 */
public final class DistanceUnits {

    public static final double KM_PER_MILE = 1.609344d;
    public static final long TEMPLATE_KM_MAX = 2_000_000L;
    public static final long TEMPLATE_MILE_MAX = 1_242_742L;

    private DistanceUnits() {
    }

    public record Distance(Long km, Long mile, MileageUnit unit) {
        public Integer kmInt() {
            return km == null ? null : Math.toIntExact(km);
        }

        public Integer mileInt() {
            return mile == null ? null : Math.toIntExact(mile);
        }
    }

    public static Long kmToMile(Long km) {
        if (km == null) {
            return null;
        }
        return Math.round(km / KM_PER_MILE);
    }

    public static Integer kmToMile(Integer km) {
        if (km == null) {
            return null;
        }
        return Math.toIntExact(Math.round(km / KM_PER_MILE));
    }

    public static Long mileToKm(Long mile) {
        if (mile == null) {
            return null;
        }
        return Math.round(mile * KM_PER_MILE);
    }

    public static Integer mileToKm(Integer mile) {
        if (mile == null) {
            return null;
        }
        long km = Math.round(mile * KM_PER_MILE);
        return Math.toIntExact(km);
    }

    public static Distance fromKm(Long km) {
        if (km == null) {
            return null;
        }
        rejectNegative(km);
        return new Distance(km, kmToMile(km), MileageUnit.KM);
    }

    public static Distance fromKm(Integer km) {
        if (km == null) {
            return null;
        }
        rejectNegative(km.longValue());
        return new Distance(km.longValue(), kmToMile(km).longValue(), MileageUnit.KM);
    }

    public static Distance fromMile(Long mile) {
        if (mile == null) {
            return null;
        }
        rejectNegative(mile);
        return new Distance(mileToKm(mile), mile, MileageUnit.MILE);
    }

    public static Distance fromMile(Integer mile) {
        if (mile == null) {
            return null;
        }
        rejectNegative(mile.longValue());
        return new Distance(mileToKm(mile).longValue(), mile.longValue(), MileageUnit.MILE);
    }

    /** Add / mileage update: exactly one of km or mile. */
    public static Distance requireOne(Long km, Long mile, String missingMessage) {
        Distance distance = optionalOne(km, mile, missingMessage);
        if (distance == null) {
            throw new MissingFieldException(missingMessage);
        }
        return distance;
    }

    public static Distance requireOne(Integer km, Integer mile, String missingMessage) {
        return requireOne(toLong(km), toLong(mile), missingMessage);
    }

    /** Edit: both empty means no change. Both filled is rejected. */
    public static Distance optionalOne(Long km, Long mile, String missingMessage) {
        boolean hasKm = km != null;
        boolean hasMile = mile != null;
        if (hasKm && hasMile) {
            throw new MissingFieldException(missingMessage);
        }
        if (!hasKm && !hasMile) {
            return null;
        }
        return hasKm ? fromKm(km) : fromMile(mile);
    }

    public static Distance optionalOne(Integer km, Integer mile, String missingMessage) {
        return optionalOne(toLong(km), toLong(mile), missingMessage);
    }

    public static void rejectNegative(Long value) {
        if (value != null && value < 0) {
            throw new MissingFieldException("mileage is negative");
        }
    }

    private static Long toLong(Integer value) {
        return value == null ? null : value.longValue();
    }
}
