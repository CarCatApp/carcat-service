package com.carland.carland_service.dto.booking;

/**
 * tr: Status və sahə dəyişikliyini edən tərəf.
 * en: Who changed a booking status or field.
 */
public record BookingActor(Long id, String role) {

    public static final String SERVICE = "service";
    public static final String CUSTOMER = "customer";
    public static final String ADMIN = "admin";
    public static final String SYSTEM = "system";

    public static BookingActor customer(Long userId) {
        return new BookingActor(userId, CUSTOMER);
    }

    public static BookingActor service(Long userId) {
        return new BookingActor(userId, SERVICE);
    }

    public static BookingActor admin(Long userId) {
        return new BookingActor(userId, ADMIN);
    }

    public static BookingActor system() {
        return new BookingActor(null, SYSTEM);
    }
}
