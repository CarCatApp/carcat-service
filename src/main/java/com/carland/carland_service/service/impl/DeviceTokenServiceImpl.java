package com.carland.carland_service.service.impl;

import com.carland.carland_service.digitalhistory.DigitalHistoryLang;
import com.carland.carland_service.dto.request.BulkPushRequest;
import com.carland.carland_service.dto.request.DeviceTokenRequest;
import com.carland.carland_service.dto.request.GuestDeviceTokenRequest;
import com.carland.carland_service.dto.response.BulkPushResponse;
import com.carland.carland_service.dto.response.DeviceResponse;
import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.entity.Notification;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.DeviceTokenRepository;
import com.carland.carland_service.repository.NotificationRepository;
import com.carland.carland_service.service.DeviceTokenService;
import com.carland.carland_service.service.PushNotificationService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

/**
 * tr: Cihaz push token yönetiminin implementasyonudur: token kaydetme/güncelleme (kullanıcı başına tek
 *     token kuralıyla, çakışan token'ı temizleyerek), login öncesi kayıtsız token ve toplu push.
 *     Logout userId bağını silmez. Guest kayıt mevcut userId'yi korur.
 * en: Implementation of device push token management: saving/updating tokens (one token per user,
 *     cleaning up conflicting tokens), pre-login guest tokens, and bulk push.
 *     Logout does not clear userId. Guest registration keeps an existing userId.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeviceTokenServiceImpl implements DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final PushNotificationService pushNotificationService;
    private final NotificationRepository notificationRepository;

    /**
     * tr: Cihaz token'ını kaydeder veya günceller: aynı token başka kullanıcıya kayıtlıysa eski kaydı siler;
     *     token kayıtsız satırdaysa o satırı bu userId'ye bağlar; kullanıcının mevcut token'ı aynıysa
     *     değişiklik yapmaz, farklıysa günceller, yoksa yeni kayıt oluşturur.
     * en: Saves or updates the device token: deletes the old record when the same token belongs to another user;
     *     binds an unregistered row to this userId; leaves it unchanged when the user's current token matches,
     *     updates it when different, or creates a new record otherwise.
     */
    @Transactional
    @Override
    public DeviceResponse saveOrUpdateToken(DeviceTokenRequest requestToken) {
        if (requestToken == null) {
            throw MissingFieldException.required("body");
        }
        if (requestToken.getUserId() == null) {
            throw MissingFieldException.required("userId");
        }
        String token = requiredToken(requestToken.getDeviceToken());
        String platform = requiredPlatform(requestToken.getPlatform());
        String language = optionalLanguage(requestToken.getLanguage());

        DeviceToken tokenConflict = deviceTokenRepository.findByDeviceToken(token);
        DeviceToken existing = deviceTokenRepository.findByUserId(requestToken.getUserId());

        if (tokenConflict != null && tokenConflict.getUserId() == null) {
            if (existing != null && !existing.getId().equals(tokenConflict.getId())) {
                deviceTokenRepository.delete(existing);
                deviceTokenRepository.flush();
            }
            tokenConflict.setUserId(requestToken.getUserId());
            tokenConflict.setPlatform(platform);
            applyLanguage(tokenConflict, language);
            deviceTokenRepository.save(tokenConflict);
            return DeviceResponse.builder()
                    .message("Device token saved successfully.")
                    .build();
        }

        if (tokenConflict != null && !Objects.equals(tokenConflict.getUserId(), requestToken.getUserId())) {
            deviceTokenRepository.delete(tokenConflict);
            deviceTokenRepository.flush();
        }

        existing = deviceTokenRepository.findByUserId(requestToken.getUserId());

        if (existing != null) {
            boolean sameToken = existing.getDeviceToken().equals(token);
            boolean samePlatform = platform.equals(existing.getPlatform());
            boolean languageSame = language == null || language.equals(existing.getLanguage());
            if (sameToken && samePlatform && languageSame) {
                return DeviceResponse.builder()
                        .message("Device token already up to date.")
                        .build();
            }
            existing.setDeviceToken(token);
            existing.setPlatform(platform);
            applyLanguage(existing, language);
            deviceTokenRepository.save(existing);
            return DeviceResponse.builder()
                    .message("Device token updated successfully.")
                    .build();
        }

        DeviceToken newToken = DeviceToken.builder()
                .userId(requestToken.getUserId())
                .deviceToken(token)
                .platform(platform)
                .language(language)
                .build();
        deviceTokenRepository.save(newToken);
        return DeviceResponse.builder()
                .message("Device token saved successfully.")
                .build();
    }

    /**
     * tr: Login olmadan token kaydeder. Satırda userId varsa dokunulmaz; logout sonrası cihaz kayıtlı kalır.
     *     previousDeviceToken varsa aynı satır yeni token'a taşınır.
     * en: Saves a token without login. An existing userId is left in place so a logged-out device stays registered.
     *     When previousDeviceToken is set, the same row moves to the new token.
     */
    @Transactional
    @Override
    public DeviceResponse saveGuestToken(GuestDeviceTokenRequest request, String acceptLanguage) {
        if (request == null) {
            throw MissingFieldException.required("body");
        }
        String token = requiredToken(request.getDeviceToken());
        String platform = requiredPlatform(request.getPlatform());
        String language = DigitalHistoryLang.normalize(
                firstNonBlank(request.getLanguage(), acceptLanguage));
        String previous = blankToNull(request.getPreviousDeviceToken());

        DeviceToken existingNew = deviceTokenRepository.findByDeviceToken(token);
        DeviceToken previousRow = previous == null || previous.equals(token)
                ? null
                : deviceTokenRepository.findByDeviceToken(previous);

        if (existingNew != null) {
            if (previousRow != null && !previousRow.getId().equals(existingNew.getId())) {
                mergePreviousIntoCurrent(previousRow, existingNew);
            }
            existingNew.setPlatform(platform);
            existingNew.setLanguage(language);
            deviceTokenRepository.save(existingNew);
            return DeviceResponse.builder()
                    .message(existingNew.getUserId() == null
                            ? "Guest device token updated successfully."
                            : "Device token already bound to a user.")
                    .build();
        }

        if (previousRow != null) {
            previousRow.setDeviceToken(token);
            previousRow.setPlatform(platform);
            previousRow.setLanguage(language);
            deviceTokenRepository.save(previousRow);
            return DeviceResponse.builder()
                    .message(previousRow.getUserId() == null
                            ? "Guest device token updated successfully."
                            : "Device token already bound to a user.")
                    .build();
        }

        DeviceToken guest = DeviceToken.builder()
                .userId(null)
                .deviceToken(token)
                .platform(platform)
                .language(language)
                .build();
        deviceTokenRepository.save(guest);
        return DeviceResponse.builder()
                .message("Guest device token saved successfully.")
                .build();
    }

    /**
     * tr: Verilen müşteri id listesindeki cihazlara toplu push gönderir; her başarılı gönderim için
     *     Notification kaydı oluşturur ve toplam/başarılı/başarısız sayılarını döner. Eksik alanlarda
     *     MissingFieldException; başlık 100 veya mesaj 300 karakteri aşarsa InvalidStatusException fırlatır.
     *     Tekil gönderim hataları yutulur ve sadece loglanır.
     * en: Sends a bulk push to the devices of the given customer id list; creates a Notification record per
     *     successful send and returns total/success/failed counts. Throws MissingFieldException on missing
     *     fields and InvalidStatusException when the title exceeds 100 or the body exceeds 300 characters.
     *     Individual send failures are swallowed and only logged.
     */
    @Override
    public BulkPushResponse sendBulk(BulkPushRequest bulkRequest, String acceptLanguage) {

        if (bulkRequest == null || bulkRequest.getCustomerIdList() == null || bulkRequest.getCustomerIdList().isEmpty()
                || bulkRequest.getTitle() == null || bulkRequest.getBody() == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }

        if (bulkRequest.getTitle().length() > 100) {
            throw new InvalidStatusException("Başlıq mətni 100 simvolu keçə bilməz");
        }

        if (bulkRequest.getBody().length() > 300) {
            throw new InvalidStatusException("Mesaj mətni 300 simvolu keçə bilməz");
        }

        int totalItemCount = bulkRequest.getCustomerIdList().size();

        List<DeviceToken> deviceTokens = deviceTokenRepository.findAllByUserIdIn(bulkRequest.getCustomerIdList());

        int successItemCount = 0;

        for (DeviceToken deviceToken : deviceTokens) {
            try {
                OffsetDateTime createdAt = Notification.nowLocal();
                Notification notification = Notification.builder()
                        .created(createdAt.toLocalDate())
                        .createdAt(createdAt)
                        .customerId(deviceToken.getUserId())
                        .notificationText(bulkRequest.getBody())
                        .title(bulkRequest.getTitle())
                        .status("ACTIVE")
                        .isRead(false)
                        .type("BULK")
                        .build();

                notificationRepository.save(notification);

                pushNotificationService.send(bulkRequest.getTitle(), bulkRequest.getBody(), deviceToken.getDeviceToken());
                successItemCount++;
            } catch (Exception e) {
                log.error("Push gönderilemedi. userId={}, token={}", deviceToken.getUserId(), deviceToken.getDeviceToken(), e);
            }
        }

        int failedItemCount = totalItemCount - successItemCount;

        return BulkPushResponse.builder()
                .message("Bulk notification processed")
                .totalItemCount(totalItemCount)
                .successItemCount(successItemCount)
                .failedItemCount(failedItemCount)
                .build();
    }

    private void mergePreviousIntoCurrent(DeviceToken previousRow, DeviceToken currentRow) {
        Long previousUserId = previousRow.getUserId();
        deviceTokenRepository.delete(previousRow);
        deviceTokenRepository.flush();
        if (currentRow.getUserId() == null && previousUserId != null) {
            DeviceToken other = deviceTokenRepository.findByUserId(previousUserId);
            if (other != null && !other.getId().equals(currentRow.getId())) {
                deviceTokenRepository.delete(other);
                deviceTokenRepository.flush();
            }
            currentRow.setUserId(previousUserId);
        }
    }

    private static String requiredToken(String deviceToken) {
        String token = blankToNull(deviceToken);
        if (token == null) {
            throw MissingFieldException.required("deviceToken");
        }
        return token;
    }

    private static String requiredPlatform(String platform) {
        String value = blankToNull(platform);
        if (value == null) {
            throw MissingFieldException.required("platform");
        }
        return value;
    }

    private static String optionalLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }
        return DigitalHistoryLang.normalize(language);
    }

    private static void applyLanguage(DeviceToken row, String language) {
        if (language != null) {
            row.setLanguage(language);
        }
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
