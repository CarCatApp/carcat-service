package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class PushPayloadTemplateView {
    Long id;
    String name;
    String v;
    String screen;
    String type;
    String link;
}
