package com.carland.carland_service.service;

import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.enums.MileageUnit;
import com.carland.carland_service.exceptions.MissingFieldException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DistanceUnitsTest {

    @Test
    void kmToMileRoundsToNearest() {
        assertEquals(6214, DistanceUnits.kmToMile(10_000));
        assertEquals(0, DistanceUnits.kmToMile(0));
        assertNull(DistanceUnits.kmToMile((Integer) null));
    }

    @Test
    void mileToKmRoundsToNearest() {
        assertEquals(1609, DistanceUnits.mileToKm(1000));
        assertEquals(10_000, DistanceUnits.mileToKm(6214));
    }

    @Test
    void requireOneKeepsTheEnteredUnit() {
        DistanceUnits.Distance km = DistanceUnits.requireOne(10_000L, null, "missing");
        assertEquals(10_000L, km.km());
        assertEquals(6214L, km.mile());
        assertEquals(MileageUnit.KM, km.unit());

        DistanceUnits.Distance mile = DistanceUnits.requireOne(null, 6214L, "missing");
        assertEquals(10_000L, mile.km());
        assertEquals(6214L, mile.mile());
        assertEquals(MileageUnit.MILE, mile.unit());
    }

    @Test
    void bothUnitsAreRejected() {
        assertThrows(MissingFieldException.class,
                () -> DistanceUnits.requireOne(10_000L, 6214L, "missing"));
    }

    @Test
    void optionalOneAllowsNeither() {
        assertNull(DistanceUnits.optionalOne((Long) null, null, "missing"));
    }

    @Test
    void templateMileMaxMatchesKmMax() {
        assertEquals(DistanceUnits.TEMPLATE_MILE_MAX, DistanceUnits.kmToMile(DistanceUnits.TEMPLATE_KM_MAX));
    }

    @Test
    void fillMissingMilesWritesOnlyEmptyMileColumns() {
        Percentage row = Percentage.builder()
                .intervalKm(7000L)
                .lastServiceKm(120000)
                .lastServiceMile(74565)
                .nextServiceKm(150000)
                .remainingKm(30000)
                .build();

        assertEquals(true, PercentageDistance.fillMissingMiles(row));
        assertEquals(4350, row.getIntervalMile());
        assertEquals(74565, row.getLastServiceMile());
        assertEquals(93206, row.getNextServiceMile());
        assertEquals(18641, row.getRemainingMile());
        assertEquals(false, PercentageDistance.fillMissingMiles(row));
    }
}
