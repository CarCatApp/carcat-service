package com.carland.carland_service.service;

import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.entity.ServiceEntity;

/**
 * tr: Percentage km yazılınca mil karşılığını da doldurur. Hesap km üzerinden kalır.
 * en: When a percentage km is written, the mile counterpart is filled too. Calculation stays in km.
 */
public final class PercentageDistance {

    private PercentageDistance() {
    }

    public static void intervalFromTemplate(Percentage percentage, ServiceEntity service) {
        if (percentage == null || service == null) {
            return;
        }
        intervalKm(percentage, service.getIntervalKm());
        if (service.getIntervalMile() != null) {
            percentage.setIntervalMile(service.getIntervalMile());
        }
    }

    public static void intervalKm(Percentage percentage, Long intervalKm) {
        if (percentage == null) {
            return;
        }
        percentage.setIntervalKm(intervalKm);
        percentage.setIntervalMile(DistanceUnits.kmToMile(intervalKm));
    }

    public static void lastKm(Percentage percentage, Integer lastKm) {
        if (percentage == null) {
            return;
        }
        percentage.setLastServiceKm(lastKm);
        percentage.setLastServiceMile(DistanceUnits.kmToMile(lastKm));
    }

    public static void nextKm(Percentage percentage, Integer nextKm) {
        if (percentage == null) {
            return;
        }
        percentage.setNextServiceKm(nextKm);
        percentage.setNextServiceMile(DistanceUnits.kmToMile(nextKm));
    }

    public static void remainingKm(Percentage percentage, Integer remainingKm) {
        if (percentage == null) {
            return;
        }
        percentage.setRemainingKm(remainingKm);
        percentage.setRemainingMile(DistanceUnits.kmToMile(remainingKm));
    }

    public static void last(Percentage percentage, DistanceUnits.Distance distance) {
        if (percentage == null || distance == null) {
            return;
        }
        percentage.setLastServiceKm(distance.kmInt());
        percentage.setLastServiceMile(distance.mileInt());
    }

    public static void next(Percentage percentage, DistanceUnits.Distance distance) {
        if (percentage == null || distance == null) {
            return;
        }
        percentage.setNextServiceKm(distance.kmInt());
        percentage.setNextServiceMile(distance.mileInt());
    }

    /**
     * Km dolu, mil boşsa converter ile doldurur. Eski satır SQL beklerken
     * bir sonraki yazma mil kolonunu boş bırakmasın.
     */
    public static boolean fillMissingMiles(Percentage percentage) {
        if (percentage == null) {
            return false;
        }
        boolean changed = false;
        if (percentage.getIntervalKm() != null && percentage.getIntervalMile() == null) {
            percentage.setIntervalMile(DistanceUnits.kmToMile(percentage.getIntervalKm()));
            changed = true;
        }
        if (percentage.getLastServiceKm() != null && percentage.getLastServiceMile() == null) {
            percentage.setLastServiceMile(DistanceUnits.kmToMile(percentage.getLastServiceKm()));
            changed = true;
        }
        if (percentage.getNextServiceKm() != null && percentage.getNextServiceMile() == null) {
            percentage.setNextServiceMile(DistanceUnits.kmToMile(percentage.getNextServiceKm()));
            changed = true;
        }
        if (percentage.getRemainingKm() != null && percentage.getRemainingMile() == null) {
            percentage.setRemainingMile(DistanceUnits.kmToMile(percentage.getRemainingKm()));
            changed = true;
        }
        return changed;
    }
}
