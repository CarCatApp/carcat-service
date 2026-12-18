package com.carland.carland_service.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * tr: Mobil «Most selected» bölüm adı. Tablo yok. Metin bu metodun içindedir.
 *     Değişince bu satır ve backend deploy. Mobil release gerekmez.
 * en: Mobile "Most selected" section name. No table. The text lives in this method.
 *     A change is this line plus a backend deploy. No mobile release.
 */
@Tag(name = "most-selected-name", description = "Public section name. No JWT. Plain text. No database.")
@SecurityRequirements
@RestController
public class MostSelectedNameController {

    static final String PATH = "/api/v1/public/most-selected-name";
    private static final MediaType TEXT_UTF8 = MediaType.parseMediaType("text/plain;charset=UTF-8");

    @Operation(summary = "Most selected section name",
            description = "Public. No JWT. Body is the section title as plain text, not JSON. "
                    + "The string is fixed in this method. There is no database row. "
                    + "Change the return value and deploy the backend. Cache-Control is no-store.")
    @GetMapping(value = PATH, produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> name() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(TEXT_UTF8)
                .body("Most selected");
    }
}
