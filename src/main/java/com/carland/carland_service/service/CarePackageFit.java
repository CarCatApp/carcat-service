package com.carland.carland_service.service;

import com.carland.carland_service.entity.BranchCarePackage;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.repository.EngineTypeRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * tr: Paketin marka ve yakıt uyumu. Boş liste Hamısı demektir. Model bakılmaz.
 * en: Package brand and fuel fit. An empty list means every car. Model is ignored.
 */
@Component
@RequiredArgsConstructor
public class CarePackageFit {

    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};
    private static final TypeReference<List<Long>> LONGS = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final EngineTypeRepository engineTypeRepository;

    public boolean matches(BranchCarePackage pkg, Car car) {
        if (pkg == null) {
            return false;
        }
        if (car == null) {
            return brandsOf(pkg).isEmpty() && engineTypeIdsOf(pkg).isEmpty();
        }
        return brandFits(pkg, car) && fuelFits(pkg, car);
    }

    public List<String> brandsOf(BranchCarePackage pkg) {
        return readStrings(pkg == null ? null : pkg.getFitBrands());
    }

    public List<Long> engineTypeIdsOf(BranchCarePackage pkg) {
        return readLongs(pkg == null ? null : pkg.getFitEngineTypeIds());
    }

    public String writeBrands(List<String> brands) {
        List<String> clean = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (brands != null) {
            for (String brand : brands) {
                if (brand == null || brand.isBlank()) {
                    continue;
                }
                String trimmed = brand.trim();
                String key = fold(trimmed);
                if (seen.add(key)) {
                    clean.add(trimmed);
                }
            }
        }
        return clean.isEmpty() ? null : write(clean);
    }

    public String writeEngineTypeIds(List<Long> ids) {
        List<Long> clean = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null && seen.add(id)) {
                    clean.add(id);
                }
            }
        }
        return clean.isEmpty() ? null : write(clean);
    }

    private boolean brandFits(BranchCarePackage pkg, Car car) {
        List<String> brands = brandsOf(pkg);
        if (brands.isEmpty()) {
            return true;
        }
        String carBrand = car.getBrand();
        for (String brand : brands) {
            if (brandMatches(carBrand, brand)) {
                return true;
            }
        }
        return false;
    }

    private boolean fuelFits(BranchCarePackage pkg, Car car) {
        List<Long> ids = engineTypeIdsOf(pkg);
        if (ids.isEmpty()) {
            return true;
        }
        if (car.getEngineTypeId() != null && ids.contains(car.getEngineTypeId())) {
            return true;
        }
        if (car.getEngineType() == null || car.getEngineType().isBlank()) {
            return false;
        }
        String carFuel = fold(car.getEngineType());
        for (Long id : ids) {
            EngineType type = engineTypeRepository.findByEngineTypeId(id);
            if (type != null && carFuel.equals(fold(type.getEngineType()))) {
                return true;
            }
        }
        return false;
    }

    static boolean brandMatches(String carBrand, String selected) {
        String car = fold(carBrand);
        String want = fold(selected);
        if (car.isEmpty() || want.isEmpty()) {
            return false;
        }
        if (car.equals(want)) {
            return true;
        }
        int at = car.indexOf(want);
        while (at >= 0) {
            boolean left = at == 0 || !Character.isLetterOrDigit(car.charAt(at - 1));
            int end = at + want.length();
            boolean right = end >= car.length() || !Character.isLetterOrDigit(car.charAt(end));
            if (left && right) {
                return true;
            }
            at = car.indexOf(want, at + 1);
        }
        return false;
    }

    static String fold(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String upper = raw.trim().toUpperCase(Locale.forLanguageTag("az"));
        StringBuilder sb = new StringBuilder(upper.length());
        for (int i = 0; i < upper.length(); i++) {
            char c = upper.charAt(i);
            sb.append(switch (c) {
                case 'İ', 'I', 'ı' -> 'I';
                case 'Ş' -> 'S';
                case 'Ğ' -> 'G';
                case 'Ü' -> 'U';
                case 'Ö' -> 'O';
                case 'Ç' -> 'C';
                case 'Ə' -> 'E';
                default -> c;
            });
        }
        return sb.toString();
    }

    private List<String> readStrings(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRINGS);
            return parsed == null ? List.of() : parsed;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<Long> readLongs(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Long> parsed = objectMapper.readValue(json, LONGS);
            return parsed == null ? List.of() : parsed;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("fit json");
        }
    }
}
