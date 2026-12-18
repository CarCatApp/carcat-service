package com.carland.carland_service.service;

import com.carland.carland_service.entity.BranchChatCatalogMessage;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.BranchChatCatalogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchChatCatalogServiceTest {

    @Mock BranchChatCatalogRepository repository;
    @InjectMocks BranchChatCatalogService service;

    @Test
    void listPicksAcceptLanguage() {
        when(repository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(
                BranchChatCatalogMessage.builder()
                        .id(3L)
                        .textAz("Salam")
                        .textEn("Hello")
                        .textRu("Привет")
                        .sortOrder(1)
                        .build()));

        assertEquals("Hello", service.list("en-US,en;q=0.8").getItems().get(0).getText());
        assertEquals("Привет", service.list("ru").getItems().get(0).getText());
        assertEquals("Salam", service.list("az-AZ").getItems().get(0).getText());
        assertEquals("Salam", service.list(null).getItems().get(0).getText());
    }

    @Test
    void createRequiresAllThreeLanguages() {
        assertThrows(MissingFieldException.class, () -> service.create("Salam", "Hello", "  ", "1"));
        verify(repository, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }
}
