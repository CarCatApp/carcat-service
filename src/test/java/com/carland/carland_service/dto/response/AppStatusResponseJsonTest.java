package com.carland.carland_service.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppStatusResponseJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void nullAppIconStaysInJson() throws Exception {
        JsonNode json = mapper.readTree(mapper.writeValueAsBytes(AppStatusResponse.builder()
                .maintenance(false)
                .build()));

        assertTrue(json.has("appIcon"));
        assertTrue(json.get("appIcon").isNull());
        assertFalse(json.has("appIconFailed"));
    }

    @Test
    void campaignObjectKeepsOffsetTimes() throws Exception {
        JsonNode json = mapper.readTree(mapper.writeValueAsBytes(AppStatusResponse.builder()
                .maintenance(false)
                .appIcon(AppIconPublicResponse.builder()
                        .key("NOVRUZ")
                        .startsAt("2027-03-20T00:00:00+04:00")
                        .endsAt("2027-03-27T00:00:00+04:00")
                        .build())
                .build()));

        assertEquals("NOVRUZ", json.get("appIcon").get("key").asText());
        assertEquals("2027-03-20T00:00:00+04:00", json.get("appIcon").get("startsAt").asText());
        assertEquals("2027-03-27T00:00:00+04:00", json.get("appIcon").get("endsAt").asText());
    }

    @Test
    void failedIconOmitsOnlyThatField() throws Exception {
        JsonNode json = mapper.readTree(mapper.writeValueAsBytes(AppStatusResponse.builder()
                .maintenance(true)
                .title("Technical work in progress")
                .appIconFailed(true)
                .build()));

        assertTrue(json.get("maintenance").asBoolean());
        assertEquals("Technical work in progress", json.get("title").asText());
        assertFalse(json.has("appIcon"));
    }
}
