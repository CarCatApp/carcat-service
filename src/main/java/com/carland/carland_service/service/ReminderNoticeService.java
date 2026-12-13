package com.carland.carland_service.service;

import com.carland.carland_service.entity.ReminderNoticeAudit;
import com.carland.carland_service.entity.ReminderNoticeSettings;
import com.carland.carland_service.reminder.ReminderNoticeRules;
import com.carland.carland_service.repository.ReminderNoticeAuditRepository;
import com.carland.carland_service.repository.ReminderNoticeSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * tr: Xatırlatma ayarını saxlayır. İlk açılışda sətir yoxdursa susmuş halda yaradır. Göndərmə yoxdur.
 * en: Stores reminder settings. The first open creates a switched-off row. Nothing is sent.
 */
@Service
@RequiredArgsConstructor
public class ReminderNoticeService {

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReminderNoticeSettingsRepository settingsRepository;
    private final ReminderNoticeAuditRepository auditRepository;

    @Transactional
    public ReminderNoticeSettings load() {
        return settingsRepository.findById(ReminderNoticeSettings.ROW_ID).orElseGet(this::createDefault);
    }

    public List<AuditLine> history() {
        List<AuditLine> lines = new ArrayList<>();
        for (ReminderNoticeAudit row : auditRepository.findTop40ByOrderByIdDesc()) {
            lines.add(new AuditLine(
                    row.getChangedAt() == null ? "" : row.getChangedAt().format(WHEN),
                    row.getActor(),
                    row.getFieldLabel(),
                    row.getOldValue(),
                    row.getNewValue()
            ));
        }
        return lines;
    }

    @Transactional
    public ReminderNoticeSettings save(ReminderNoticeSettings incoming, String actor) {
        trim(incoming);
        ReminderNoticeRules.check(incoming);
        ReminderNoticeSettings current = load();
        List<ReminderNoticeAudit> changes = diff(current, incoming, actor);
        copy(incoming, current);
        ReminderNoticeSettings saved = settingsRepository.save(current);
        if (!changes.isEmpty()) {
            auditRepository.saveAll(changes);
        }
        return saved;
    }

    private ReminderNoticeSettings createDefault() {
        ReminderNoticeSettings row = ReminderNoticeSettings.builder()
                .id(ReminderNoticeSettings.ROW_ID)
                .soonEnabled(false)
                .dueEnabled(false)
                .mileageEnabled(false)
                .soonPercent(10)
                .duePercent(0)
                .mileageIntervalDays(34)
                .soonTitleAz("Baxım vaxtı yaxınlaşır")
                .soonTitleEn("Maintenance is coming due")
                .soonTitleRu("Срок обслуживания приближается")
                .soonBodyAz("{part} — {car}: onda bir qalıb.")
                .soonBodyEn("{part} — {car}: about one tenth left.")
                .soonBodyRu("{part} — {car}: осталась примерно одна десятая.")
                .dueTitleAz("Baxım vaxtı çatıb")
                .dueTitleEn("Maintenance is due")
                .dueTitleRu("Срок обслуживания наступил")
                .dueBodyAz("{part} — {car}: vaxtı çatıb.")
                .dueBodyEn("{part} — {car}: it is time.")
                .dueBodyRu("{part} — {car}: срок наступил.")
                .mileageTitleAz("Kilometrajı yeniləyin")
                .mileageTitleEn("Update the mileage")
                .mileageTitleRu("Обновите пробег")
                .mileageBodyAz("{car} üçün kilometrajı yeniləyin.")
                .mileageBodyEn("Update the mileage for {car}.")
                .mileageBodyRu("Обновите пробег для {car}.")
                .build();
        return settingsRepository.save(row);
    }

