package com.carland.carland_service.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * tr: Açık kampanya yazılarını sıraya dizer. Çakışma kontrolü kilitten sonra yapılır.
 * en: Serializes enabled-campaign writes. Overlap is checked after the lock.
 */
@Component
public class AppIconCampaignLock {

    static final long LOCK_KEY = 87231401L;

    @PersistenceContext
    private EntityManager entityManager;

    public void lockWrites() {
        entityManager.createNativeQuery("select pg_advisory_xact_lock(" + LOCK_KEY + ")").getSingleResult();
    }
}
