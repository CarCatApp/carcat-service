package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.dto.response.CarVinServiceHistoryResponse;
import com.carland.carland_service.dto.response.VisitHistoryResponse;
import com.carland.carland_service.entity.BodyType;
import com.carland.carland_service.entity.Brand;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.entity.Model;
import com.carland.carland_service.entity.ModelYear;
import com.carland.carland_service.entity.TransmissionType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Redis read-through cache. Miss or Redis down → DB. HIT is logged with log.info.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisCacheService {

    private static final Duration PHOTO_TTL = Duration.ofHours(1);
    private static final Duration CATALOG_TTL = Duration.ofDays(30);

    /**
     * history:v2 7 gün yaşar. Webhook POST/PUT anahtarı commit sonrası siler; o zaman bir sonraki
     * geçmiş isteği Hyper'a gider. PUT gelmezse ekran en fazla 7 gün eski kalır. Süre bitince
     * miss yeni gövdeyi yine 7 gün yazar. Süresiz veya 7 günden uzun anahtar ilk okumada 7 güne
     * kesilir. Pencere içindeki okuma süreyi uzatmaz.
     * history:v2 lives 7 days. Webhook POST/PUT drops the key after commit, so the next history
     * read goes to Hyper. Without a PUT the screen can stay stale for up to 7 days. After expiry
     * the miss stores the new body for another 7 days. A persistent key, or one living longer
     * than 7 days, is cut to 7 days on the first read. Reads inside the window do not extend it.
     */
    private static final Duration HISTORY_V2_TTL = Duration.ofDays(7);

    private final StringRedisTemplate stringRedisTemplate;
    @Qualifier("redisBytesTemplate")
    private final RedisTemplate<String, byte[]> redisBytesTemplate;
    private final ObjectMapper objectMapper;

    public List<CarResponse> getOrLoadCarList(String userId, String lang, Supplier<List<CarResponse>> loader) {
        String key = "carlist:" + userId + ":" + langKey(lang);
        List<CarResponse> hit = getJson(key, new TypeReference<>() {}, "carlist userId=" + userId);
        if (hit != null && missingServicedBranchIds(hit)) {
            log.info("REDIS_EVICT carlist userId={} reason=servicedBranchIds", userId);
            evictCarList(userId);
            hit = null;
        }
        if (hit != null && missingDistanceUnits(hit)) {
            log.info("REDIS_EVICT carlist userId={} reason=distanceUnits", userId);
            evictCarList(userId);
            hit = null;
        }
        if (hit != null) {
            refreshLockCountdowns(hit);
            return hit;
        }
        List<CarResponse> loaded = loader.get();
        putJson(key, loaded, null);
        return loaded;
    }

    /** remainingSeconds must not freeze in carlist (no TTL). lockedUntil is the stored instant. */
    private static void refreshLockCountdowns(List<CarResponse> cars) {
        if (cars == null) {
            return;
        }
        for (CarResponse car : cars) {
            if (car == null) {
                continue;
            }
            car.setRemainingSeconds(CarAiPhotoGenerateLock.remainingSeconds(car.getLockedUntil()));
        }
    }

    /** Old carlist JSON has no servicedBranchIds. Drop it so the next put comes from the database. */
    private static boolean missingServicedBranchIds(List<CarResponse> cars) {
        for (CarResponse car : cars) {
            if (car != null && car.getServicedBranchIds() == null) {
                return true;
            }
        }
        return false;
    }

    /** Old carlist JSON has no distanceUnits marker. Drop it so mile fields come from the database. */
    private static boolean missingDistanceUnits(List<CarResponse> cars) {
        for (CarResponse car : cars) {
            if (car != null && !Boolean.TRUE.equals(car.getDistanceUnits())) {
                return true;
            }
        }
        return false;
    }

    public void evictCarList(String userId) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        deleteByPattern("carlist:" + userId + ":*");
    }

    public void evictBusinessCarList(String businessCustomerId) {
        if (businessCustomerId == null || businessCustomerId.isBlank()) {
            return;
        }
        deleteByPattern("carlist:b:" + businessCustomerId + ":*");
    }

    public void evictBusinessCarListAfterCommit(String businessCustomerId) {
        runAfterCommit(() -> evictBusinessCarList(businessCustomerId));
    }

    public ResponseEntity<byte[]> getCarPhoto(Long carId) {
        return getPhoto("photo:car:" + carId, "car-photo carId=" + carId);
    }

    public void putCarPhoto(Long carId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:car:" + carId, mediaType, bytes);
    }

    public void evictCarPhoto(Long carId) {
        deletePhoto("photo:car:" + carId);
    }

    public ResponseEntity<byte[]> getUserPhoto(String userId) {
        return getPhoto("photo:user:" + userId, "user-photo userId=" + userId);
    }

    public void putUserPhoto(String userId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:user:" + userId, mediaType, bytes);
    }

    public void evictUserPhoto(String userId) {
        deletePhoto("photo:user:" + userId);
    }

    public ResponseEntity<byte[]> getPercentagePhoto(Long serviceId) {
        return getPhoto("photo:percentage:" + serviceId, "percentage-photo serviceId=" + serviceId);
    }

    public void putPercentagePhoto(Long serviceId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:percentage:" + serviceId, mediaType, bytes);
    }

    public void evictPercentagePhoto(Long serviceId) {
        deletePhoto("photo:percentage:" + serviceId);
    }

    public void evictPercentagePhotoAfterCommit(Long serviceId) {
        runAfterCommit(() -> evictPercentagePhoto(serviceId));
    }

    public ResponseEntity<byte[]> getPercentageEmptyPhoto() {
        return getPhoto("photo:percentage:empty", "percentage-photo empty");
    }

    public void putPercentageEmptyPhoto(MediaType mediaType, byte[] bytes) {
        putPhoto("photo:percentage:empty", mediaType, bytes);
    }

    public void evictPercentageEmptyPhoto() {
        deletePhoto("photo:percentage:empty");
    }

    public void evictPercentageEmptyPhotoAfterCommit() {
        runAfterCommit(this::evictPercentageEmptyPhoto);
    }

    /**
     * tr: Hizmet kategorisi ikonu. Key photo:service-category:{categoryId}. Yazan: PhotoServiceImpl upload/delete → evict after commit.
     * en: Service-category icon. Key photo:service-category:{categoryId}. Writers: PhotoServiceImpl upload/delete evict after commit.
     */
    public ResponseEntity<byte[]> getServiceCategoryPhoto(Long categoryId) {
        return getPhoto("photo:service-category:" + categoryId, "service-category-photo categoryId=" + categoryId);
    }

    public void putServiceCategoryPhoto(Long categoryId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:service-category:" + categoryId, mediaType, bytes);
    }

    public void evictServiceCategoryPhoto(Long categoryId) {
        deletePhoto("photo:service-category:" + categoryId);
    }

    public void evictServiceCategoryPhotoAfterCommit(Long categoryId) {
        runAfterCommit(() -> evictServiceCategoryPhoto(categoryId));
    }

    /**
     * tr: Offered service ikonu. Key photo:offered-service:{offeredServiceId}, TTL 1 saat.
     *     GET önce bu key'e bakar; HIT'te offered_services count çalışmaz.
     *     Yazan: PhotoServiceImpl.uploadOfferedServicePhoto → evict after commit. Put yalnız GET miss sonrası.
     * en: Offered-service icon. Key photo:offered-service:{offeredServiceId}, TTL 1 hour.
     *     GET reads this key first; a HIT skips the offered_services count.
     *     Writer: PhotoServiceImpl.uploadOfferedServicePhoto evicts after commit. Put only after a GET miss.
     */
    public ResponseEntity<byte[]> getOfferedServicePhoto(Long offeredServiceId) {
        return getPhoto("photo:offered-service:" + offeredServiceId, "offered-service-photo offeredServiceId=" + offeredServiceId);
    }

    public void putOfferedServicePhoto(Long offeredServiceId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:offered-service:" + offeredServiceId, mediaType, bytes);
    }

    public void evictOfferedServicePhotoAfterCommit(Long offeredServiceId) {
        runAfterCommit(() -> deletePhoto("photo:offered-service:" + offeredServiceId));
    }

    /**
     * tr: Şube fotoğrafı. Key photo:branch:{branchId}. Yazan: StaffMediaService upload → evict after commit.
     * en: Branch photo. Key photo:branch:{branchId}. Writer: StaffMediaService upload evicts after commit.
     */
    public ResponseEntity<byte[]> getBranchPhoto(Long branchId) {
        return getPhoto("photo:branch:" + branchId, "branch-photo branchId=" + branchId);
    }

    public void putBranchPhoto(Long branchId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:branch:" + branchId, mediaType, bytes);
    }

    public void evictBranchPhotoAfterCommit(Long branchId) {
        runAfterCommit(() -> deletePhoto("photo:branch:" + branchId));
    }

    /**
     * tr: Staff profil fotoğrafı. Key photo:staff:{userId}. Yazan: StaffMediaService upload → evict after commit.
     * en: Staff profile photo. Key photo:staff:{userId}. Writer: StaffMediaService upload evicts after commit.
     */
    public ResponseEntity<byte[]> getStaffPhoto(Long userId) {
        return getPhoto("photo:staff:" + userId, "staff-photo userId=" + userId);
    }

    public void putStaffPhoto(Long userId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:staff:" + userId, mediaType, bytes);
    }

    public void evictStaffPhotoAfterCommit(Long userId) {
        runAfterCommit(() -> deletePhoto("photo:staff:" + userId));
    }

    /**
     * tr: Partner logosu. Key photo:partner:{partnerId}. Yazan: PhotoServiceImpl.uploadPartnerPhoto → evict after commit.
     *     Put yalnız GET miss sonrası.
     * en: Partner logo. Key photo:partner:{partnerId}. Writer: PhotoServiceImpl.uploadPartnerPhoto evicts after commit.
     *     Put only after a GET miss.
     */
    public ResponseEntity<byte[]> getPartnerPhoto(Long partnerId) {
        return getPhoto("photo:partner:" + partnerId, "partner-photo partnerId=" + partnerId);
    }

    public void putPartnerPhoto(Long partnerId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:partner:" + partnerId, mediaType, bytes);
    }

    public void evictPartnerPhotoAfterCommit(Long partnerId) {
        runAfterCommit(() -> deletePhoto("photo:partner:" + partnerId));
    }

    /**
     * tr: Banner fotoğrafı. Key photo:banner:{bannerId}. Yazan: PhotoServiceImpl.replaceBannerPhoto → evict after commit.
     *     Put yalnız GET miss sonrası.
     * en: Banner photo. Key photo:banner:{bannerId}. Writer: PhotoServiceImpl.replaceBannerPhoto evicts after commit.
     *     Put only after a GET miss.
     */
    public ResponseEntity<byte[]> getBannerPhoto(Long bannerId) {
        return getPhoto("photo:banner:" + bannerId, "banner-photo bannerId=" + bannerId);
    }

    public void putBannerPhoto(Long bannerId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:banner:" + bannerId, mediaType, bytes);
    }

    public void evictBannerPhotoAfterCommit(Long bannerId) {
        runAfterCommit(() -> deletePhoto("photo:banner:" + bannerId));
    }

    /**
     * tr: Marka logosu. Key photo:brand:{brandId}. Yazan: PhotoServiceImpl.uploadBrandLogo → evict after commit.
     *     Put yalnız GET miss sonrası.
     * en: Brand logo. Key photo:brand:{brandId}. Writer: PhotoServiceImpl.uploadBrandLogo evicts after commit.
     *     Put only after a GET miss.
     */
    public ResponseEntity<byte[]> getBrandLogo(Long brandId) {
        return getPhoto("photo:brand:" + brandId, "brand-logo brandId=" + brandId);
    }

    public void putBrandLogo(Long brandId, MediaType mediaType, byte[] bytes) {
        putPhoto("photo:brand:" + brandId, mediaType, bytes);
    }

    public void evictBrandLogoAfterCommit(Long brandId) {
        runAfterCommit(() -> deletePhoto("photo:brand:" + brandId));
    }

    public VisitHistoryResponse getOrLoadHistoryV2(String vin, String lang, Supplier<VisitHistoryResponse> loader) {
        String key = "history:v2:" + vinKey(vin) + ":" + langKey(lang);
        VisitHistoryResponse hit = getJson(key, new TypeReference<>() {}, "history-v2 vin=" + vin);
        if (hit != null && !Boolean.TRUE.equals(hit.getDistanceUnits())) {
            log.info("REDIS_EVICT history-v2 vin={} reason=distanceUnits", vin);
            evictHistory(vin);
            hit = null;
        }
        if (hit != null) {
            capHistoryV2Ttl(key);
            return hit;
        }
        VisitHistoryResponse loaded = loader.get();
        putJson(key, loaded, HISTORY_V2_TTL);
        return loaded;
    }

    /**
     * Süresiz veya 7 günden uzun history:v2 anahtarı kod TTL'ini kendiliğinden almaz.
     * İlk okumada 7 gün EXPIRE konur; kalan süre zaten 7 gün veya kısaysa dokunulmaz.
     * A persistent history:v2 key, or one living longer than 7 days, does not pick up
     * the cap by itself. The first read sets a 7 day EXPIRE.
     * A remaining TTL already at or under 7 days is left alone.
     */
    private void capHistoryV2Ttl(String key) {
        try {
            Long ttlSeconds = stringRedisTemplate.getExpire(key);
            long capSeconds = HISTORY_V2_TTL.toSeconds();
            if (ttlSeconds == null || ttlSeconds < 0 || ttlSeconds > capSeconds) {
                stringRedisTemplate.expire(key, HISTORY_V2_TTL);
            }
        } catch (Exception ex) {
            log.warn("REDIS_EXPIRE_FAIL {} | {}", key, ex.getMessage());
        }
    }

    public CarVinServiceHistoryResponse getOrLoadHistoryV1(String vin, String lang,
                                                           Supplier<CarVinServiceHistoryResponse> loader) {
        String key = "history:v1:" + vinKey(vin) + ":" + langKey(lang);
        CarVinServiceHistoryResponse hit = getJson(key, new TypeReference<>() {}, "history-v1 vin=" + vin);
        if (hit != null && !Boolean.TRUE.equals(hit.getDistanceUnits())) {
            log.info("REDIS_EVICT history-v1 vin={} reason=distanceUnits", vin);
            evictHistory(vin);
            hit = null;
        }
        if (hit != null) {
            return hit;
        }
        CarVinServiceHistoryResponse loaded = loader.get();
        putJson(key, loaded, null);
        return loaded;
    }

    public void evictHistory(String vin) {
        String norm = vinKey(vin);
        deleteByPattern("history:v1:" + norm + ":*");
        deleteByPattern("history:v2:" + norm + ":*");
    }

    public void evictCarAndHistory(String userId, String vin) {
        evictCarList(userId);
        evictHistory(vin);
    }

    public void evictCarListAfterCommit(String userId) {
        runAfterCommit(() -> evictCarList(userId));
    }

    public void evictCarAndHistoryAfterCommit(Car car) {
        String userId = ownerUserId(car);
        String vin = vinOf(car);
        runAfterCommit(() -> evictCarAndHistory(userId, vin));
    }

    public void evictCarAndHistoryAfterCommit(String userId, String vin) {
        runAfterCommit(() -> evictCarAndHistory(userId, vin));
    }

    public void evictCarPhotoAfterCommit(Long carId) {
        runAfterCommit(() -> evictCarPhoto(carId));
    }

    public String ownerUserId(Car car) {
        try {
            if (car == null || car.getCustomer() == null || car.getCustomer().getUserId() == null) {
                return null;
            }
            return String.valueOf(car.getCustomer().getUserId());
        } catch (Exception ex) {
            log.warn("REDIS_EVICT_SKIP owner | {}", ex.getMessage());
            return null;
        }
    }

    private static String vinOf(Car car) {
        return car == null ? null : car.getVin();
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    public List<Brand> getOrLoadBrands(Supplier<List<Brand>> loader) {
        return getOrLoadCatalog("catalog:brands", new TypeReference<>() {}, loader, "catalog brands");
    }

    public List<Brand> getOrLoadBrandsWithModels(Supplier<List<Brand>> loader) {
        return getOrLoadCatalog("catalog:brands-with-models", new TypeReference<>() {}, loader, "catalog brands+models");
    }

    public List<Model> getOrLoadModels(Long brandId, Supplier<List<Model>> loader) {
        return getOrLoadCatalog("catalog:models:" + brandId, new TypeReference<>() {}, loader, "catalog models brandId=" + brandId);
    }

    public List<BodyType> getOrLoadBodyTypes(String lang, Supplier<List<BodyType>> loader) {
        return getOrLoadCatalog("catalog:body:" + langKey(lang), new TypeReference<>() {}, loader, "catalog body");
    }

    public List<TransmissionType> getOrLoadTransmissions(Supplier<List<TransmissionType>> loader) {
        return getOrLoadCatalog("catalog:transmission", new TypeReference<>() {}, loader, "catalog transmission");
    }

    public List<EngineType> getOrLoadEngineTypes(String lang, Supplier<List<EngineType>> loader) {
        return getOrLoadCatalog("catalog:engine:" + langKey(lang), new TypeReference<>() {}, loader, "catalog engine");
    }

    public List<ModelYear> getOrLoadYears(Supplier<List<ModelYear>> loader) {
        return getOrLoadCatalog("catalog:years", new TypeReference<>() {}, loader, "catalog years");
    }

    /**
     * tr: Renk kataloğu. Key catalog:colors:{lang} (Accept-Language lower-case), TTL 30 gün.
     *     Sıra dil bazlıdır (sort_order_az / sort_order_en / sort_order_ru).
     *     Yazan: ColorSortService.rows (boş numara), move, saveNames ve delete
     *     → evictCatalogColorsAfterCommit, pattern catalog:colors:*.
     *     saveNames ad değiştirince ve delete satırı silince o rengi kullanan sahiplerin carlist:{userId}:* anahtarını düşer
     *     (liste JSON'u renk adını kopyalar).
     * en: Color catalog. Key catalog:colors:{lang}, 30-day TTL. Order is per language.
     *     Writers: ColorSortService.rows, move, saveNames, and delete evict catalog:colors:* after commit.
     *     saveNames and delete also drop carlist:{userId}:* for owners of that color
     *     (the list JSON copies the color name).
     */
    public List<Color> getOrLoadColors(String lang, Supplier<List<Color>> loader) {
        return getOrLoadCatalog("catalog:colors:" + langKey(lang), new TypeReference<>() {}, loader, "catalog colors");
    }

    public void evictCatalogColors() {
        deleteByPattern("catalog:colors:*");
    }

    public void evictCatalogColorsAfterCommit() {
        runAfterCommit(this::evictCatalogColors);
    }

    private <T> List<T> getOrLoadCatalog(String key, TypeReference<List<T>> type, Supplier<List<T>> loader, String hitLabel) {
        List<T> hit = getJson(key, type, hitLabel);
        if (hit != null) {
            return hit;
        }
        List<T> loaded = loader.get();
        putJson(key, loaded, CATALOG_TTL);
        return loaded;
    }

    private ResponseEntity<byte[]> getPhoto(String key, String hitLabel) {
        try {
            byte[] bytes = redisBytesTemplate.opsForValue().get(key + ":bytes");
            String type = stringRedisTemplate.opsForValue().get(key + ":type");
            if (bytes == null || type == null) {
                return null;
            }
            log.info("REDIS_HIT {}", hitLabel);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).body(bytes);
        } catch (Exception ex) {
            log.warn("REDIS_SKIP {} | {}", hitLabel, ex.getMessage());
            return null;
        }
    }

    private void putPhoto(String key, MediaType mediaType, byte[] bytes) {
        if (bytes == null || mediaType == null) {
            return;
        }
        try {
            redisBytesTemplate.opsForValue().set(key + ":bytes", bytes, PHOTO_TTL);
            stringRedisTemplate.opsForValue().set(key + ":type", mediaType.toString(), PHOTO_TTL);
        } catch (Exception ex) {
            log.warn("REDIS_PUT_FAIL photo | {}", ex.getMessage());
        }
    }

    private void deletePhoto(String key) {
        try {
            stringRedisTemplate.delete(List.of(key + ":bytes", key + ":type"));
            redisBytesTemplate.delete(key + ":bytes");
        } catch (Exception ex) {
            log.warn("REDIS_EVICT_FAIL photo | {}", ex.getMessage());
        }
    }

    private <T> T getJson(String key, TypeReference<T> type, String hitLabel) {
        try {
            String json = stringRedisTemplate.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return null;
            }
            T value = objectMapper.readValue(json, type);
            log.info("REDIS_HIT {}", hitLabel);
            return value;
        } catch (Exception ex) {
            log.warn("REDIS_SKIP {} | {}", hitLabel, ex.getMessage());
            return null;
        }
    }

    private void putJson(String key, Object value, Duration ttl) {
        if (value == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            if (ttl == null) {
                stringRedisTemplate.opsForValue().set(key, json);
            } else {
                stringRedisTemplate.opsForValue().set(key, json, ttl);
            }
        } catch (Exception ex) {
            log.warn("REDIS_PUT_FAIL {} | {}", key, ex.getMessage());
        }
    }

    private void deleteByPattern(String pattern) {
        try {
            Set<String> keys = stringRedisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                stringRedisTemplate.delete(keys);
            }
        } catch (Exception ex) {
            log.warn("REDIS_EVICT_FAIL {} | {}", pattern, ex.getMessage());
        }
    }

    private static String langKey(String lang) {
        if (lang == null || lang.isBlank()) {
            return "az";
        }
        return lang.toLowerCase();
    }

    private static String vinKey(String vin) {
        return vin == null ? "" : vin.trim().toUpperCase();
    }
}
