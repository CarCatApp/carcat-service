package com.carland.carland_service.digitalhistory;

import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;

/**
 * tr: Paylaşım nömrə, dil və məbləğ bayrağını yazır. PDF və səhifə maşını yenidən oxuyur.
 *     jsonb ilk buraxılışın arxividir, ekrana çıxmır.
 * en: A share stores the number, language and amounts flag. The PDF and the page reload the car.
 *     The jsonb is an archive of the first issue and is not what the page shows.
 */
@Service
@RequiredArgsConstructor
public class DigitalHistoryIssuer {

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final DigitalHistoryReportLoader loader;
    private final DigitalHistoryIssueRepository reports;
    private final DigitalHistoryCodes codes;
    private final ObjectMapper mapper;

    public long issue(long carId, String notificationLanguage, boolean includeAmounts) {
        String lang = DigitalHistoryLang.normalize(notificationLanguage);
        DigitalHistoryReport report = loader.load(carId, lang);
        ZonedDateTime now = ZonedDateTime.now(BAKU);
        String stamp = STAMP.format(now);
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = codes.next(now.getYear());
            if (reports.existsByCode(code)) {
                continue;
            }
            DigitalHistoryIssue row = new DigitalHistoryIssue();
            row.setCode(code);
            row.setCarId(carId);
            row.setIssuedAt(now.toLocalDateTime());
            row.setLang(lang);
            row.setIncludeAmounts(includeAmounts);
            row.setBody(mapper.convertValue(DigitalHistorySnapshot.from(report.withIssue(code, stamp)), MAP));
            try {
                return reports.save(row).getId();
            } catch (DataIntegrityViolationException ex) {
                // başqa paylaşım eyni kodu yazdı
            }
        }
        throw new IllegalStateException("digital history code");
    }

    public Optional<DigitalHistoryReport> find(long id) {
        return reports.findById(id).flatMap(this::open);
    }

    public Optional<DigitalHistoryReport> findByCode(String code) {
        if (!DigitalHistoryCodes.matches(code)) {
            return Optional.empty();
        }
        return reports.findByCode(code).flatMap(this::open);
    }

    private Optional<DigitalHistoryReport> open(DigitalHistoryIssue row) {
        if (row.getCarId() == null) {
            return Optional.empty();
        }
        final DigitalHistoryReport fresh;
        try {
            fresh = loader.load(row.getCarId(), row.getLang());
        } catch (ResourceNotFoundException ex) {
            return Optional.empty();
        }
        String stamp = STAMP.format(ZonedDateTime.now(BAKU));
        DigitalHistoryReport report = fresh.withIssue(row.getCode(), stamp);
        if (!row.showsAmounts()) {
            report = report.withoutAmounts();
        }
        return Optional.of(report);
    }
}
