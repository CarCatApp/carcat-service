package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AdminBannerSaveRequest;
import com.carland.carland_service.dto.response.AdminBannerBranchOption;
import com.carland.carland_service.dto.response.AdminBannerRow;
import com.carland.carland_service.dto.response.BannerItem;
import com.carland.carland_service.dto.response.BannerPercentMode;
import com.carland.carland_service.entity.Banner;
import com.carland.carland_service.entity.BannerListSettings;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Promo;
import com.carland.carland_service.enums.PartnerId;
import com.carland.carland_service.exceptions.AlreadyExistsException;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BannerListSettingsRepository;
import com.carland.carland_service.repository.BannerRepository;
import com.carland.carland_service.repository.PromoRepository;
import com.carland.carland_service.repository.BranchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * tr: Admin banner. Redis yok. showing=true birden fazla olabilir.
 *     Sıra sortOrder küçükten büyüğe, aynı sayıda id büyük önde.
 *     service branchId ister. adds, info ve promo fotoğraf ister, url boş kalabilir.
 *     promo ayrıca üç dilde context ve tek promoId ister. Aynı promo ikinci banner'a yazılmaz.
 *     Yeni kayıt title, description ve context'i az, en, ru olarak aynı id'de tutar.
 *     Mobil Accept-Language ile o dilin metnini alır. en/ru kolonları boş eski satır tek dildir; lang az, en, ru, boş lang az.
 *     Liste dönmeden expireDate'i Bakü gününden önce olan showing kapanır, sonra liste döner.
 *     percent isteğe bağlıdır. Panel yalnız rakam yazar, örn. 15. Boşsa null kalır.
 *     Mobil Accept-Language ile biçimli metin alır: az "15% endirim", en "15% off", ru "скидка 15%".
 *     Mobil liste banner_list_settings.percent_mode okur: all hepsi, with yalnız % dolu, without yalnız % boş.
 *     Satır yoksa all. Tek banner bu süzgeci uygulamaz. Admin tablo bütün satırları gösterir.
 *     Fotoğraf photo:banner:{bannerId}. Yazan replaceBannerPhoto, commit sonrası evict.
 * en: Admin banner. No Redis. More than one row may have showing=true.
 *     Order is sortOrder ascending, then larger id first.
 *     service requires branchId. adds, info and promo require a photo; url may be empty.
 *     promo also requires context in az, en and ru, and one promoId. The same promo cannot sit on a second banner.
 *     A new row stores title, description and context for az, en and ru on the same id.
 *     Mobile receives that language from Accept-Language. A legacy row with empty en/ru columns is one language:
 *     lang is az, en or ru, and a blank lang is az.
 *     Before a list returns, showing is turned off when expireDate is before today's Baku date.
 *     percent is optional. The panel stores digits only, e.g. 15. Blank stays null.
 *     Mobile receives an Accept-Language label: az "15% endirim", en "15% off", ru "скидка 15%".
 *     The mobile list reads banner_list_settings.percent_mode: all, with (filled %), or without (blank %).
 *     A missing row is all. One banner by id skips this filter. The admin table still shows every row.
 *     Photo key photo:banner:{bannerId}. replaceBannerPhoto evicts it after commit.
 */
@Service
@RequiredArgsConstructor
public class AdminBannerService {

    static final int TITLE_MAX = 255;
    static final int DESCRIPTION_MAX = 4000;
    static final int DESCRIPTION_MIN = 3;
    static final int CONTEXT_MAX = 4000;
    static final int URL_MAX = 2000;
    static final ZoneId BAKU = ZoneId.of("Asia/Baku");

    private final BannerRepository bannerRepository;
    private final BranchRepository branchRepository;
    private final PhotoService photoService;
    private final PromoRepository promoRepository;
    private final BannerListSettingsRepository bannerListSettingsRepository;

    /**
     * tr: Tek banner. status=active ve showing=true. Yoksa veya kapalıysa 404.
     *     Çağrıdan önce süresi geçen showing kapanır.
     * en: One banner. status=active and showing=true. Missing or closed is 404.
     *     A passed expire date turns showing off before the read.
     */
    @Transactional
    public BannerItem visibleById(Long id, String lang) {
        closeExpired();
        Banner banner = bannerRepository.findById(id == null ? -1L : id)
                .orElseThrow(() -> new ResourceNotFoundException("banner not found"));
        if (!Banner.ACTIVE.equals(banner.getStatus()) || !Boolean.TRUE.equals(banner.getShowing())) {
            throw new ResourceNotFoundException("banner not found");
        }
        return toItem(banner, lang);
    }

