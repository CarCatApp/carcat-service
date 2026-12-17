package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.PushPayloadTemplateRequest;
import com.carland.carland_service.dto.response.PushPayloadTemplateView;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Promo;
import com.carland.carland_service.entity.PushCampaign;
import com.carland.carland_service.entity.PushPayloadTemplate;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PromoRepository;
import com.carland.carland_service.repository.PushPayloadTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * tr: Ekran şablonu. Promo yalnız BOOKING_CREATE iken kabul edilir ve müşteriye yazılır.
 * en: Screen templates. A promo is accepted only for BOOKING_CREATE and is written onto the customer.
 */
@Service
@RequiredArgsConstructor
public class PushPayloadTemplateService {

    static final String BOOKING_CREATE = "BOOKING_CREATE";
    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");

    private final PushPayloadTemplateRepository templateRepository;
    private final PromoRepository promoRepository;
    private final CustomerRepository customerRepository;

    public List<PushPayloadTemplateView> list() {
        return templateRepository.findAllByOrderByIdAsc().stream().map(this::view).toList();
    }

    @Transactional
    public PushPayloadTemplateView create(PushPayloadTemplateRequest request) {
        PushPayloadTemplate row = new PushPayloadTemplate();
        fill(row, request);
        return view(templateRepository.save(row));
    }

    /**
     * tr: Şablon satırını yeniler. Gönderilmiş kampanyadaki kopya değişmez.
     * en: Rewrites the template row. A copy already stored on a sent campaign stays as it was.
     */
    @Transactional
    public PushPayloadTemplateView update(Long id, PushPayloadTemplateRequest request) {
        if (id == null) {
            throw new ResourceNotFoundException("Payload template not found");
        }
        PushPayloadTemplate row = templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payload template not found"));
        fill(row, request);
        return view(templateRepository.save(row));
    }

    /**
     * tr: Şablonu siler. Kampanya kopyası durur; ekran listesinden düşer.
     * en: Deletes the template. A campaign copy remains; the screen list drops the row.
     */
    @Transactional
    public void delete(Long id) {
        if (id == null || !templateRepository.existsById(id)) {
            throw new ResourceNotFoundException("Payload template not found");
        }
        templateRepository.deleteById(id);
    }

    /**
     * tr: Seçilen şablonu kampanyaya kopyalar. Promo kodu yoksa promo alanları boş kalır.
     * en: Copies the chosen template onto the campaign. Promo fields stay empty when no code is sent.
     */
    public void attach(PushCampaign campaign, Long payloadId, String promoCode) {
        boolean promoAsked = !blank(promoCode);
        if (payloadId == null) {
            if (promoAsked) {
                throw new InvalidStatusException("Choose a screen before adding a promo");
            }
            return;
        }
        PushPayloadTemplate template = templateRepository.findById(payloadId)
                .orElseThrow(() -> new ResourceNotFoundException("Payload template not found"));
        campaign.setPayloadV(template.getVersion());
        campaign.setPayloadScreen(template.getScreen());
        campaign.setPayloadType(template.getPayloadType());
        campaign.setPayloadLink(template.getLink());
        if (!promoAsked) {
            return;
        }
        if (!BOOKING_CREATE.equals(template.getScreen())) {
            throw new InvalidStatusException("Promo is only for BOOKING_CREATE");
        }
        String key = promoCode.trim().toLowerCase(Locale.ROOT);
        Promo promo = promoRepository.findByCodeKey(key).orElse(null);
        if (promo == null || !promo.usableOn(LocalDate.now(BAKU))) {
            throw new InvalidStatusException("Promo code is not valid");
        }
        campaign.setPromoId(promo.getId());
        campaign.setPromoCode(promo.getCode());
    }

    /**
     * tr: Başka bir promo duran müşteriye yazılmaz. Aynı kod tekrar gelirse satır aynı kalır.
     * en: A customer who already has a different promo is left as-is. The same code again keeps the row.
     */
    @Transactional
    public void assignPromo(Collection<Long> userIds, Long promoId, String promoCode) {
        if (promoId == null || blank(promoCode) || userIds == null || userIds.isEmpty()) {
            return;
        }
        List<Customer> rows = customerRepository.findAllById(userIds);
        List<Customer> changed = new ArrayList<>();
        for (Customer customer : rows) {
            if (customer == null) {
                continue;
            }
            if (customer.getPromoId() != null && !customer.getPromoId().equals(promoId)) {
                continue;
            }
            if (promoId.equals(customer.getPromoId()) && Boolean.TRUE.equals(customer.getHasPromo())) {
                continue;
            }
            customer.setHasPromo(true);
            customer.setPromoId(promoId);
            customer.setPromoCode(promoCode);
            changed.add(customer);
        }
        if (!changed.isEmpty()) {
            customerRepository.saveAll(changed);
        }
    }

    private void fill(PushPayloadTemplate row, PushPayloadTemplateRequest request) {
        if (request == null) {
            throw MissingFieldException.required("name");
        }
        row.setName(required(request.getName(), "name", 80));
        row.setVersion(blank(request.getV()) ? "1" : clip(request.getV(), 8));
        row.setScreen(required(request.getScreen(), "screen", 64));
        row.setPayloadType(required(request.getType(), "type", 64));
        row.setLink(blank(request.getLink()) ? null : clip(request.getLink(), 500));
    }

    private PushPayloadTemplateView view(PushPayloadTemplate row) {
        return PushPayloadTemplateView.builder()
                .id(row.getId())
                .name(row.getName())
                .v(row.getVersion())
                .screen(row.getScreen())
                .type(row.getPayloadType())
                .link(row.getLink())
                .build();
    }

    private static String required(String value, String field, int max) {
        if (blank(value)) {
            throw MissingFieldException.required(field);
        }
        return clip(value, max);
    }

    private static String clip(String value, int max) {
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new InvalidStatusException(value.trim().substring(0, Math.min(24, trimmed.length())) + " is too long");
        }
        return trimmed;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
