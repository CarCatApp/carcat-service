package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BranchChatCatalogItem;
import com.carland.carland_service.dto.booking.BranchChatCatalogResponse;
import com.carland.carland_service.entity.BranchChatCatalogMessage;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BranchChatCatalogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * tr: Birbaşa sohbet hazır mesajları. Mobil Accept-Language ile tek dil alır. Admin üç dili birden yazar.
 * en: Canned direct-chat lines. Mobile reads one language from Accept-Language. Admin writes all three.
 */
@Service
@RequiredArgsConstructor
public class BranchChatCatalogService {

    private static final int MAX_TEXT = 2000;

    private final BranchChatCatalogRepository repository;

    @Transactional(readOnly = true)
    public BranchChatCatalogResponse list(String acceptLanguage) {
        String lang = BookingMineService.langOf(acceptLanguage);
        List<BranchChatCatalogItem> items = repository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(row -> BranchChatCatalogItem.builder()
                        .id(row.getId())
                        .text(textOf(row, lang))
                        .build())
                .toList();
        return BranchChatCatalogResponse.builder().items(items).build();
    }

    @Transactional(readOnly = true)
    public List<BranchChatCatalogMessage> adminList() {
        return repository.findAllByOrderBySortOrderAscIdAsc();
    }

    @Transactional
    public BranchChatCatalogMessage create(String textAz, String textEn, String textRu, String sortOrder) {
        return repository.save(fill(new BranchChatCatalogMessage(), textAz, textEn, textRu, sortOrder));
    }

    @Transactional
    public void update(Long id, String textAz, String textEn, String textRu, String sortOrder) {
        BranchChatCatalogMessage row = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("message not found"));
        repository.save(fill(row, textAz, textEn, textRu, sortOrder));
    }

    @Transactional
    public void delete(Long id) {
        if (id == null || !repository.existsById(id)) {
            throw new ResourceNotFoundException("message not found");
        }
        repository.deleteById(id);
    }

    static String textOf(BranchChatCatalogMessage row, String lang) {
        if ("en".equals(lang)) {
            return row.getTextEn();
        }
        if ("ru".equals(lang)) {
            return row.getTextRu();
        }
        return row.getTextAz();
    }

    private static BranchChatCatalogMessage fill(
            BranchChatCatalogMessage row, String textAz, String textEn, String textRu, String sortOrder) {
        row.setTextAz(requiredText(textAz, "textAz"));
        row.setTextEn(requiredText(textEn, "textEn"));
        row.setTextRu(requiredText(textRu, "textRu"));
        row.setSortOrder(sortOf(sortOrder));
        return row;
    }

    private static String requiredText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw MissingFieldException.required(field);
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_TEXT) {
            throw new MissingFieldException("Text exceeds 2000 characters");
        }
        return trimmed;
    }

    private static int sortOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new MissingFieldException("sortOrder");
        }
    }
}
