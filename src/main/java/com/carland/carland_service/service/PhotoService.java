package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.GeneratePhotoResponse;
import com.carland.carland_service.dto.response.PhotoResponse;
import com.carland.carland_service.entity.Car;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * tr: Araç, kullanıcı profili ve partner fotoğraflarının/logolarının yüklenmesi, getirilmesi ve silinmesi için sözleşmedir.
 * en: Contract for uploading, retrieving, and deleting car, user profile, and partner photos/logos.
 */
public interface PhotoService {

    /**
     * tr: Araca fotoğraf yükler ve sonucu döner.
     * en: Uploads a photo for the car and returns the result.
     */
    PhotoResponse uploadCarPhoto(MultipartFile file, Long carId, String role, String phoneNumber, String userIdHeader,
                                 String timezone, String acceptLanguage);

    /**
     * tr: Aracın fotoğrafını siler ve sonucu döner.
     * en: Deletes the car's photo and returns the result.
     */
    PhotoResponse deleteCarPhoto(String role, Long carId, String phoneNumber, String userIdHeader, String timezone,
                                 String acceptLanguage);


    /**
     * tr: Kullanıcının profil fotoğrafını yükler ve sonucu döner.
     * en: Uploads the user's profile picture and returns the result.
     */
    PhotoResponse uploadUserPP(MultipartFile file, String role, String phoneNumber, String userIdHeader, String timezone, String acceptLanguage);

    /**
     * tr: Kullanıcının profil fotoğrafını siler ve sonucu döner.
     * en: Deletes the user's profile picture and returns the result.
     */
    PhotoResponse deleteUserPP(String role, String phoneNumber, String userIdHeader, String timezone, String acceptLanguage);


    /**
     * tr: AI ile araç fotoğrafı üretir. OpenAI kuyruğa girdiyse pending; mevcut AI foto prompt ile uyumluysa ready.
     * en: Starts AI generation. pending when OpenAI is queued; ready when the current AI photo still matches the prompt.
     */
    GeneratePhotoResponse generateCarPhoto(Long carId, String role, String phoneNumber, String userIdHeader,
                                           String timezone, String acceptLanguage);

    /**
     * tr: Aracın fotoğrafını v2 olarak döner: gövde byte, status/source header.
     * en: Returns the car photo for v2: body = bytes, status/source on headers.
     */
    ResponseEntity<byte[]> getCarPhotoV2(String role, Long carId, String phoneNumber, String userIdHeader,
                                         String timezone, String acceptLanguage);

    /**
     * tr: Aracın fotoğrafını byte dizisi olarak döner.
     * en: Returns the car's photo as a byte array.
     */
    ResponseEntity<byte[]> getCarPhoto(String role, Long carId, String phoneNumber, String userIdHeader, String timezone, String acceptLanguage);


    /**
     * tr: Kullanıcının profil fotoğrafını byte dizisi olarak döner.
     * en: Returns the user's profile picture as a byte array.
     */
    ResponseEntity<byte[]> getUserPP(String role, String phoneNumber, String userIdHeader, String timezone, String acceptLanguage);


    /**
     * tr: Partner logosunu yükler ve sonucu döner.
     * en: Uploads the partner logo and returns the result.
     */
    PhotoResponse uploadPartnerPhoto(MultipartFile file, Long partnerId);

    /**
     * tr: Partner logosunu byte dizisi olarak döner.
     * en: Returns the partner logo as a byte array.
     */
    ResponseEntity<byte[]> getPartnerPhotoById(Long partnerId);

    /**
     * tr: adds, info veya promo banner fotoğrafını yazar. Eski satırı siler. Commit sonrası photo:banner:{bannerId} düşer.
     * en: Writes the adds, info or promo banner photo. Deletes the previous row. photo:banner:{bannerId} drops after commit.
     */
    PhotoResponse replaceBannerPhoto(MultipartFile file, Long bannerId);

    /**
     * tr: Banner fotoğrafını döner. Miss sonrası photo:banner:{bannerId} dolar.
     * en: Returns the banner photo. A miss fills photo:banner:{bannerId}.
     */
    ResponseEntity<byte[]> getBannerPhotoById(Long bannerId);

    /**
     * tr: Şube rozetini yükler. Eski satırı siler. Redis'te tutulmaz.
     *     Diğer yazan: {@code StaffMediaService.uploadBranchBadge} (staff, yazabildiği şube).
     * en: Uploads the branch badge. Deletes the previous row. Not stored in Redis.
     *     The other writer is {@code StaffMediaService.uploadBranchBadge} (staff, a branch they may write).
     */
    PhotoResponse uploadBranchBadgeLogo(MultipartFile file, Long branchId);

