package com.carland.carland_service.service;

import com.carland.carland_service.entity.BranchCarePackage;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.repository.EngineTypeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarePackageFitTest {

    @Mock EngineTypeRepository engineTypeRepository;

    CarePackageFit fit;

    @BeforeEach
    void setUp() {
        fit = new CarePackageFit(new ObjectMapper(), engineTypeRepository);
    }

    @Test
    void emptyFitMatchesEveryCar() {
        BranchCarePackage pkg = BranchCarePackage.builder().id(1L).build();
        Car car = Car.builder().brand("Toyota").engineTypeId(1L).build();
        assertTrue(fit.matches(pkg, car));
        assertTrue(fit.matches(pkg, null));
    }

    @Test
    void bydBrandMatchesIddaSpelling() {
        BranchCarePackage pkg = BranchCarePackage.builder().fitBrands("[\"BYD\"]").build();
        assertTrue(fit.matches(pkg, Car.builder().brand("BYD").build()));
        assertTrue(fit.matches(pkg, Car.builder().brand("byd auto").build()));
        assertFalse(fit.matches(pkg, Car.builder().brand("Toyota").build()));
    }

    @Test
    void electricFuelHidesPetrolOnlyPackage() {
        BranchCarePackage pkg = BranchCarePackage.builder().fitEngineTypeIds("[1]").build();
        assertTrue(fit.matches(pkg, Car.builder().engineTypeId(1L).build()));
        assertFalse(fit.matches(pkg, Car.builder().engineTypeId(5L).engineType("Electric").build()));
    }

    @Test
    void fuelFallsBackToEngineTypeName() {
        BranchCarePackage pkg = BranchCarePackage.builder().fitEngineTypeIds("[5]").build();
        when(engineTypeRepository.findByEngineTypeId(5L))
                .thenReturn(EngineType.builder().engineTypeId(5L).engineType("Electric").status("ACTIVE").build());
        assertTrue(fit.matches(pkg, Car.builder().engineType("Electric").build()));
    }

    @Test
    void writeEmptyBecomesNull() {
        assertNull(fit.writeBrands(List.of()));
        assertNull(fit.writeEngineTypeIds(List.of()));
        assertEquals("[\"BYD\"]", fit.writeBrands(List.of(" BYD ", "byd")));
    }
}
