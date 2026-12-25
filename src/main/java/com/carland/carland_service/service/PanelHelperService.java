package com.carland.carland_service.service;

import com.carland.carland_service.entity.AdminSectionGrant;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.AdminSection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * tr: Yardımcı başlık anahtarları globaldir. Redis yok.
 * en: Helper section switches are global. No Redis.
 */
@Service
@RequiredArgsConstructor
public class PanelHelperService {

    private final AdminSectionGrantRepository grants;
    private final AdminAccessService adminAccessService;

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
}
