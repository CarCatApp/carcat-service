package com.carland.carland_service.dto.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BookingTimelineItem {

    /** created, pending, confirmed, auto_accepted, processing, completed, rejected, cancelled, no_show */
    String status;
    /** ISO-8601. Missing stamp is omitted; the panel shows —. */
    String at;
    Integer durationMinutes;
    /** acceptance, vs_appointment, execution, since_previous */
    String durationType;
    Boolean live;
    /** Instant the live counter starts from. */
    String liveFrom;
    Boolean liveSigned;
    String changedByRole;
    String reason;
}
