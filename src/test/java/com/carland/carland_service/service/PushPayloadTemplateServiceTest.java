package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.PushPayloadTemplateRequest;
import com.carland.carland_service.dto.response.PushPayloadTemplateView;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Promo;
import com.carland.carland_service.entity.PushCampaign;
import com.carland.carland_service.entity.PushPayloadTemplate;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PromoRepository;
import com.carland.carland_service.repository.PushPayloadTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushPayloadTemplateServiceTest {

    @Mock PushPayloadTemplateRepository templates;
    @Mock PromoRepository promos;
    @Mock CustomerRepository customers;

    private PushPayloadTemplateService service;

    @BeforeEach
    void setUp() {
        service = new PushPayloadTemplateService(templates, promos, customers);
    }

    @Test
    void mileageTemplateCopiesWithoutPromo() {
        when(templates.findById(3L)).thenReturn(Optional.of(PushPayloadTemplate.builder()
                .id(3L)
                .name("Kilometre")
                .version("1")
                .screen("MILEAGE_UPDATE")
                .payloadType("MILEAGE_UPDATE")
                .build()));
        PushCampaign campaign = new PushCampaign();

        service.attach(campaign, 3L, null);

        assertEquals("1", campaign.getPayloadV());
        assertEquals("MILEAGE_UPDATE", campaign.getPayloadScreen());
        assertEquals("MILEAGE_UPDATE", campaign.getPayloadType());
        assertNull(campaign.getPromoCode());
    }

    @Test
    void promoOnMileageIsRejected() {
        when(templates.findById(3L)).thenReturn(Optional.of(PushPayloadTemplate.builder()
                .id(3L).version("1").screen("MILEAGE_UPDATE").payloadType("MILEAGE_UPDATE").build()));

        assertThrows(InvalidStatusException.class, () -> service.attach(new PushCampaign(), 3L, "YAZ"));
        verify(promos, never()).findByCodeKey(any());
    }

    @Test
    void bookingCreateStoresUsablePromo() {
        when(templates.findById(4L)).thenReturn(Optional.of(PushPayloadTemplate.builder()
                .id(4L).version("1").screen("BOOKING_CREATE").payloadType("BOOKING_CREATE").build()));
        Promo promo = Promo.builder()
                .id(9L)
                .code("YAZ")
                .status(Promo.ACTIVE)
                .expired(false)
                .startDate(LocalDate.now().minusDays(1))
                .endDate(LocalDate.now().plusDays(1))
                .build();
        when(promos.findByCodeKey("yaz")).thenReturn(Optional.of(promo));
        PushCampaign campaign = new PushCampaign();

        service.attach(campaign, 4L, "YAZ");

        assertEquals(9L, campaign.getPromoId());
        assertEquals("YAZ", campaign.getPromoCode());
    }

    @Test
    void differentPromoAlreadyOnTheCustomerIsKept() {
        Customer kept = Customer.builder().userId(7L).hasPromo(true).promoId(2L).promoCode("OLD").build();
        Customer empty = Customer.builder().userId(8L).build();
        when(customers.findAllById(List.of(7L, 8L))).thenReturn(List.of(kept, empty));

        service.assignPromo(List.of(7L, 8L), 9L, "YAZ");

        assertEquals("OLD", kept.getPromoCode());
        assertEquals("YAZ", empty.getPromoCode());
        assertTrue(empty.getHasPromo());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Customer>> saved = ArgumentCaptor.forClass(List.class);
        verify(customers).saveAll(saved.capture());
        assertEquals(List.of(empty), saved.getValue());
    }

    @Test
    void updateRewritesTheTemplate() {
        PushPayloadTemplate row = PushPayloadTemplate.builder()
                .id(4L)
                .name("Old")
                .version("1")
                .screen("HOME")
                .payloadType("HOME")
                .build();
        when(templates.findById(4L)).thenReturn(Optional.of(row));
        when(templates.save(row)).thenReturn(row);
        PushPayloadTemplateRequest request = new PushPayloadTemplateRequest();
        request.setName("Booking");
        request.setV("2");
        request.setScreen("BOOKING_CREATE");
        request.setType("BOOKING_CREATE");
        request.setLink("app://book");

        PushPayloadTemplateView view = service.update(4L, request);

        assertEquals("Booking", view.getName());
        assertEquals("2", view.getV());
        assertEquals("BOOKING_CREATE", row.getScreen());
        assertEquals("BOOKING_CREATE", row.getPayloadType());
        assertEquals("app://book", row.getLink());
    }

    @Test
    void deleteRemovesTheRow() {
        when(templates.existsById(4L)).thenReturn(true);

        service.delete(4L);

        verify(templates).deleteById(4L);
    }

    @Test
    void deleteMissingTemplateIsRejected() {
        when(templates.existsById(4L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> service.delete(4L));
        verify(templates, never()).deleteById(any());
    }
}
