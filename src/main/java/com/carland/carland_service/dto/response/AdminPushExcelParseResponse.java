package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class AdminPushExcelParseResponse {
    List<String> columns;
    List<Map<String, String>> rows;
    int rowCount;
    int invalidPhoneCount;
    int duplicatePhoneCount;
}
