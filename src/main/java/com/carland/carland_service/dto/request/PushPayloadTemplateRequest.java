package com.carland.carland_service.dto.request;

import lombok.Data;

@Data
public class PushPayloadTemplateRequest {
    String name;
    String v;
    String screen;
    String type;
    String link;
}
