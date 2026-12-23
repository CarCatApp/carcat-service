package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.OffsetDateTime;

/**
 * tr: İkon kampanyası değişikliği. Kim, ne zaman, eski ve yeni değer.
 * en: App-icon campaign change. Who, when, old and new values.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "app_icon_campaign_audit")
public class AppIconCampaignAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "campaign_id")
    Long campaignId;

    @Column(nullable = false, length = 64)
    String actor;

    @Column(nullable = false, length = 16)
    String action;

    @Column(name = "old_value", length = 512)
    String oldValue;

    @Column(name = "new_value", length = 512)
    String newValue;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime createdAt;
}
