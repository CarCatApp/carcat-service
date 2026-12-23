package com.carland.carland_service.dto.response;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Builder;
import lombok.Value;

import java.io.IOException;

/**
 * tr: Uygulama açılışında, PIN'den önce okunan bakım durumu ve ikon kampanyası.
 *     appIcon alanı normalde JSON'da durur. İkon hesabı patlarsa yalnız o alan düşer.
 * en: Maintenance status and icon campaign the app reads on launch, before the PIN screen.
 *     appIcon stays in the JSON. If icon calculation fails, only that field is omitted.
 */
@Value
@Builder(toBuilder = true)
@JsonSerialize(using = AppStatusResponse.Writer.class)
public class AppStatusResponse {
    boolean maintenance;
    String title;
    String message;
    String expectedEndAt;
    AppIconPublicResponse appIcon;
    boolean appIconFailed;

    public static final class Writer extends JsonSerializer<AppStatusResponse> {
        @Override
        public void serialize(AppStatusResponse value, JsonGenerator gen, SerializerProvider serializers)
                throws IOException {
            gen.writeStartObject();
            gen.writeBooleanField("maintenance", value.isMaintenance());
            writeNullable(gen, "title", value.getTitle());
            writeNullable(gen, "message", value.getMessage());
            writeNullable(gen, "expectedEndAt", value.getExpectedEndAt());
            if (!value.isAppIconFailed()) {
                gen.writeFieldName("appIcon");
                if (value.getAppIcon() == null) {
                    gen.writeNull();
                } else {
                    serializers.defaultSerializeValue(value.getAppIcon(), gen);
                }
            }
            gen.writeEndObject();
        }

        private static void writeNullable(JsonGenerator gen, String field, String value) throws IOException {
            gen.writeFieldName(field);
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeString(value);
            }
        }
    }
}
