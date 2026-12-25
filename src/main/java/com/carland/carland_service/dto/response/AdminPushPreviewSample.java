package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AdminPushPreviewSample {
    Long userId;
    String phone;
    String name;
    String brand;
    String model;
    String title;
    String body;
}
