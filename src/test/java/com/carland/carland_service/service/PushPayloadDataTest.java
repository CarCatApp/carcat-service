package com.carland.carland_service.service;

import com.carland.carland_service.entity.PushCampaign;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PushPayloadDataTest {

    @Test
    void copiesScreenAndSkipsEmptyLink() {
        PushCampaign campaign = PushCampaign.builder()
                .payloadV("1")
                .payloadScreen("MILEAGE_UPDATE")
                .payloadType("MILEAGE_UPDATE")
                .payloadLink("  ")
                .build();

        Map<String, String> data = PushPayloadData.of(campaign);

        assertEquals("1", data.get("v"));
        assertEquals("MILEAGE_UPDATE", data.get("screen"));
        assertEquals("MILEAGE_UPDATE", data.get("type"));
        assertFalse(data.containsKey("link"));
        assertFalse(data.containsKey("promoCode"));
    }

    @Test
    void bookingCreateCarriesPromoAndLink() {
        PushCampaign campaign = PushCampaign.builder()
                .payloadV("1")
                .payloadScreen("BOOKING_CREATE")
                .payloadType("BOOKING_CREATE")
                .payloadLink("https://carcat.app/app/book")
                .promoCode("YAZ")
                .build();

        Map<String, String> data = PushPayloadData.of(campaign);

        assertEquals("https://carcat.app/app/book", data.get("link"));
        assertEquals("YAZ", data.get("promoCode"));
    }
}