    @Transactional
    public List<BannerItem> visible(String lang) {
        closeExpired();
        String wanted = AppAnnouncementHeaders.language(lang);
        String mode = currentPercentMode();
        return bannerRepository.findVisible(Banner.ACTIVE).stream()
                .filter(banner -> serves(banner, wanted))
                .filter(banner -> keepsPercent(banner, mode))
                .map(banner -> toItem(banner, wanted))
                .toList();
    }

    /**
     * tr: Köhnə Hyper müştəri. Başqa servisin branchId'si düşer. branchId boş olan adds/info kalır.
     * en: Old Hyper customer. A branchId that is not Hyper is dropped. adds/info with an empty branchId stay.
     */
    @Transactional
    public List<BannerItem> visibleForOldHyper(String lang) {
        Set<Long> hyperBranchIds = new HashSet<>();
        List<Branch> hyperBranches = branchRepository.findByPartnerIdOrderByIdAsc(PartnerId.HYPER.getId());
        if (hyperBranches != null) {
            for (Branch branch : hyperBranches) {
                if (branch != null && branch.getId() != null) {
                    hyperBranchIds.add(branch.getId());
                }
            }
        }
        closeExpired();
        String wanted = AppAnnouncementHeaders.language(lang);
        String mode = currentPercentMode();
        return bannerRepository.findVisible(Banner.ACTIVE).stream()
                .filter(banner -> banner.getBranchId() == null || hyperBranchIds.contains(banner.getBranchId()))
                .filter(banner -> serves(banner, wanted))
                .filter(banner -> keepsPercent(banner, mode))
                .map(banner -> toItem(banner, wanted))
                .toList();
    }

    /**
     * tr: Kayıtlı faiz durumu. Satır yoksa veya değer bozuksa all.
     * en: Stored percent mode. A missing or unknown value is all.
     */
    @Transactional(readOnly = true)
    public BannerPercentMode percentMode() {
        return BannerPercentMode.builder().mode(currentPercentMode()).build();
    }

