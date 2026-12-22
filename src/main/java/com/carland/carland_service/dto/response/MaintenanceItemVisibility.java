package com.carland.carland_service.dto.response;

import com.carland.carland_service.entity.Car;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceItemVisibility {

    boolean metrics;
    boolean mileage;
    boolean time;
    boolean lastDate;
    boolean nextMileage;
    boolean nextDate;

    public static void apply(List<CarServicePercentageResponse> items, Car car) {
        if (items == null) {
            return;
        }
        boolean timingBeltChoiceIsSet = car != null
                && car.getTimingBeltChoice() != null
                && !car.getTimingBeltChoice().isBlank();
        for (CarServicePercentageResponse item : items) {
            if (item != null) {
                item.setVisible(from(item, timingBeltChoiceIsSet));
            }
        }
    }

    public static MaintenanceItemVisibility from(CarServicePercentageResponse item, boolean timingBeltChoiceIsSet) {
        boolean open = isOpenCard(item, timingBeltChoiceIsSet);
        boolean hasKm = item.getIntervalKm() != null && item.getIntervalKm() > 0;
        boolean hasMonth = item.getIntervalMonth() != null && item.getIntervalMonth() > 0;
        return MaintenanceItemVisibility.builder()
                .metrics(open)
                .mileage(open && hasKm)
                .time(open && hasMonth)
                .lastDate(open && item.getLastServiceDate() != null && !item.getLastServiceDate().isBlank())
                .nextMileage(open && hasKm)
                .nextDate(open && hasMonth)
                .build();
    }

    private static boolean isOpenCard(CarServicePercentageResponse item, boolean timingBeltChoiceIsSet) {
        String serviceName = item.getServiceName() == null ? "" : item.getServiceName().trim();
        if ("Timing Belt".equals(serviceName) && timingBeltChoiceIsSet) {
            return true;
        }
        if (Boolean.FALSE.equals(item.getEditable()) || "EDITED_BY_PARTNER".equals(item.getStatus())) {
            return true;
        }
        int lastKm = item.getLastServiceKm() == null ? 0 : item.getLastServiceKm();
        return lastKm != 0 || "never_serviced".equals(item.getServicedStatus());
    }
}
