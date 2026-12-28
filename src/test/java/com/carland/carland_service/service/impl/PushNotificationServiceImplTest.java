package com.carland.carland_service.service.impl;

import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MulticastMessage;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PushNotificationServiceImplTest {

    @Test
    void iosMessagesCarryTheCustomSound() {
        Message single = PushNotificationServiceImpl.buildMessage("Başlıq", "Mətn", "token-1");
        MulticastMessage batch = PushNotificationServiceImpl.buildMulticast("Başlıq", "Mətn", List.of("token-1", "token-2"));

        assertTrue(contains(single, "Başlıq"), "title");
        assertTrue(contains(single, PushNotificationServiceImpl.IOS_SOUND), describe(single));
        assertTrue(contains(batch, PushNotificationServiceImpl.IOS_SOUND), describe(batch));
        assertFalse(contains(single, "bookingId"), describe(single));
    }

    @Test
    void bookingMessageCarriesTheIds() {
        Message message = PushNotificationServiceImpl.buildMessage(
                "Başlıq", "Mətn", "token-1", Map.of("bookingId", "4", "branchId", "1"));

        assertTrue(contains(message, "bookingId"), describe(message));
        assertTrue(contains(message, "4"), describe(message));
        assertTrue(contains(message, "branchId"), describe(message));
        assertTrue(contains(message, "1"), describe(message));
        assertNull(mapValue(message, "thread-id"));
        assertNull(fieldString(message, "tag"));
    }

    @Test
    void multicastCarriesScreenData() {
        MulticastMessage batch = PushNotificationServiceImpl.buildMulticast(
                "Başlıq", "Mətn", List.of("token-1"),
                Map.of("v", "1", "screen", "MILEAGE_UPDATE", "type", "MILEAGE_UPDATE"));

        assertTrue(contains(batch, "MILEAGE_UPDATE"), describe(batch));
        assertTrue(contains(batch, "screen"), describe(batch));
    }

    @Test
    void chatMessageGroupsByBookingOnIosAndAndroid() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "chat_new_message");
        data.put("bookingId", "4");
        data.put("branchId", "1");
        Message message = PushNotificationServiceImpl.buildMessage(
                "Nərimanov", "uygundur?", "token-1", data, "4");

        assertEquals("4", mapValue(message, "thread-id"));
        assertEquals("4", fieldString(message, "tag"));
        assertEquals("uygundur?", fieldString(message, "body"));
        assertTrue(contains(message, PushNotificationServiceImpl.IOS_SOUND), describe(message));
        assertTrue(contains(message, "chat_new_message"), describe(message));
        assertTrue(contains(message, "branchId"), describe(message));
    }

    @Test
    void partnerMessageHasChannelAndDefaultSound() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("bookingId", "782");
        data.put("branchId", "12");
        Message message = PushNotificationServiceImpl.buildPartnerMessage(
                "Yeni rezervasiya", "Bosch: CC-397480", "staff-tok", data);

        assertTrue(contains(message, "Yeni rezervasiya"), describe(message));
        assertTrue(contains(message, "Bosch: CC-397480"), describe(message));
        assertTrue(contains(message, "bookingId"), describe(message));
        assertTrue(contains(message, "782"), describe(message));
        assertTrue(contains(message, PushNotificationServiceImpl.PARTNER_ANDROID_CHANNEL), describe(message));
        assertTrue(contains(message, PushNotificationServiceImpl.PARTNER_IOS_SOUND), describe(message));
        assertFalse(contains(message, PushNotificationServiceImpl.IOS_SOUND), describe(message));
    }

    @Test
    void blankGroupKeyDoesNotGroup() {
        Message message = PushNotificationServiceImpl.buildMessage(
                "Başlıq", "Mətn", "token-1", Map.of("bookingId", "4"), "  ");

        assertNull(mapValue(message, "thread-id"));
        assertNull(fieldString(message, "tag"));
        assertTrue(contains(message, PushNotificationServiceImpl.IOS_SOUND), describe(message));
    }

    private static boolean contains(Object value, String needle) {
        return walk(value, needle, 0, new IdentityHashMap<>());
    }

    private static Object mapValue(Object value, String key) {
        return mapValue(value, key, 0, new IdentityHashMap<>());
    }

    private static String fieldString(Object value, String fieldName) {
        return fieldString(value, fieldName, 0, new IdentityHashMap<>());
    }

    private static Object mapValue(Object value, String key, int depth, IdentityHashMap<Object, Boolean> seen) {
        if (value == null || depth > 8 || !(value instanceof Map<?, ?> || isAppType(value)) || seen.containsKey(value)) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            seen.put(value, Boolean.TRUE);
            if (map.containsKey(key)) {
                return map.get(key);
            }
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object found = mapValue(entry.getValue(), key, depth + 1, seen);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        seen.put(value, Boolean.TRUE);
        for (Field field : fieldsOf(value.getClass())) {
            Object child = read(field, value);
            Object found = mapValue(child, key, depth + 1, seen);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String fieldString(Object value, String fieldName, int depth, IdentityHashMap<Object, Boolean> seen) {
        if (value == null || depth > 8 || !isAppType(value) || seen.containsKey(value)) {
            return null;
        }
        seen.put(value, Boolean.TRUE);
        for (Field field : fieldsOf(value.getClass())) {
            Object child = read(field, value);
            if (field.getName().equals(fieldName) && child instanceof String text) {
                return text;
            }
            String nested = fieldString(child, fieldName, depth + 1, seen);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static boolean isAppType(Object value) {
        Class<?> type = value.getClass();
        return !type.isPrimitive() && !type.getName().startsWith("java.");
    }

    private static List<Field> fieldsOf(Class<?> type) {
        List<Field> fields = new java.util.ArrayList<>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    fields.add(field);
                }
            }
            current = current.getSuperclass();
        }
        return fields;
    }

    private static Object read(Field field, Object value) {
        field.setAccessible(true);
        try {
            return field.get(value);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String describe(Object value) {
        return value.getClass().getName();
    }

    private static boolean walk(Object value, String needle, int depth, IdentityHashMap<Object, Boolean> seen) {
        if (value == null || depth > 8 || seen.containsKey(value)) {
            return false;
        }
        if (value instanceof String text) {
            return text.contains(needle);
        }
        if (value instanceof Map<?, ?> map) {
            seen.put(value, Boolean.TRUE);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (walk(entry.getKey(), needle, depth + 1, seen) || walk(entry.getValue(), needle, depth + 1, seen)) {
                    return true;
                }
            }
            return false;
        }
        if (value instanceof Iterable<?> iterable) {
            seen.put(value, Boolean.TRUE);
            for (Object item : iterable) {
                if (walk(item, needle, depth + 1, seen)) {
                    return true;
                }
            }
            return false;
        }
        Class<?> type = value.getClass();
        if (type.isPrimitive() || type.getName().startsWith("java.")) {
            return String.valueOf(value).contains(needle);
        }
        seen.put(value, Boolean.TRUE);
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    if (walk(field.get(value), needle, depth + 1, seen)) {
                        return true;
                    }
                } catch (IllegalAccessException ex) {
                    throw new IllegalStateException(ex);
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }
}
