package com.carland.carland_service.service;

import com.carland.carland_service.entity.AdminSectionGrant;
import com.carland.carland_service.entity.PanelHelper;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.repository.PanelHelperRepository;
import com.carland.carland_service.security.AdminSection;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.PanelHelpers;
import com.carland.carland_service.util.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * tr: Yardımcı PIN'i panel_helper'da durur. Auth users ve müşteri rolüne yazılmaz. Anahtarlar globaldir, Redis yok.
 * en: The helper PIN lives on panel_helper. Auth users and the customer role are not written. Switches are global, no Redis.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PanelHelperService {

    private final PanelHelperRepository helpers;
    private final AdminSectionGrantRepository grants;
    private final AdminAccessService adminAccessService;
    private final Argon2PasswordEncoder pins = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final SecureRandom random = new SecureRandom();

    public boolean isHelperPhone(String raw) {
        return PanelHelpers.PHONE.equals(PhoneNumbers.normalize(raw));
    }

    /**
     * tr: Doğru PIN'de yardımcı JWT. Müşteri login'i çağrılmaz.
     * en: Helper JWT on the right PIN. Customer login is not called.
     */
    public String loginToken(String rawPhone, String pin) {
        if (!isHelperPhone(rawPhone) || pin == null || !pin.matches("\\d{4}")) {
            return null;
        }
        PanelHelper row = helpers.findByPhoneNumber(PanelHelpers.PHONE).orElse(null);
        if (row == null
                || !PanelHelpers.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus())
                || !PanelHelpers.ROLE.equalsIgnoreCase(row.getRole())
                || row.getPinHash() == null
                || !pinMatches(pin, row.getPinHash())) {
            log.info("Panel helper login rejected");
            return null;
        }
        log.info("Panel helper login ok");
        return adminAccessService.issueHelperToken(row);
    }

    /**
     * tr: Hesap yoksa bir kez oluşturur ve düz PIN döner. Varsa null. Boot'ta çalışmaz.
     * en: Creates the account once and returns the plain PIN. Null when it already exists. Not run at boot.
     */
    @Transactional
    public String issueInitialPin() {
        if (helpers.findByPhoneNumber(PanelHelpers.PHONE).isPresent()) {
            return null;
        }
        String pin = randomPin();
        try {
            helpers.save(newHelper(pin));
        } catch (DataIntegrityViolationException ex) {
            return null;
        }
        log.info("Panel helper created phone={}", PanelHelpers.PHONE);
        return pin;
    }

    @Transactional
    public String resetPin() {
        String pin = randomPin();
        PanelHelper row = helpers.findByPhoneNumber(PanelHelpers.PHONE).orElseGet(this::blank);
        row.setPinHash(pins.encode(pin));
        row.setRole(PanelHelpers.ROLE);
        row.setStatus(PanelHelpers.STATUS_ACTIVE);
        if (row.getPhoneNumber() == null) {
            row.setPhoneNumber(PanelHelpers.PHONE);
        }
        if (row.getCreatedAt() == null) {
            row.setCreatedAt(LocalDateTime.now());
        }
        helpers.save(row);
        log.info("Panel helper pin reset phone={}", PanelHelpers.PHONE);
        return pin;
    }

    public Set<String> openKeys() {
        return adminAccessService.openSectionKeys();
    }

    @Transactional
    public void saveOpen(Collection<String> open) {
        Set<String> chosen = new HashSet<>();
        if (open != null) {
            for (String key : open) {
                if (key != null && AdminSection.switchable().stream().anyMatch(section -> section.getKey().equals(key))) {
                    chosen.add(key);
                }
            }
        }
        for (AdminSection section : AdminSection.switchable()) {
            AdminSectionGrant row = grants.findById(section.getKey()).orElseGet(() -> AdminSectionGrant.builder()
                    .sectionKey(section.getKey())
                    .build());
            row.setEnabled(chosen.contains(section.getKey()));
            grants.save(row);
        }
    }

    public String landingPath() {
        return adminAccessService.landingPath();
    }

    private PanelHelper newHelper(String pin) {
        PanelHelper row = blank();
        row.setPinHash(pins.encode(pin));
        return row;
    }

    private PanelHelper blank() {
        return PanelHelper.builder()
                .phoneNumber(PanelHelpers.PHONE)
                .role(PanelHelpers.ROLE)
                .status(PanelHelpers.STATUS_ACTIVE)
                .name("Helper")
                .createdAt(LocalDateTime.now())
                .build();
    }

    private boolean pinMatches(String pin, String hash) {
        try {
            return pins.matches(pin, hash);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String randomPin() {
        return String.format("%04d", random.nextInt(10000));
    }
}
