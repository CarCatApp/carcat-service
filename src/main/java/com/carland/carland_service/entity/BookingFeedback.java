package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.AccessLevel;

import java.time.OffsetDateTime;

/**
 * tr: Tamamlanmış bir rezervin geri bildirimi. Eski {@code feedbacks} ve {@code ratings} tablolarından ayrıdır.
 *     Booking başına bir satır. Şube ortalaması yalnız {@code submitted} puanlardan yazılır.
 * en: Feedback for one completed booking. Separate from {@code feedbacks} and {@code ratings}.
 *     One row per booking. The branch average is written only from {@code submitted} scores.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(
        name = "booking_feedbacks",
        uniqueConstraints = @UniqueConstraint(name = "uk_booking_feedback_booking", columnNames = "booking_id"),
        indexes = {
                @Index(name = "idx_booking_feedback_branch_status", columnList = "branch_id, visibility_status"),
                @Index(name = "idx_booking_feedback_partner_status", columnList = "partner_id, visibility_status")
        }
)
public class BookingFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "booking_id", nullable = false)
    Long bookingId;

    @Column(name = "branch_id", nullable = false)
    Long branchId;

    @Column(name = "partner_id")
    Long partnerId;

    @Column(name = "customer_user_id", nullable = false)
    Long customerUserId;

    /** sent, seen, rejected, submitted */
    @Column(name = "visibility_status", nullable = false, length = 16)
    String visibilityStatus;

    /** 1–5. Dolu yalnız submitted satırda. */
    Integer rating;

    @Column(length = 1000)
    String note;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime createdAt;

    @Column(name = "seen_at", columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime seenAt;

    @Column(name = "reacted_at", columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime reactedAt;
}
