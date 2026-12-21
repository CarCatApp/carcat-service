package com.carland.carland_service.reminder;

/**
 * tr: Push cümləsini doldurur. Plaka hər göndərişdə düşür; marka/model təkrarı yoxlanmır.
 *     Şablonda {plate} yoxdursa cümlənin sonuna əlavə olunur. Başlıq yalnız yer tutanı doldurur.
 * en: Fills a push sentence. The plate goes out on every send; duplicate brand/model is not checked.
 *     If the template has no {plate}, the plate is appended. The title only fills placeholders.
 */
public final class ReminderNoticeText {

    private ReminderNoticeText() {
    }

    public static String fill(String template, String part, String car, String plate) {
        if (template == null) {
            return "";
        }
        return template
                .replace("{part}", part == null ? "" : part)
                .replace("{car}", car == null ? "" : car)
                .replace("{plate}", plate == null ? "" : plate);
    }

    public static String fillBody(String template, String part, String car, String plate) {
        return withPlate(fill(template, part, car, plate), plate);
    }

    static String withPlate(String text, String plate) {
        String body = text == null ? "" : text.trim();
        if (plate == null || plate.isBlank()) {
            return body;
        }
        String plateText = plate.trim();
        if (body.contains(plateText)) {
            return body;
        }
        if (body.isEmpty()) {
            return plateText;
        }
        return body + " (" + plateText + ")";
    }
}
