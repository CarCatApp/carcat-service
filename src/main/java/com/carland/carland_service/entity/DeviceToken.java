package com.carland.carland_service.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * tr: "device_tokens" tablosunu modelleyen entity; FCM cihaz token'ını saklar.
 *     userId doluysa cihaz kayıtlıdır (logout olsa da). userId boşsa kayıtsız kurulumdur.
 * en: Entity modeling the "device_tokens" table; stores the FCM device token.
 *     A filled userId means a registered device (even after logout). A null userId is an unregistered install.
 */
@Entity
@Table(name = "device_tokens")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "user_id", unique = true)
    Long userId;

    @Column(name = "device_token", nullable = false, unique = true)
    String deviceToken;

    @Column(name = "platform", nullable = false, length = 20)
    String platform;

    /** App language for this device: az, en, or ru. Used when there is no customer row. */
    @Column(name = "language", length = 8)
    String language;

}
