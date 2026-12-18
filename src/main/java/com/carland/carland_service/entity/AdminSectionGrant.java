package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * tr: Bütün yardımcılar için tek anahtar. Satır yoksa başlık kapalıdır.
 * en: One switch shared by every helper. A missing row means the section is closed.
 */
@Entity
@Table(name = "admin_section_grant")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdminSectionGrant {

    @Id
    @Column(name = "section_key", length = 64)
    String sectionKey;

    @Column(nullable = false)
    boolean enabled;
}