    private List<ReminderNoticeAudit> diff(ReminderNoticeSettings oldRow, ReminderNoticeSettings next, String actor) {
        LocalDateTime now = LocalDateTime.now(BAKU);
        String who = actor == null || actor.isBlank() ? "unknown" : actor.trim();
        List<ReminderNoticeAudit> rows = new ArrayList<>();
        add(rows, who, now, "Onda bir açık", oldRow.isSoonEnabled(), next.isSoonEnabled());
        add(rows, who, now, "Vakti geldi açık", oldRow.isDueEnabled(), next.isDueEnabled());
        add(rows, who, now, "Kilometre açık", oldRow.isMileageEnabled(), next.isMileageEnabled());
        add(rows, who, now, "Onda bir yüzdesi", oldRow.getSoonPercent(), next.getSoonPercent());
        add(rows, who, now, "Vakti geldi yüzdesi", oldRow.getDuePercent(), next.getDuePercent());
        add(rows, who, now, "Kilometre gün sayısı", oldRow.getMileageIntervalDays(), next.getMileageIntervalDays());
        add(rows, who, now, "Onda bir başlık AZ", oldRow.getSoonTitleAz(), next.getSoonTitleAz());
        add(rows, who, now, "Onda bir başlık EN", oldRow.getSoonTitleEn(), next.getSoonTitleEn());
        add(rows, who, now, "Onda bir başlık RU", oldRow.getSoonTitleRu(), next.getSoonTitleRu());
        add(rows, who, now, "Onda bir cümle AZ", oldRow.getSoonBodyAz(), next.getSoonBodyAz());
        add(rows, who, now, "Onda bir cümle EN", oldRow.getSoonBodyEn(), next.getSoonBodyEn());
        add(rows, who, now, "Onda bir cümle RU", oldRow.getSoonBodyRu(), next.getSoonBodyRu());
        add(rows, who, now, "Vakti geldi başlık AZ", oldRow.getDueTitleAz(), next.getDueTitleAz());
        add(rows, who, now, "Vakti geldi başlık EN", oldRow.getDueTitleEn(), next.getDueTitleEn());
        add(rows, who, now, "Vakti geldi başlık RU", oldRow.getDueTitleRu(), next.getDueTitleRu());
        add(rows, who, now, "Vakti geldi cümle AZ", oldRow.getDueBodyAz(), next.getDueBodyAz());
        add(rows, who, now, "Vakti geldi cümle EN", oldRow.getDueBodyEn(), next.getDueBodyEn());
        add(rows, who, now, "Vakti geldi cümle RU", oldRow.getDueBodyRu(), next.getDueBodyRu());
        add(rows, who, now, "Kilometre başlık AZ", oldRow.getMileageTitleAz(), next.getMileageTitleAz());
        add(rows, who, now, "Kilometre başlık EN", oldRow.getMileageTitleEn(), next.getMileageTitleEn());
        add(rows, who, now, "Kilometre başlık RU", oldRow.getMileageTitleRu(), next.getMileageTitleRu());
        add(rows, who, now, "Kilometre cümle AZ", oldRow.getMileageBodyAz(), next.getMileageBodyAz());
        add(rows, who, now, "Kilometre cümle EN", oldRow.getMileageBodyEn(), next.getMileageBodyEn());
        add(rows, who, now, "Kilometre cümle RU", oldRow.getMileageBodyRu(), next.getMileageBodyRu());
        return rows;
    }

    private static void add(List<ReminderNoticeAudit> rows, String actor, LocalDateTime when,
                            String label, Object oldValue, Object newValue) {
        String before = String.valueOf(oldValue);
        String after = String.valueOf(newValue);
        if (before.equals(after)) {
            return;
        }
        rows.add(ReminderNoticeAudit.builder()
                .actor(actor)
                .changedAt(when)
                .fieldLabel(label)
                .oldValue(clip(before))
                .newValue(clip(after))
                .build());
    }

    private static String clip(String value) {
        if (value.length() <= 500) {
            return value;
        }
        return value.substring(0, 500);
    }

    private static void copy(ReminderNoticeSettings from, ReminderNoticeSettings to) {
        to.setSoonEnabled(from.isSoonEnabled());
        to.setDueEnabled(from.isDueEnabled());
        to.setMileageEnabled(from.isMileageEnabled());
        to.setSoonPercent(from.getSoonPercent());
        to.setDuePercent(from.getDuePercent());
        to.setMileageIntervalDays(from.getMileageIntervalDays());
        to.setSoonTitleAz(from.getSoonTitleAz());
        to.setSoonTitleEn(from.getSoonTitleEn());
        to.setSoonTitleRu(from.getSoonTitleRu());
        to.setSoonBodyAz(from.getSoonBodyAz());
        to.setSoonBodyEn(from.getSoonBodyEn());
        to.setSoonBodyRu(from.getSoonBodyRu());
        to.setDueTitleAz(from.getDueTitleAz());
        to.setDueTitleEn(from.getDueTitleEn());
        to.setDueTitleRu(from.getDueTitleRu());
        to.setDueBodyAz(from.getDueBodyAz());
        to.setDueBodyEn(from.getDueBodyEn());
        to.setDueBodyRu(from.getDueBodyRu());
        to.setMileageTitleAz(from.getMileageTitleAz());
        to.setMileageTitleEn(from.getMileageTitleEn());
        to.setMileageTitleRu(from.getMileageTitleRu());
        to.setMileageBodyAz(from.getMileageBodyAz());
        to.setMileageBodyEn(from.getMileageBodyEn());
        to.setMileageBodyRu(from.getMileageBodyRu());
    }

    private static void trim(ReminderNoticeSettings row) {
        row.setSoonTitleAz(text(row.getSoonTitleAz()));
        row.setSoonTitleEn(text(row.getSoonTitleEn()));
        row.setSoonTitleRu(text(row.getSoonTitleRu()));
        row.setSoonBodyAz(text(row.getSoonBodyAz()));
        row.setSoonBodyEn(text(row.getSoonBodyEn()));
        row.setSoonBodyRu(text(row.getSoonBodyRu()));
        row.setDueTitleAz(text(row.getDueTitleAz()));
        row.setDueTitleEn(text(row.getDueTitleEn()));
        row.setDueTitleRu(text(row.getDueTitleRu()));
        row.setDueBodyAz(text(row.getDueBodyAz()));
        row.setDueBodyEn(text(row.getDueBodyEn()));
        row.setDueBodyRu(text(row.getDueBodyRu()));
        row.setMileageTitleAz(text(row.getMileageTitleAz()));
        row.setMileageTitleEn(text(row.getMileageTitleEn()));
        row.setMileageTitleRu(text(row.getMileageTitleRu()));
        row.setMileageBodyAz(text(row.getMileageBodyAz()));
        row.setMileageBodyEn(text(row.getMileageBodyEn()));
        row.setMileageBodyRu(text(row.getMileageBodyRu()));
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    public record AuditLine(String when, String actor, String field, String oldValue, String newValue) {
    }
}