    /**
     * tr: Knob bir sonraki duruma geçer. all, with, without.
     * en: The knob stores the next mode. all, with, without.
     */
    @Transactional
    public BannerPercentMode savePercentMode(String raw) {
        String mode = readPercentMode(raw);
        BannerListSettings row = bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)
                .orElseGet(() -> BannerListSettings.builder()
                        .id(BannerListSettings.ROW_ID)
                        .percentMode(BannerListSettings.ALL)
                        .build());
        row.setPercentMode(mode);
        bannerListSettingsRepository.save(row);
        return BannerPercentMode.builder().mode(mode).build();
    }

    @Transactional
    public List<AdminBannerRow> active() {
        closeExpired();
        return bannerRepository.findActiveOrdered(Banner.ACTIVE).stream()
                .map(this::toRow)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminBannerBranchOption> branches() {
        return branchRepository.findActiveWithActivePartner().stream()
                .sorted(Comparator
                        .comparing((Branch branch) -> branch.getName() == null ? "" : branch.getName(),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Branch::getId, Comparator.nullsLast(Long::compareTo)))
                .map(branch -> AdminBannerBranchOption.builder()
                        .id(branch.getId())
                        .name(branch.getName())
                        .build())
                .toList();
    }

    @Transactional
    public AdminBannerRow create(AdminBannerSaveRequest body) {
        return create(body, null);
    }

    @Transactional
    public AdminBannerRow create(AdminBannerSaveRequest body, MultipartFile file) {
        String type = readType(body == null ? null : body.getType());
        if (needsPhoto(type) && (file == null || file.isEmpty())) {
            throw MissingFieldException.required("file");
        }
        Copy az = readCopy(type, body, Banner.AZ);
        Copy en = readCopy(type, body, Banner.EN);
        Copy ru = readCopy(type, body, Banner.RU);
        Banner banner = Banner.builder()
                .title(az.title())
                .description(az.description())
                .context(az.context())
                .titleEn(en.title())
                .descriptionEn(en.description())
                .contextEn(en.context())
                .titleRu(ru.title())
                .descriptionRu(ru.description())
                .contextRu(ru.context())
                .promoId(readPromoId(type, body == null ? null : body.getPromoId(), null))
                .lang(Banner.AZ)
                .expireDate(body == null ? null : body.getExpireDate())
                .type(type)
                .branchId(readBranchId(type, body))
                .url(readUrl(type, body == null ? null : body.getUrl()))
                .sortOrder(readSortOrder(body == null ? null : body.getSortOrder()))
                .percent(readPercent(body == null ? null : body.getPercent()))
                .showing(false)
                .status(Banner.ACTIVE)
                .build();
        banner = bannerRepository.save(banner);
        linkPromo(banner, null);
        if (needsPhoto(type)) {
            photoService.replaceBannerPhoto(file, banner.getId());
        }
        return toRow(banner);
    }

    @Transactional
    public AdminBannerRow replacePhoto(Long id, MultipartFile file) {
        Banner banner = requireBanner(id);
        if (!needsPhoto(storedType(banner))) {
            throw new InvalidStatusException("banner photo is only for adds, info and promo");
        }
        photoService.replaceBannerPhoto(file, banner.getId());
        return toRow(banner);
    }

    @Transactional
    public AdminBannerRow update(Long id, AdminBannerSaveRequest body) {
        Banner banner = requireBanner(id);
        if (body == null) {
            throw new MissingFieldException("body is required");
        }
        if (body.getStatus() != null) {
            if (!Banner.DEACTIVE.equals(body.getStatus())) {
                throw new InvalidStatusException("status can only be set to deactive");
            }
            banner.setStatus(Banner.DEACTIVE);
            return toRow(bannerRepository.save(banner));
        }
        boolean text = body.getTitle() != null || body.getDescription() != null || body.getContext() != null
                || body.getTitleEn() != null || body.getDescriptionEn() != null || body.getContextEn() != null
                || body.getTitleRu() != null || body.getDescriptionRu() != null || body.getContextRu() != null
                || body.getPromoId() != null || body.getBranchId() != null || body.getSortOrder() != null
                || body.getUrl() != null || body.getExpireDate() != null || body.getPercent() != null;
        if (text) {
            String type = storedType(banner);
            Long previousPromoId = banner.getPromoId();
            Copy az = readCopy(type, body, Banner.AZ);
            Copy en = readCopy(type, body, Banner.EN);
            Copy ru = readCopy(type, body, Banner.RU);
            banner.setTitle(az.title());
            banner.setDescription(az.description());
            banner.setContext(az.context());
            banner.setTitleEn(en.title());
            banner.setDescriptionEn(en.description());
            banner.setContextEn(en.context());
            banner.setTitleRu(ru.title());
            banner.setDescriptionRu(ru.description());
            banner.setContextRu(ru.context());
            banner.setLang(Banner.AZ);
            banner.setExpireDate(body.getExpireDate());
            banner.setPercent(readPercent(body.getPercent()));
            if (body.getSortOrder() != null) {
                banner.setSortOrder(body.getSortOrder());
            }
            if (Banner.SERVICE.equals(type)) {
                banner.setBranchId(readBranchId(type, body));
                banner.setUrl(null);
                banner.setPromoId(null);
            } else {
                banner.setBranchId(null);
                banner.setPromoId(readPromoId(type, body.getPromoId(), banner.getId()));
                if (body.getUrl() != null) {
                    banner.setUrl(readUrl(type, body.getUrl()));
                }
            }
            bannerRepository.save(banner);
            linkPromo(banner, previousPromoId);
            return toRow(banner);
        } else if (body.getShowing() != null) {
            if (Boolean.TRUE.equals(body.getShowing()) && isExpired(banner.getExpireDate(), LocalDate.now(BAKU))) {
                throw new InvalidStatusException("expireDate has passed");
            }
            banner.setShowing(body.getShowing());
        } else {
            throw MissingFieldException.required("title");
        }
        return toRow(bannerRepository.save(banner));
    }

    private Banner requireBanner(Long id) {
        if (id == null) {
            throw new ResourceNotFoundException("banner not found");
        }
        return bannerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("banner not found"));
    }

    private BannerItem toItem(Banner banner, String lang) {
        String wanted = AppAnnouncementHeaders.language(lang);
        Resolved copy = resolve(banner, wanted);
        return BannerItem.builder()
                .id(banner.getId())
                .type(storedType(banner))
                .lang(copy.lang())
                .title(copy.title())
                .description(copy.description())
                .context(copy.context())
                .promoId(banner.getPromoId())
                .expireDate(banner.getExpireDate())
                .branchId(banner.getBranchId())
                .url(banner.getUrl())
                .sortOrder(banner.getSortOrder())
                .percent(formatPercent(banner.getPercent(), wanted))
                .showing(Boolean.TRUE.equals(banner.getShowing()))
                .status(banner.getStatus())
                .build();
    }

    private AdminBannerRow toRow(Banner banner) {
        return AdminBannerRow.builder()
                .id(banner.getId())
                .type(storedType(banner))
                .lang(storedLang(banner))
                .title(banner.getTitle())
                .description(banner.getDescription())
                .context(banner.getContext())
                .titleEn(banner.getTitleEn())
                .descriptionEn(banner.getDescriptionEn())
                .contextEn(banner.getContextEn())
                .titleRu(banner.getTitleRu())
                .descriptionRu(banner.getDescriptionRu())
                .contextRu(banner.getContextRu())
                .promoId(banner.getPromoId())
                .expireDate(banner.getExpireDate())
                .branchId(banner.getBranchId())
                .url(banner.getUrl())
                .sortOrder(banner.getSortOrder())
                .percent(digits(banner.getPercent()))
                .showing(Boolean.TRUE.equals(banner.getShowing()))
                .status(banner.getStatus())
                .build();
    }

    private void closeExpired() {
        LocalDate today = LocalDate.now(BAKU);
        List<Banner> expired = bannerRepository.findExpiredShowing(Banner.ACTIVE, today);
        if (expired == null || expired.isEmpty()) {
            return;
        }
        for (Banner banner : expired) {
            banner.setShowing(false);
        }
        bannerRepository.saveAll(expired);
        bannerRepository.flush();
    }

    static boolean isExpired(LocalDate expireDate, LocalDate today) {
        return expireDate != null && expireDate.isBefore(today);
    }

    public static LocalDate parseExpireDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeException ex) {
            throw new InvalidStatusException("expireDate must be yyyy-MM-dd");
        }
    }

    /**
     * tr: %. null veya boşsa null. Yalnız rakam, 0–100. Boşluk ve yazı reddedilir.
     * en: %. null or empty is null. Digits only, 0–100. Spaces and letters are rejected.
     */
    public static Integer parsePercent(String raw) {
        return readPercent(raw);
    }

    static Integer readPercent(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        if (!raw.matches("0|[1-9]\\d{0,2}")) {
            throw new InvalidStatusException("% must be a whole number from 0 to 100");
        }
        int percent = Integer.parseInt(raw);
        if (percent > 100) {
            throw new InvalidStatusException("% must be a whole number from 0 to 100");
        }
        return percent;
    }

    static String digits(Integer percent) {
        return percent == null ? null : String.valueOf(percent);
    }

    /**
     * tr: Mobil % metni. Accept-Language az, en, ru. Boş yüzde null kalır.
     * en: Mobile % label. Accept-Language az, en, ru. A blank percent stays null.
     */
    static String formatPercent(Integer percent, String lang) {
        if (percent == null) {
            return null;
        }
        String wanted = AppAnnouncementHeaders.language(lang);
        return switch (wanted) {
            case Banner.EN -> percent + "% off";
            case Banner.RU -> "скидка " + percent + "%";
            default -> percent + "% endirim";
        };
    }

    static String storedType(Banner banner) {
        if (banner.getType() == null || banner.getType().isBlank()) {
            return Banner.SERVICE;
        }
        return banner.getType();
    }

    static String storedLang(Banner banner) {
        if (banner.getLang() == null || banner.getLang().isBlank()) {
            return Banner.AZ;
        }
        return banner.getLang();
    }

    /**
     * tr: en veya ru metni doluysa banner üç dildir ve her Accept-Language için döner.
     *     İkisi de boşsa yalnız lang eşleşince döner.
     * en: A filled en or ru copy is a three-language banner and is returned for every Accept-Language.
     *     When both are empty the row is returned only for its lang.
     */
    static boolean serves(Banner banner, String lang) {
        if (multilingual(banner)) {
            return true;
        }
        return lang.equals(storedLang(banner));
    }

    static boolean multilingual(Banner banner) {
        return filled(banner.getTitleEn()) || filled(banner.getTitleRu())
                || filled(banner.getDescriptionEn()) || filled(banner.getDescriptionRu())
                || filled(banner.getContextEn()) || filled(banner.getContextRu());
    }

    static Resolved resolve(Banner banner, String wanted) {
        if (!multilingual(banner)) {
            return new Resolved(storedLang(banner), banner.getTitle(), banner.getDescription(), banner.getContext());
        }
        String lang = languageOf(wanted, banner.getTitle(), banner.getTitleEn(), banner.getTitleRu());
        return new Resolved(
                lang,
                textOf(lang, banner.getTitle(), banner.getTitleEn(), banner.getTitleRu()),
                textOf(lang, banner.getDescription(), banner.getDescriptionEn(), banner.getDescriptionRu()),
                contextOf(banner, lang));
    }

    private static String contextOf(Banner banner, String lang) {
        if (!filled(banner.getContext()) && !filled(banner.getContextEn()) && !filled(banner.getContextRu())) {
            return null;
        }
        String value = textOf(lang, banner.getContext(), banner.getContextEn(), banner.getContextRu());
        return filled(value) ? value : null;
    }

    static String languageOf(String wanted, String az, String en, String ru) {
        if (Banner.EN.equals(wanted) && filled(en)) {
            return Banner.EN;
        }
        if (Banner.RU.equals(wanted) && filled(ru)) {
            return Banner.RU;
        }
        if (filled(az)) {
            return Banner.AZ;
        }
        if (filled(en)) {
            return Banner.EN;
        }
        if (filled(ru)) {
            return Banner.RU;
        }
        return Banner.AZ;
    }

    static String textOf(String lang, String az, String en, String ru) {
        String value = switch (lang) {
            case Banner.EN -> en;
            case Banner.RU -> ru;
            default -> az;
        };
        return value == null ? null : value.trim();
    }

    private static boolean filled(String value) {
        return value != null && !value.isBlank();
    }

    static boolean needsPhoto(String type) {
        return Banner.ADDS.equals(type) || Banner.INFO.equals(type) || Banner.PROMO.equals(type);
    }

    private static String readType(String raw) {
        if (raw == null || raw.isBlank()) {
            return Banner.SERVICE;
        }
        String type = raw.trim().toLowerCase(Locale.ROOT);
        if (!Banner.SERVICE.equals(type) && !Banner.ADDS.equals(type)
                && !Banner.INFO.equals(type) && !Banner.PROMO.equals(type)) {
            throw new InvalidStatusException("type must be service, adds, info or promo");
        }
        return type;
    }

    private Long readPromoId(String type, Long promoId, Long selfId) {
        if (!Banner.PROMO.equals(type)) {
            return null;
        }
        if (promoId == null) {
            throw MissingFieldException.required("promoId");
        }
        if (!promoRepository.existsById(promoId)) {
            throw new ResourceNotFoundException("promo not found");
        }
        bannerRepository.findByPromoId(promoId).ifPresent(other -> {
            if (selfId == null || !selfId.equals(other.getId())) {
                throw new AlreadyExistsException("promo is already linked to a banner");
            }
        });
        return promoId;
    }

    private void linkPromo(Banner banner, Long previousPromoId) {
        Long next = banner.getPromoId();
        if (previousPromoId != null && !previousPromoId.equals(next)) {
            promoRepository.findById(previousPromoId).ifPresent(old -> {
                if (banner.getId() != null && banner.getId().equals(old.getBannerId())) {
                    old.setBannerId(null);
                    promoRepository.save(old);
                }
            });
        }
        if (next == null) {
            return;
        }
        promoRepository.findById(next).ifPresent(promo -> {
            promo.setBannerId(banner.getId());
            promoRepository.save(promo);
        });
    }

    private static Copy readCopy(String type, AdminBannerSaveRequest body, String lang) {
        String titleField = field(lang, "title");
        String descriptionField = field(lang, "description");
        String contextField = field(lang, "context");
        return new Copy(
                readTitle(text(body, lang, "title"), titleField),
                readDescription(text(body, lang, "description"), descriptionField),
                readContext(type, text(body, lang, "context"), contextField));
    }

    private static String field(String lang, String name) {
        if (Banner.EN.equals(lang)) {
            return name + "En";
        }
        if (Banner.RU.equals(lang)) {
            return name + "Ru";
        }
        return name;
    }

    private static String text(AdminBannerSaveRequest body, String lang, String name) {
        if (body == null) {
            return null;
        }
        if ("title".equals(name)) {
            if (Banner.EN.equals(lang)) {
                return body.getTitleEn();
            }
            if (Banner.RU.equals(lang)) {
                return body.getTitleRu();
            }
            return body.getTitle();
        }
        if ("description".equals(name)) {
            if (Banner.EN.equals(lang)) {
                return body.getDescriptionEn();
            }
            if (Banner.RU.equals(lang)) {
                return body.getDescriptionRu();
            }
            return body.getDescription();
        }
        if (Banner.EN.equals(lang)) {
            return body.getContextEn();
        }
        if (Banner.RU.equals(lang)) {
            return body.getContextRu();
        }
        return body.getContext();
    }

    private static String readContext(String type, String raw, String field) {
        if (!Banner.PROMO.equals(type)) {
            return null;
        }
        if (raw == null || raw.isBlank()) {
            throw MissingFieldException.required(field);
        }
        String context = raw.trim();
        if (context.length() > CONTEXT_MAX) {
            throw new MissingFieldException(field + " is too long");
        }
        return context;
    }

    private static String readTitle(String raw, String field) {
        if (raw == null || raw.trim().isEmpty()) {
            throw MissingFieldException.required(field);
        }
        String title = raw.trim();
        if (title.length() > TITLE_MAX) {
            throw new MissingFieldException(field + " is too long");
        }
        return title;
    }

    private static String readDescription(String raw, String field) {
        if (raw == null || raw.trim().isEmpty()) {
            throw MissingFieldException.required(field);
        }
        String description = raw.trim();
        if (description.length() < DESCRIPTION_MIN) {
            throw new MissingFieldException(field + " must be at least 3 characters");
        }
        if (description.length() > DESCRIPTION_MAX) {
            throw new MissingFieldException(field + " is too long");
        }
        return description;
    }

    private record Copy(String title, String description, String context) {}

    record Resolved(String lang, String title, String description, String context) {}

    private static Long readBranchId(String type, AdminBannerSaveRequest body) {
        if (!Banner.SERVICE.equals(type)) {
            return null;
        }
        if (body == null || body.getBranchId() == null) {
            throw MissingFieldException.required("branchId");
        }
        return body.getBranchId();
    }

    private static String readUrl(String type, String raw) {
        if (Banner.SERVICE.equals(type)) {
            return null;
        }
        if (raw == null) {
            return null;
        }
        String url = raw.trim();
        if (url.isEmpty()) {
            return null;
        }
        if (url.length() > URL_MAX) {
            throw new MissingFieldException("url is too long");
        }
        return url;
    }

    private static Integer readSortOrder(Integer sortOrder) {
        return sortOrder == null ? 0 : sortOrder;
    }

    private String currentPercentMode() {
        return bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)
                .map(BannerListSettings::getPercentMode)
                .map(AdminBannerService::storedPercentMode)
                .orElse(BannerListSettings.ALL);
    }

    static String storedPercentMode(String raw) {
        if (BannerListSettings.WITH.equals(raw) || BannerListSettings.WITHOUT.equals(raw)
                || BannerListSettings.ALL.equals(raw)) {
            return raw;
        }
        return BannerListSettings.ALL;
    }

    static String readPercentMode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw MissingFieldException.required("mode");
        }
        String mode = raw.trim().toLowerCase(Locale.ROOT);
        if (!BannerListSettings.ALL.equals(mode) && !BannerListSettings.WITH.equals(mode)
                && !BannerListSettings.WITHOUT.equals(mode)) {
            throw new InvalidStatusException("mode must be all, with or without");
        }
        return mode;
    }

    static boolean keepsPercent(Banner banner, String mode) {
        if (BannerListSettings.WITH.equals(mode)) {
            return banner.getPercent() != null;
        }
        if (BannerListSettings.WITHOUT.equals(mode)) {
            return banner.getPercent() == null;
        }
        return true;
    }
}
