package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * tr: Admin banner. Şube satırına bağlı değil; branchId elle de yazılır.
 *     type: service, adds, info, promo. promo info ile aynıdır; ek olarak context tutar.
 *     title, description ve context az metnidir. titleEn, descriptionEn, contextEn ve ru karşılıkları
 *     doluysa banner üç dildir; mobil Accept-Language ile birini seçer. Hepsi boşsa eski tek dil:
 *     lang az, en veya ru, boş lang az sayılır. expireDate Bakü günüdür; boşsa süresiz.
 *     percent isteğe bağlıdır; DB'de 0–100 rakam durur. Mobil Accept-Language ile biçimli metin alır.
 *     Silme satırı silmez, status=deactive olur. Liste yalnız active okur.
 *     active geri dönüşü admin ekranında yok; DB'de elle SQL.
 * en: Admin banner. branchId is stored on its own and can be typed by hand.
 *     type is service, adds, info, or promo. promo matches info and also stores context.
 *     title, description and context are the az copy. When the en and ru columns are filled the banner
 *     holds three languages and mobile picks one with Accept-Language. When those columns are empty the
 *     row is a legacy single language: lang is az, en, or ru, and a blank lang counts as az.
 *     expireDate is a Baku date; blank never expires.
 *     percent is optional; the column stores a 0–100 number. Mobile receives a label for Accept-Language.
 *     Delete sets status=deactive. The list reads active only.
 *     Turning a row active again is a manual SQL update.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "banners")
public class Banner {

    public static final String ACTIVE = "active";
    public static final String DEACTIVE = "deactive";
    public static final String SERVICE = "service";
    public static final String ADDS = "adds";
    public static final String INFO = "info";
    public static final String PROMO = "promo";
    public static final String AZ = "az";
    public static final String EN = "en";
    public static final String RU = "ru";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 255)
    String title;

    @Column(nullable = false, length = 4000)
    String description;

    /** tr: İngilizce başlık. Boşsa satır tek dillidir. / en: English title. Blank means a single-language row. */
    @Column(name = "title_en", length = 255)
    String titleEn;

    /** tr: Rusça başlık. / en: Russian title. */
    @Column(name = "title_ru", length = 255)
    String titleRu;

    /** tr: İngilizce açıklama. / en: English description. */
    @Column(name = "description_en", length = 4000)
    String descriptionEn;

    /** tr: Rusça açıklama. / en: Russian description. */
    @Column(name = "description_ru", length = 4000)
    String descriptionRu;

    /** tr: Yalnız service. adds, info ve promo boş kalır. / en: Service only. Empty for adds, info and promo. */
    @Column(name = "branch_id", nullable = true)
    Long branchId;

    /** tr: service, adds, info veya promo. Eski satır null ise service sayılır. / en: service, adds, info or promo. A null legacy row counts as service. */
    @Column(name = "banner_type", length = 16)
    String type;

    /** tr: Yalnız promo. Diğer tipler boş kalır. / en: Promo only. Empty for the other types. */
    @Column(length = 4000)
    String context;

    /** tr: Promo İngilizce context. / en: English promo context. */
    @Column(name = "context_en", length = 4000)
    String contextEn;

    /** tr: Promo Rusça context. / en: Russian promo context. */
    @Column(name = "context_ru", length = 4000)
    String contextRu;

    /** tr: Yalnız promo tipi. Bir banner bir promo. / en: Promo type only. One banner, one promo. */
    @Column(name = "promo_id", unique = true)
    Long promoId;

    /** tr: adds, info ve promo. Boş olabilir. / en: adds, info and promo. May be empty. */
    @Column(length = 2000)
    String url;

    /** tr: Slayt sırası. Küçük sayı önde. Boş olanlar sonda. / en: Slide order. Smaller numbers come first. Nulls go last. */
    @Column(name = "sort_order")
    Integer sortOrder;

    /**
     * tr: İsteğe bağlı yüzde. DB'de 0–100 rakam. Boşsa mobil göstermez.
     * en: Optional percent. The column stores a 0–100 number. Mobile hides a null value.
     */
    @Column(name = "percent")
    Integer percent;

    /**
     * tr: Yalnız en/ru kolonları boş olan eski satır. Üç dil doluysa title kolonu az'dır ve lang az kalır.
     * en: Legacy single-language rows only. When en and ru are filled, the title column is az and lang stays az.
     */
    @Column(length = 8)
    String lang;

    /** tr: Bakü takvimi. Bu gün dahil görünür. Boşsa süresiz. / en: Baku calendar date. Visible through this day. Blank never expires. */
    @Column(name = "expire_date")
    LocalDate expireDate;

    @Builder.Default
    @Column(nullable = false)
    Boolean showing = false;

    @Builder.Default
    @Column(nullable = false, length = 16)
    String status = ACTIVE;

    @PrePersist
    void onCreate() {
        if (showing == null) {
            showing = false;
        }
        if (status == null || status.isBlank()) {
            status = ACTIVE;
        }
        if (type == null || type.isBlank()) {
            type = SERVICE;
        }
        if (lang == null || lang.isBlank()) {
            lang = AZ;
        }
    }
}
