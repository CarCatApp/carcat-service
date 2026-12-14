package com.carland.carland_service.service;

import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.enums.UserStatus;
import com.carland.carland_service.repository.BusinessCustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class BusinessCustomerEnsureService {

    private final BusinessCustomerRepository businessCustomerRepository;

    @Transactional
    public void ensure(Long businessUserId, String phoneNumber, String name, String taxNumber, String acceptLanguage) {
        if (businessUserId == null || phoneNumber == null || phoneNumber.isBlank()) {
            throw new IllegalArgumentException("businessUserId and phoneNumber are required");
        }
        String phone = phoneNumber.trim();
        String lang = acceptLanguage != null && !acceptLanguage.isBlank() ? acceptLanguage : "az";
        BusinessCustomer byId = businessCustomerRepository.findByBusinessUserId(businessUserId);
        if (byId != null) {
            if (!UserStatus.ACTIVE.name().equalsIgnoreCase(byId.getStatus())) {
                log.warn("[business-customer-ensure] row exists but not ACTIVE | businessUserId={} status={}",
                        businessUserId, byId.getStatus());
                return;
            }
            refresh(byId, phone, name, taxNumber, lang);
            return;
        }
        BusinessCustomer byPhone = businessCustomerRepository.findByPhoneNumber(phone);
        if (byPhone != null) {
            log.warn("[business-customer-ensure] phone already used | phone={} ownerBusinessUserId={} eventId={}",
                    phone, byPhone.getBusinessUserId(), businessUserId);
            return;
        }
        businessCustomerRepository.save(BusinessCustomer.builder()
                .businessUserId(businessUserId)
                .phoneNumber(phone)
                .name(blankToNull(name))
                .taxNumber(blankToNull(taxNumber))
                .status(UserStatus.ACTIVE.name())
                .notificationLanguage(lang)
                .build());
        log.info("[business-customer-ensure] created | businessUserId={} phone={}", businessUserId, phone);
    }

    public boolean hasActive(Long businessUserId, String phoneNumber) {
        if (businessUserId == null || phoneNumber == null || phoneNumber.isBlank()) {
            return false;
        }
        return businessCustomerRepository.findByBusinessUserIdAndPhoneNumberAndStatus(
                businessUserId, phoneNumber.trim(), UserStatus.ACTIVE.name()) != null;
    }

    private void refresh(BusinessCustomer row, String phone, String name, String taxNumber, String lang) {
        boolean changed = false;
        if (!phone.equals(row.getPhoneNumber())) {
            BusinessCustomer other = businessCustomerRepository.findByPhoneNumber(phone);
            if (other != null && !row.getId().equals(other.getId())) {
                log.warn("[business-customer-ensure] phone owned by another row | phone={} ownerBusinessUserId={} eventId={}",
                        phone, other.getBusinessUserId(), row.getBusinessUserId());
                return;
            }
            row.setPhoneNumber(phone);
            changed = true;
        }
        String nextName = blankToNull(name);
        if (nextName != null && !nextName.equals(row.getName())) {
            row.setName(nextName);
            changed = true;
        }
        String nextTax = blankToNull(taxNumber);
        if (nextTax != null && !nextTax.equals(row.getTaxNumber())) {
            row.setTaxNumber(nextTax);
            changed = true;
        }
        if (row.getNotificationLanguage() == null || row.getNotificationLanguage().isBlank()) {
            row.setNotificationLanguage(lang);
            changed = true;
        }
        if (changed) {
            businessCustomerRepository.save(row);
            log.info("[business-customer-ensure] refreshed | businessUserId={}", row.getBusinessUserId());
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
