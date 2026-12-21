package com.carland.carland_service.controller;

import com.carland.carland_service.service.AppAnnouncementHeaders;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * tr: Mobil bölüm adı. Tablo yok. Accept-Language az, en veya ru seçer; boş ve bilinmeyen az.
 *     Metin değişince bu sınıf ve backend deploy. Mobil release gerekmez.
 * en: Mobile section name. No table. Accept-Language picks az, en, or ru; blank and unknown become az.
 *     A text change is this class plus a backend deploy. No mobile release.
 */
@Tag(name = "most-selected-name", description = "Public section name. No JWT. Plain text. No database.")
@SecurityRequirements
@RestController
public class MostSelectedNameController {

    static final String PATH = "/api/v1/public/most-selected-name";
    private static final MediaType TEXT_UTF8 = MediaType.parseMediaType("text/plain;charset=UTF-8");
    private static final Map<String, String> NAMES = Map.of(
            "az", "Ən çox tövsiyə olunan",
            "en", "Most recommended",
            "ru", "Чаще всего рекомендуют"
    );

    @Operation(summary = "Most selected section name",
            description = "Public. No JWT. Body is one section title as plain text, not JSON. "
                    + "Accept-Language az, en, or ru picks that line. A blank or unknown language is az. "
                    + "There is no database row. Change the three strings and deploy the backend. "
                    + "Cache-Control is no-store.")
    @GetMapping(value = PATH, produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> name(
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .varyBy("Accept-Language")
                .contentType(TEXT_UTF8)
                .body(text(acceptLanguage));
    }

    private static String text(String acceptLanguage) {
        return NAMES.get(AppAnnouncementHeaders.language(acceptLanguage));
    }
}
