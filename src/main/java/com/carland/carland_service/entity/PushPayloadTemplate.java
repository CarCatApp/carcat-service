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

/**
 * tr: Admin push'unun açacağı ekran şablonu. Kampanyaya kopyalanır, gönderimde değişmez.
 * en: Screen template copied onto an admin push. The campaign keeps that copy.
 */
@Entity
@Table(name = "push_payload_templates")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PushPayloadTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 80)
    String name;

    @Column(nullable = false, length = 8)
    String version;

    @Column(nullable = false, length = 64)
    String screen;

    @Column(name = "payload_type", nullable = false, length = 64)
    String payloadType;

    @Column(length = 500)
    String link;
}
