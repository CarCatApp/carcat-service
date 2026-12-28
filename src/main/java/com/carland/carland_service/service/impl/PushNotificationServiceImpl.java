package com.carland.carland_service.service.impl;

import com.carland.carland_service.config.FirebaseConfig;
import com.carland.carland_service.service.PushNotificationService;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * tr: Firebase Cloud Messaging (FCM) üzerinden mobil cihazlara push bildirim gönderen servis.
 * en: Service sending push notifications to mobile devices via Firebase Cloud Messaging (FCM).
 */
@Service
@Slf4j
public class PushNotificationServiceImpl implements PushNotificationService {

    /**
     * tr: iOS özel ses. Dosya uygulama paketinde bu adla durmalı; Android bu bloğu yok sayar.
     * en: iOS custom sound. The file must exist in the app bundle under this name; Android ignores this block.
     */
    static final String IOS_SOUND = "carcat_notification_sound.wav";

    /** tr: Partner Android kanalı. Müşteri {@code carcat_notification_sound.wav} burada yok. */
    static final String PARTNER_ANDROID_CHANNEL = "default_notifications_v1";

    static final String PARTNER_IOS_SOUND = "default";

    /**
     * tr: Verilen başlık ve içerikle, belirtilen cihaz token'ına FCM push bildirimi gönderir. Gönderim FirebaseMessagingException ile başarısız olursa hata loglanır ve RuntimeException fırlatılır.
     * en: Sends an FCM push notification with the given title and body to the specified device token. If sending fails with a FirebaseMessagingException, the error is logged and a RuntimeException is thrown.
     */
    @Override
    public void send(String title, String body, String deviceToken) {
        send(title, body, deviceToken, null);
    }

    @Override
    public void send(String title, String body, String deviceToken, Map<String, String> data) {
        send(title, body, deviceToken, data, null);
    }

    @Override
    public void send(String title, String body, String deviceToken, Map<String, String> data, String groupKey) {
        Message message = buildMessage(title, body, deviceToken, data, groupKey);

        try {
            String response = FirebaseMessaging.getInstance().send(message);
            log.info("Push göndərildi. token={}, response={}", deviceToken, response);
        } catch (FirebaseMessagingException e) {
            log.error("Firebase push göndərilmədi. token={}", deviceToken, e);
            throw new RuntimeException("Push notification göndərilmədi");
        }
    }

    @Override
    public String sendPartner(String title, String body, String deviceToken, Map<String, String> data) {
        if (!FirebaseConfig.partnerReady()) {
            log.error("Staff push skipped, partner Firebase is not initialized");
            throw new RuntimeException("Partner push notification göndərilmədi");
        }
        Message message = buildPartnerMessage(title, body, deviceToken, data);
        try {
            String response = FirebaseMessaging.getInstance(FirebaseApp.getInstance(FirebaseConfig.PARTNER_APP))
                    .send(message);
            log.info("Staff push göndərildi. tokenSuffix={}, response={}", suffix(deviceToken), response);
            return response;
        } catch (FirebaseMessagingException e) {
            log.error("Staff Firebase push göndərilmədi. tokenSuffix={}", suffix(deviceToken), e);
            throw new RuntimeException("Partner push notification göndərilmədi");
        }
    }

    @Override
    public List<Boolean> sendEachForMulticast(String title, String body, List<String> deviceTokens) {
        return sendEachForMulticast(title, body, deviceTokens, Map.of());
    }

    @Override
    public List<Boolean> sendEachForMulticast(
            String title, String body, List<String> deviceTokens, Map<String, String> data) {
        if (deviceTokens == null || deviceTokens.isEmpty()) {
            return List.of();
        }
        if (deviceTokens.size() > 500) {
            throw new IllegalArgumentException("FCM multicast accepts at most 500 tokens per call");
        }
        MulticastMessage message = buildMulticast(title, body, deviceTokens, data);
        try {
            BatchResponse batch = FirebaseMessaging.getInstance().sendEachForMulticast(message);
            List<Boolean> results = new ArrayList<>(deviceTokens.size());
            List<SendResponse> responses = batch.getResponses();
            for (int i = 0; i < responses.size(); i++) {
                SendResponse item = responses.get(i);
                boolean ok = item.isSuccessful();
                results.add(ok);
                if (!ok) {
                    String reason = item.getException() != null ? item.getException().getMessage() : "unknown";
                    log.warn("Firebase multicast fail index={} tokenSuffix={} reason={}",
                            i, suffix(deviceTokens.get(i)), reason);
                }
            }
            return results;
        } catch (FirebaseMessagingException e) {
            log.error("Firebase multicast request failed size={}", deviceTokens.size(), e);
            throw new RuntimeException("Push notification göndərilmədi");
        }
    }

