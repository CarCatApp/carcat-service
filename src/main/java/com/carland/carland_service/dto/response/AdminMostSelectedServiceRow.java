package com.carland.carland_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AdminMostSelectedServiceRow {
    private Long id;
    private String code;
    private String name;
    private boolean mostSelected;
}
