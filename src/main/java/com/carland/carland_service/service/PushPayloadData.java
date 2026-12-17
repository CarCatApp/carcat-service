package com.carland.carland_service.service;

import com.carland.carland_service.entity.PushCampaign;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * tr: Kampanyaya kopyalanmış ekran ve promo, FCM data alanları.
 * en: Screen and promo copied onto the campaign, as FCM data fields.
 */
public final class PushPayloadData {

    private PushPayloadData() {
    }

    public static Map<String, String> of(PushCampaign campaign) {
        Map<String, String> data = new LinkedHashMap<>();
        if (campaign == null) {
            return data;
        }
        put(data, "v", campaign.getPayloadV());
        put(data, "screen", campaign.getPayloadScreen());
        put(data, "type", campaign.getPayloadType());
        put(data, "link", campaign.getPayloadLink());
        put(data, "promoCode", campaign.getPromoCode());
        return data;
    }

    private static void put(Map<String, String> data, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        data.put(key, value.trim());
    }
}