    /**
     * tr: Şube rozetini byte olarak döner. {@code branchId} şubenin id'sidir.
     * en: Returns the branch badge bytes. {@code branchId} is the branch id.
     */
    ResponseEntity<byte[]> getBranchBadgeLogoById(Long branchId);

    /**
     * tr: Sahiplik kontrolü olmadan aracın fotoğrafını siler (admin/temizlik amaçlı) ve sonucu döner.
     * en: Deletes the car's photo without ownership checks (admin/cleanup use) and returns the result.
     */
    PhotoResponse deleteOtherCarPhoto(Long carId, String acceptLanguage);

    /**
     * tr: Servis kalemi ikonunu yükler. Satır varsa fileName/fileType/imageData güncellenir; yoksa INSERT.
     * en: Uploads the maintenance-item icon. Updates fileName/fileType/imageData in place when a row exists.
     */
    PhotoResponse uploadPercentagePhoto(MultipartFile file, Long serviceId);

    /**
     * tr: Servis kalemi ikonunu döner; yoksa empty-state. İkisi de yoksa 404.
     * en: Returns the maintenance-item icon, or the empty-state placeholder. 404 when both are missing.
     */
    ResponseEntity<byte[]> getPercentagePhoto(Long serviceId);

    /**
     * tr: Empty-state ikonunu yükler. Satır varsa fileName/fileType/imageData güncellenir; yoksa INSERT.
     * en: Uploads the empty-state icon. Updates fileName/fileType/imageData in place when a row exists.
     */
    PhotoResponse uploadPercentageEmptyPhoto(MultipartFile file);

    /**
     * tr: Empty-state ikonunu döner; yoksa 404.
     * en: Returns the empty-state placeholder icon; 404 when missing.
     */
    ResponseEntity<byte[]> getPercentageEmptyPhoto();

    /**
     * tr: Hizmet kategorisi ikonunu döner. Kategori veya foto yoksa 404. Empty-state yok.
     * en: Returns the service-category icon. 404 when the category or the photo is missing. No empty-state.
     */
    ResponseEntity<byte[]> getServiceCategoryPhoto(Long categoryId);

    /**
     * tr: Hizmet kategorisi ikonunu yükler. Eski byte'ın üzerine yazar, Redis commit sonrası silinir.
     * en: Uploads a service-category icon. Overwrites existing bytes and evicts Redis after commit.
     */
    PhotoResponse uploadServiceCategoryPhoto(MultipartFile file, Long categoryId);

    /**
     * tr: Hizmet kategorisi ikonunu siler. Redis commit sonrası silinir.
     * en: Deletes the service-category icon and evicts Redis after commit.
     */
    PhotoResponse deleteServiceCategoryPhoto(Long categoryId);

    /**
     * tr: Offered service ikonunu döner. Satır veya foto yoksa 404. Empty-state yok.
     * en: Returns the offered-service icon. 404 when the service or the photo is missing. No empty-state.
     */
    ResponseEntity<byte[]> getOfferedServicePhoto(Long offeredServiceId);

    /**
     * tr: Offered service ikonunu yükler. Eski byte'ın üzerine yazar. Redis commit sonrası silinir.
     * en: Uploads an offered-service icon. Overwrites existing bytes. Evicts Redis after commit.
     */
    PhotoResponse uploadOfferedServicePhoto(MultipartFile file, Long offeredServiceId);

    /**
     * tr: Marka logosunu döner. Marka veya logo yoksa 404. Redis miss sonrası dolar.
     * en: Returns the brand logo. 404 when the brand or the logo is missing. A Redis miss loads from the database.
     */
    ResponseEntity<byte[]> getBrandLogo(Long brandId);

    /**
     * tr: Marka logosunu yükler. Eski satır silinir, yeni satır yazılır. Redis commit sonrası silinir.
     * en: Uploads a brand logo. The old row is deleted and a new row is written. Redis is deleted after commit.
     */
    PhotoResponse uploadBrandLogo(MultipartFile file, Long brandId);

    GeneratePhotoResponse startCarPhotoGeneration(Car car, String appUserId, String acceptLanguage);

    ResponseEntity<byte[]> readCarPhoto(Long carId, String acceptLanguage);

    PhotoResponse saveOwnerPhoto(MultipartFile file, Long userId, String phoneNumber, String ownerType,
                                 String cacheKey, String acceptLanguage);

    ResponseEntity<byte[]> readOwnerPhoto(Long userId, String phoneNumber, String ownerType,
                                          String cacheKey, String acceptLanguage);

    PhotoResponse deleteOwnerPhoto(Long userId, String phoneNumber, String ownerType,
                                   String cacheKey, String acceptLanguage);

}
