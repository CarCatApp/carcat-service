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
 * tr: Mobil banner listesinin faiz süzgeci. Tek satır, id = 1.
 *     all: hepsi. with: yalnız % dolu. without: yalnız % boş.
 *     Satır yoksa liste hepsini döner.
 * en: Percent filter for the mobile banner list. One row, id = 1.
 *     all: every banner. with: only a filled %. without: only a blank %.
 *     A missing row returns every banner.
 */
@Entity
@Table(name = "banner_list_settings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BannerListSettings {

    public static final long ROW_ID = 1L;
    public static final String ALL = "all";
    public static final String WITH = "with";
    public static final String WITHOUT = "without";

    @Id
    Long id;

    @Column(name = "percent_mode", nullable = false, length = 16)
    String percentMode;
}