    static Message buildMessage(String title, String body, String deviceToken) {
        return buildMessage(title, body, deviceToken, null);
    }

    static Message buildMessage(String title, String body, String deviceToken, Map<String, String> data) {
        return buildMessage(title, body, deviceToken, data, null);
    }

    static Message buildMessage(
            String title, String body, String deviceToken, Map<String, String> data, String groupKey) {
        String group = blankToNull(groupKey);
        Message.Builder builder = Message.builder()
                .setToken(deviceToken)
                .setNotification(display(title, body))
                .setApnsConfig(iosConfig(group));
        if (group != null) {
            builder.setAndroidConfig(androidTag(group));
        }
        if (data != null && !data.isEmpty()) {
            builder.putAllData(data);
        }
        return builder.build();
    }

    static Message buildPartnerMessage(
            String title, String body, String deviceToken, Map<String, String> data) {
        Message.Builder builder = Message.builder()
                .setToken(deviceToken)
                .setNotification(display(title, body))
                .setAndroidConfig(partnerAndroid())
                .setApnsConfig(partnerIos());
        if (data != null && !data.isEmpty()) {
            builder.putAllData(data);
        }
        return builder.build();
    }

    static MulticastMessage buildMulticast(String title, String body, List<String> deviceTokens) {
        return buildMulticast(title, body, deviceTokens, Map.of());
    }

    static MulticastMessage buildMulticast(
            String title, String body, List<String> deviceTokens, Map<String, String> data) {
        MulticastMessage.Builder builder = MulticastMessage.builder()
                .addAllTokens(deviceTokens)
                .setNotification(display(title, body))
                .setApnsConfig(iosConfig(null));
        if (data != null && !data.isEmpty()) {
            builder.putAllData(data);
        }
        return builder.build();
    }

    private static Notification display(String title, String body) {
        return Notification.builder()
                .setTitle(title)
                .setBody(body)
                .build();
    }

    /**
     * tr: FCM gövdesinde {@code apns.payload.aps}. Sohbet {@code thread-id} taşır. Android bu bloğu yok sayar.
     * en: FCM body field {@code apns.payload.aps}. Chat carries {@code thread-id}. Android ignores this block.
     */
    private static ApnsConfig iosConfig(String threadId) {
        Aps.Builder aps = Aps.builder().setSound(IOS_SOUND);
        if (threadId != null) {
            aps.setThreadId(threadId);
        }
        return ApnsConfig.builder().setAps(aps.build()).build();
    }

    /**
     * tr: FCM gövdesinde {@code android.notification.tag}. Aynı tag yeni mesajda eski kartın yerini alır.
     * en: FCM body field {@code android.notification.tag}. The same tag replaces the previous card on a new message.
     */
    private static AndroidConfig androidTag(String tag) {
        return AndroidConfig.builder()
                .setNotification(AndroidNotification.builder().setTag(tag).build())
                .build();
    }

    private static AndroidConfig partnerAndroid() {
        return AndroidConfig.builder()
                .setPriority(AndroidConfig.Priority.HIGH)
                .setNotification(AndroidNotification.builder()
                        .setChannelId(PARTNER_ANDROID_CHANNEL)
                        .setSound(PARTNER_IOS_SOUND)
                        .build())
                .build();
    }

    private static ApnsConfig partnerIos() {
        return ApnsConfig.builder()
                .setAps(Aps.builder().setSound(PARTNER_IOS_SOUND).build())
                .build();
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String suffix(String token) {
        if (token == null || token.length() < 8) {
            return "****";
        }
        return token.substring(token.length() - 8);
    }
}
