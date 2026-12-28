package com.carland.carland_service.service;

import java.util.List;
import java.util.Map;

/**
 * tr: Tekil cihazlara ve FCM multicast (en fazla 500) ile push gönderimi için servis sözleşmesidir.
 * en: Service contract for sending push notifications to individual devices and FCM multicast (max 500).
 */
public interface PushNotificationService {
    /**
     * tr: Verilen cihaz token'ına başlık ve içerik ile push bildirimi gönderir.
     * en: Sends a push notification with the given title and body to the specified device token.
     */
    void send(String title, String body, String deviceToken);

    /**
     * tr: Başlık ve gövdeyle birlikte string data gönderir. Növbə push-u bookingId və branchId taşır.
     * en: Sends the title and body together with string data. A booking push carries bookingId and branchId.
     */
    void send(String title, String body, String deviceToken, Map<String, String> data);

    /**
     * tr: Sohbet bildirimi. {@code groupKey} data.bookingId ile aynıdır. iOS thread-id ve Android tag olur. Yalnız sohbet çağırır.
     * en: Chat notification. {@code groupKey} equals data.bookingId. It is the iOS thread-id and the Android tag. Only chat calls this.
     */
    void send(String title, String body, String deviceToken, Map<String, String> data, String groupKey);

    /**
     * tr: Staff cihazına {@code carcat-partner} ile push. Müşteri Firebase uygulamasını kullanmaz.
     *     Dönen değer FCM message id; hata olursa RuntimeException.
     * en: Staff-device push through {@code carcat-partner}. Does not use the customer Firebase app.
     *     Returns the FCM message id; failures raise RuntimeException.
     */
    String sendPartner(String title, String body, String deviceToken, Map<String, String> data);

    /**
     * tr: FCM sendEachForMulticast; en fazla 500 token. Dönen liste token sırasıyla başarı/başarısız.
     * en: FCM sendEachForMulticast; max 500 tokens. Returned list is success/fail aligned to token order.
     */
    List<Boolean> sendEachForMulticast(String title, String body, List<String> deviceTokens);

    /**
     * tr: Toplu admin push. Data boşsa eski multicast ile aynıdır.
     * en: Bulk admin push. An empty data map matches the previous multicast.
     */
    List<Boolean> sendEachForMulticast(String title, String body, List<String> deviceTokens, Map<String, String> data);
}
