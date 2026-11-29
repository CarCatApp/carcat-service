package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.CustomerInformationRequest;
import com.carland.carland_service.dto.request.PromoCodeRequest;
import com.carland.carland_service.dto.response.CustomerInformationResponse;
import com.carland.carland_service.dto.response.HasPromoResponse;
import com.carland.carland_service.dto.response.NotificationLanguageResponse;
import com.carland.carland_service.dto.response.NotificationResponse;
import com.carland.carland_service.dto.response.PinOccupiedResponse;
import com.carland.carland_service.dto.response.SupportPromoResponse;
import com.carland.carland_service.dto.response.UserResponse;

import java.util.List;

/**
 * tr: Kullanıcı (müşteri) kayıt/detay işlemleri ve kullanıcı bildirim listesi için servis sözleşmesidir.
 * en: Service contract for user (customer) registration/detail operations and the user's notification list.
 */
public interface UserService {
    /**
     * tr: Kullanıcı detaylarını kaydeder/günceller (davet eden id'si dahil) ve kullanıcı bilgisini döner.
     * en: Saves/updates the user's details (including the inviter id) and returns the user info.
     */
    UserResponse userAddDetails(Long userId, String role, String phoneNumber,  String timezone, String acceptLanguage, Long inviterId);

    /**
     * tr: Kullanıcıya ait bildirim listesini döner.
     * en: Returns the notification list belonging to the user.
     */
    List<NotificationResponse> getNotificationList(String role, String phoneNumber, String userIdHeader, String timezone, String acceptLanguage);

    /**
     * tr: Müşterinin "Məlumatlarım" profilini (ad, soyad, e-posta, FIN) döner; telefon salt-okunur.
     * en: Returns the customer's "My information" profile (name, surname, e-mail, FIN); phone is read-only.
     */
    CustomerInformationResponse getCustomerInformation(String role, String phoneNumber, String userIdHeader, String acceptLanguage);

    /**
     * tr: Profil kaydı. SIMA verified ise e-posta doluysa; değilse ad (min 3) + FIN zorunlu, soyad/e-posta opsiyonel.
     * en: Saves profile. When SIMA-verified, e-mail if provided; otherwise name (min 3) and FIN required, surname/e-mail optional.
     */
    CustomerInformationResponse saveCustomerInformation(CustomerInformationRequest request, String role,
                                                        String phoneNumber, String userIdHeader, String acceptLanguage);

    /**
     * tr: FIN başka SIMA-verified müşterideyse true; unverified duplicate veya kendi FIN ise false.
     * en: True when another SIMA-verified customer has this FIN; unverified duplicate or own FIN → false.
     */
    PinOccupiedResponse isPinOccupied(String pin, String role, String phoneNumber, String userIdHeader,
                                      String acceptLanguage);

    /**
     * tr: Aktiv müştərinin bildiriş dilini az, en və ya ru olaraq yazır. Booking push növbəti göndərişdə bunu oxuyur.
     * en: Stores the active customer's notification language as az, en, or ru. The next booking push reads it.
     */
    NotificationLanguageResponse setNotificationLanguage(String lang, String role, String phoneNumber,
                                                         String userIdHeader, String acceptLanguage);

    /**
     * tr: Body'deki kod promos tablosunda kullanılabilirse hasPromo true olur ve o kod yazılır.
     *     Kullanılabilir: status active, expired kapalı, Bakü günü başlangıç ve bitiş dahil. Büyük/küçük harf duymaz.
     * en: Sets hasPromo and stores the code when that code is usable in the promos table.
     *     Usable means status active, expired off, and today's Baku date inside the range. Case is ignored.
     */
    CustomerInformationResponse applyPromo(PromoCodeRequest request, String role, String phoneNumber,
                                           String userIdHeader, String acceptLanguage);

    /**
     * tr: Token'daki userId için hasPromo ve bağlı promo. Müşteri yoksa veya alan boşsa false ve promo null.
     *     status active değilse veya expired ise false ve promo null. Promo satırı silinmişse yalnız kayıtlı kod kalır.
     * en: hasPromo and the linked promo for the token userId. False and a null promo when the customer is missing or the field is blank.
     *     A status other than active, or expired, is false and a null promo. A deleted promo row leaves only the stored code.
     */
    HasPromoResponse hasPromo(Long userId);

    /**
     * tr: Token'daki müşterinin promo şube listesinde branchId var mı.
     *     status active değilse veya expired ise false. Süre bakılmaz. Promo yoksa veya şube listede değilse false.
     * en: Whether branchId is in the token customer's promo branch list.
     *     False when status is not active or the promo is expired. Dates are ignored. False when there is no promo or the branch is not in the list.
     */
    SupportPromoResponse supportPromo(Long userId, Long branchId);

}
