package com.carland.carland_service.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * tr: Partner şubesi. {@code rating} ve {@code ratingCount} submitted booking feedback yazılınca güncellenir. GET kolonu okur.
 * en: Partner branch. {@code rating} / {@code ratingCount} update when a booking feedback is submitted. GET reads the columns.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "branches")
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partner_id", nullable = false,
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    Partner partner;

    @Column(nullable = false)
    String name;

    String address;

    /** tr: Xülasədəki şəhər. Ünvan küçə kimi qalır. / en: City under the center count. Address stays the street. */
    @Column(length = 64)
    String city;

    Double lat;

    Double lng;

    @Column(name = "contact_phone", length = 32)
    String contactPhone;

    /** Köhnə tək aralıq. Həftə içi saatı ilə eyni yazılır ki, köhnə cavab boş qalmasın. */
    @Column(name = "working_hours", length = 512)
    String workingHours;

    @Column(name = "working_hours_weekday", length = 32)
    String workingHoursWeekday;

    /** Köhnə birləşmiş həftə sonu. Şənbə və bazar eyni olanda yenidən yazılır. */
    @Column(name = "working_hours_weekend", length = 32)
    String workingHoursWeekend;

    @Column(name = "working_hours_saturday", length = 32)
    String workingHoursSaturday;

    @Column(name = "working_hours_sunday", length = 32)
    String workingHoursSunday;

    @Builder.Default
    Boolean verified = false;

    @Column(length = 512)
    String photo;

    @Column(length = 64)
    String instagram;

    @Column(name = "contact_email", length = 128)
    String contactEmail;

    /**
     * tr: Submitted booking feedback puanlarının ortalaması. Eski ratings tablosu bu kolonu yazmaz.
     * en: Average of submitted booking-feedback scores. The old ratings table does not write this column.
     */
    Double rating;

    /**
     * tr: Puanı dolu submitted booking feedback adedi.
     * en: Count of submitted booking feedbacks that have a score.
     */
    @Builder.Default
    @Column(name = "rating_count")
    Long ratingCount = 0L;

    @OneToMany(mappedBy = "branch")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    List<Rating> ratings = new ArrayList<>();

    @Builder.Default
    @Column(nullable = false)
    Boolean active = true;

    /**
     * tr: Tamamlama yolu. Boş qalan köhnə sətir webhook sayılır. Yeni şöbə detailed açılır.
     * en: How a branch completes a booking. A blank legacy row counts as webhook. A new branch opens as detailed.
     */
    @Column(name = "completion_mode", length = 16)
    String completionMode;

    LocalDateTime createdAt;

    LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (active == null) {
            active = true;
        }
        if (ratingCount == null) {
            ratingCount = 0L;
        }
        if (verified == null) {
            verified = false;
        }
        if (completionMode == null || completionMode.isBlank()) {
            completionMode = BranchCompletion.DETAILED;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
