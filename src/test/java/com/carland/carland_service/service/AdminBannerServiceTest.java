package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AdminBannerSaveRequest;
import com.carland.carland_service.dto.response.AdminBannerBranchOption;
import com.carland.carland_service.dto.response.AdminBannerRow;
import com.carland.carland_service.dto.response.BannerItem;
import com.carland.carland_service.entity.Banner;
import com.carland.carland_service.entity.BannerListSettings;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Promo;
import com.carland.carland_service.enums.PartnerId;
import com.carland.carland_service.exceptions.AlreadyExistsException;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.BannerListSettingsRepository;
import com.carland.carland_service.repository.BannerRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.PromoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBannerServiceTest {

    @Mock BannerRepository bannerRepository;
    @Mock BranchRepository branchRepository;
    @Mock PhotoService photoService;
    @Mock PromoRepository promoRepository;
    @Mock BannerListSettingsRepository bannerListSettingsRepository;

    AdminBannerService service;

    @BeforeEach
    void setUp() {
        service = new AdminBannerService(bannerRepository, branchRepository, photoService, promoRepository,
                bannerListSettingsRepository);
    }

    @Test
    void createIgnoresShowingAndStatusFromTheClient() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> {
            Banner banner = invocation.getArgument(0);
            banner.setId(7L);
            return banner;
        });
        AdminBannerSaveRequest body = body("hyper babek prospekti", "  aci ", 99L);
        body.setShowing(true);
        body.setStatus(Banner.DEACTIVE);

        AdminBannerRow row = service.create(body);

        ArgumentCaptor<Banner> saved = ArgumentCaptor.forClass(Banner.class);
        verify(bannerRepository).save(saved.capture());
        assertFalse(saved.getValue().getShowing());
        assertEquals(Banner.ACTIVE, saved.getValue().getStatus());
        assertEquals(Banner.SERVICE, saved.getValue().getType());
        assertEquals(0, saved.getValue().getSortOrder());
        assertEquals("hyper babek prospekti", row.getTitle());
        assertEquals("aci", row.getDescription());
        assertEquals(99L, row.getBranchId());
        assertNull(row.getPercent());
        assertFalse(row.getShowing());
        assertEquals(Banner.ACTIVE, row.getStatus());
        verifyNoInteractions(branchRepository);
    }

    @Test
    void shortDescriptionIsRejected() {
        AdminBannerSaveRequest body = body("Babek", "ab", 1L);

        assertThrows(MissingFieldException.class, () -> service.create(body));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void descriptionOfThreeCharactersIsStored() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminBannerRow row = service.create(body("Babek", "  abc", 4L));

        assertEquals("abc", row.getDescription());
    }

    @Test
    void mobileListIsShowingAndActive() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("hyper babek prospekti")
                .description("Yağ dəyişimi")
                .branchId(12L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(banner));

        List<BannerItem> rows = service.visible("az");

        assertEquals(1, rows.size());
        assertEquals(4L, rows.get(0).getId());
        assertEquals("hyper babek prospekti", rows.get(0).getTitle());
        assertEquals("Yağ dəyişimi", rows.get(0).getDescription());
        assertEquals(12L, rows.get(0).getBranchId());
        assertEquals(Banner.SERVICE, rows.get(0).getType());
        assertTrue(rows.get(0).isShowing());
        assertEquals(Banner.ACTIVE, rows.get(0).getStatus());
        verify(bannerRepository).findVisible(Banner.ACTIVE);
    }

    @Test
    void oldHyperListDropsOtherShops() {
        Banner other = Banner.builder().id(1L).title("Kia").description("Yağ dəyişimi").branchId(20L)
                .showing(true).status(Banner.ACTIVE).build();
        Banner hyper = Banner.builder().id(2L).title("Hyper").description("Yağ dəyişimi").branchId(10L)
                .showing(true).status(Banner.ACTIVE).build();
        Banner info = Banner.builder().id(3L).title("CarCat").description("Elan").type(Banner.INFO)
                .showing(true).status(Banner.ACTIVE).build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(other, hyper, info));
        when(branchRepository.findByPartnerIdOrderByIdAsc(PartnerId.HYPER.getId()))
                .thenReturn(List.of(Branch.builder().id(10L).build()));

        List<BannerItem> rows = service.visibleForOldHyper("az");

        assertEquals(List.of(2L, 3L), rows.stream().map(BannerItem::getId).toList());
    }

    @Test
    void listReadsActiveOnly() {
        when(bannerRepository.findActiveOrdered(Banner.ACTIVE)).thenReturn(List.of());

        service.active();

        verify(bannerRepository).findActiveOrdered(Banner.ACTIVE);
    }

    @Test
    void branchListIsNamesSortedAndDoesNotCarryPartner() {
        when(branchRepository.findActiveWithActivePartner()).thenReturn(List.of(
                Branch.builder().id(2L).name("Zebra").build(),
                Branch.builder().id(1L).name("Babek").build()
        ));

        List<AdminBannerBranchOption> options = service.branches();

        assertEquals(2, options.size());
        assertEquals("Babek", options.get(0).getName());
        assertEquals(1L, options.get(0).getId());
        assertEquals("Zebra", options.get(1).getName());
    }

    @Test
    void turningShowingOnLeavesTheOtherBannerShowing() {
        Banner chosen = stored(false);
        Banner other = Banner.builder()
                .id(2L)
                .title("Eski")
                .description("abc")
                .branchId(8L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(chosen));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setShowing(true);

        AdminBannerRow row = service.update(1L, body);

        assertTrue(row.getShowing());
        assertTrue(other.getShowing());
        assertEquals("Babek", row.getTitle());
        assertEquals(Banner.ACTIVE, row.getStatus());
    }

    @Test
    void openingTheListKeepsEveryShowingBanner() {
        Banner newer = Banner.builder()
                .id(5L)
                .title("Yeni")
                .description("abc")
                .branchId(1L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        Banner older = Banner.builder()
                .id(2L)
                .title("Eski")
                .description("abc")
                .branchId(1L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findActiveOrdered(Banner.ACTIVE)).thenReturn(List.of(older, newer));

        List<AdminBannerRow> rows = service.active();

        assertTrue(newer.getShowing());
        assertTrue(older.getShowing());
        assertEquals(2, rows.size());
    }

    @Test
    void mobileListReturnsEveryShowingBannerInRepositoryOrder() {
        Banner first = Banner.builder()
                .id(2L)
                .title("Eski")
                .description("abc")
                .branchId(1L)
                .sortOrder(1)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        Banner second = Banner.builder()
                .id(5L)
                .title("Yeni")
                .description("abc")
                .type(Banner.ADDS)
                .url("https://carland.az")
                .sortOrder(2)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(first, second));

        List<BannerItem> rows = service.visible("az");

        assertEquals(2, rows.size());
        assertEquals(2L, rows.get(0).getId());
        assertEquals(5L, rows.get(1).getId());
        assertEquals(Banner.ADDS, rows.get(1).getType());
        assertEquals("https://carland.az", rows.get(1).getUrl());
    }

    @Test
    void setShowingLeavesTheOtherFields() {
        Banner existing = stored(true);
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setShowing(false);

        AdminBannerRow row = service.update(1L, body);

        assertFalse(row.getShowing());
        assertEquals("Babek", row.getTitle());
        assertEquals(3L, row.getBranchId());
        assertEquals(Banner.ACTIVE, row.getStatus());
        assertNull(row.getPercent());
    }

    @Test
    void editChangesTitleAndBranchIdWithoutResettingShowing() {
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(stored(true)));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = body("hyper babek prospekti", "yeni metn", 50L);
        body.setShowing(false);

        AdminBannerRow row = service.update(1L, body);

        assertEquals("hyper babek prospekti", row.getTitle());
        assertEquals(50L, row.getBranchId());
        assertTrue(row.getShowing());
        assertEquals(Banner.ACTIVE, row.getStatus());
        verifyNoInteractions(branchRepository);
    }

    @Test
    void deleteSetsDeactiveAndKeepsTheText() {
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(stored(false)));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setStatus(Banner.DEACTIVE);

        AdminBannerRow row = service.update(1L, body);

        assertEquals(Banner.DEACTIVE, row.getStatus());
        assertEquals("Babek", row.getTitle());
        assertFalse(row.getShowing());
    }

    @Test
    void panelCannotSetStatusActive() {
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(stored(false)));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setStatus(Banner.ACTIVE);

        assertThrows(InvalidStatusException.class, () -> service.update(1L, body));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void missingBannerIsNotFound() {
        when(bannerRepository.findById(9L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.update(9L, body("A", "abc", 1L)));
    }

    @Test
    void addsCreateStoresOptionalUrlAndRequiresAPhoto() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> {
            Banner banner = invocation.getArgument(0);
            banner.setId(8L);
            return banner;
        });
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setType(Banner.ADDS);
        body.setTitle("Kampanya");
        body.setDescription("yaz kampanyasi");
        body.setUrl("  ");
        body.setSortOrder(3);
        languages(body);

        AdminBannerRow row = service.create(body, file);

        assertEquals(Banner.ADDS, row.getType());
        assertEquals(null, row.getBranchId());
        assertEquals(null, row.getUrl());
        assertEquals(3, row.getSortOrder());
        verify(photoService).replaceBannerPhoto(file, 8L);
    }

    @Test
    void promoCreateStoresContextAndRequiresAPhoto() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> {
            Banner banner = invocation.getArgument(0);
            banner.setId(9L);
            return banner;
        });
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setType(Banner.PROMO);
        body.setTitle("Yay");
        body.setDescription("yay endirimi");
        body.setContext("  kod YAY  ");
        body.setPromoId(3L);
        languages(body);
        body.setUrl("https://carland.az/promo");
        body.setSortOrder(4);
        when(promoRepository.existsById(3L)).thenReturn(true);
        when(bannerRepository.findByPromoId(3L)).thenReturn(Optional.empty());
        Promo linked = Promo.builder().id(3L).build();
        when(promoRepository.findById(3L)).thenReturn(Optional.of(linked));

        AdminBannerRow row = service.create(body, file);

        assertEquals(Banner.PROMO, row.getType());
        assertEquals("kod YAY", row.getContext());
        assertEquals(3L, row.getPromoId());
        assertEquals(9L, linked.getBannerId());
        assertEquals("https://carland.az/promo", row.getUrl());
        assertEquals(null, row.getBranchId());
        verify(photoService).replaceBannerPhoto(file, 9L);
    }

    @Test
    void visibleByIdReturnsOneShowingBanner() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("Yay")
                .description("endirim")
                .type(Banner.PROMO)
                .promoId(3L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findById(4L)).thenReturn(Optional.of(banner));

        BannerItem item = service.visibleById(4L, "az");

        assertEquals(4L, item.getId());
        assertEquals(3L, item.getPromoId());
        assertEquals(Banner.PROMO, item.getType());
    }

    @Test
    void visibleByIdRejectsAClosedBanner() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("Yay")
                .description("endirim")
                .showing(false)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findById(4L)).thenReturn(Optional.of(banner));

        assertThrows(ResourceNotFoundException.class, () -> service.visibleById(4L, "az"));
    }

    @Test
    void aPromoCannotSitOnTwoBanners() {
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(promoRepository.existsById(3L)).thenReturn(true);
        when(bannerRepository.findByPromoId(3L)).thenReturn(Optional.of(Banner.builder().id(1L).build()));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setType(Banner.PROMO);
        body.setTitle("Yay");
        body.setDescription("yay endirimi");
        body.setContext("kod");
        body.setPromoId(3L);
        languages(body);

        assertThrows(AlreadyExistsException.class, () -> service.create(body, file));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void promoWithoutContextIsRejected() {
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setType(Banner.PROMO);
        body.setTitle("Yay");
        body.setDescription("yay endirimi");

        assertThrows(MissingFieldException.class, () -> service.create(body, file));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void promoEditStoresContext() {
        Banner existing = Banner.builder()
                .id(9L)
                .title("Yay")
                .description("yay endirimi")
                .context("eski")
                .promoId(3L)
                .type(Banner.PROMO)
                .url("https://carland.az/promo")
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findById(9L)).thenReturn(Optional.of(existing));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setTitle("Yay");
        body.setDescription("yeni metn");
        body.setContext("  yeni kod  ");
        body.setPromoId(7L);
        body.setUrl("https://carland.az/promo");
        languages(body);
        when(promoRepository.existsById(7L)).thenReturn(true);
        when(bannerRepository.findByPromoId(7L)).thenReturn(Optional.empty());

        AdminBannerRow row = service.update(9L, body);

        assertEquals("yeni kod", row.getContext());
        assertEquals(7L, row.getPromoId());
        assertEquals("yeni metn", row.getDescription());
        assertTrue(row.getShowing());
    }

    @Test
    void visibleClosesAnExpiredBannerThenReturnsTheRest() {
        LocalDate today = LocalDate.now(AdminBannerService.BAKU);
        Banner expired = Banner.builder().id(1L).title("Old").description("bitdi").lang(Banner.AZ)
                .showing(true).status(Banner.ACTIVE).expireDate(today.minusDays(1)).build();
        Banner live = Banner.builder().id(2L).title("Live").description("davam").lang(Banner.EN)
                .showing(true).status(Banner.ACTIVE).expireDate(today).build();
        when(bannerRepository.findExpiredShowing(eq(Banner.ACTIVE), eq(today))).thenReturn(List.of(expired));
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(live));

        List<BannerItem> rows = service.visible("en");

        assertFalse(expired.getShowing());
        verify(bannerRepository).saveAll(List.of(expired));
        assertEquals(1, rows.size());
        assertEquals(2L, rows.get(0).getId());
        assertEquals(today, rows.get(0).getExpireDate());
    }

    @Test
    void visibleKeepsABlankLanguageOnAzerbaijaniAndSkipsEnglish() {
        Banner legacy = Banner.builder().id(1L).title("Kohne").description("metn")
                .showing(true).status(Banner.ACTIVE).build();
        Banner english = Banner.builder().id(2L).title("Sale").description("text").lang(Banner.EN)
                .showing(true).status(Banner.ACTIVE).build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(legacy, english));

        List<BannerItem> rows = service.visible("az");

        assertEquals(List.of(1L), rows.stream().map(BannerItem::getId).toList());
        assertEquals(Banner.AZ, rows.get(0).getLang());
    }

    @Test
    void createStoresThreeLanguagesOnOneId() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        LocalDate expire = LocalDate.of(2026, 12, 1);
        AdminBannerSaveRequest body = body("Babek", "aciqliq", 4L);
        body.setLang("en");
        body.setExpireDate(expire);

        AdminBannerRow row = service.create(body);

        assertEquals(Banner.AZ, row.getLang());
        assertEquals("Babek", row.getTitle());
        assertEquals("Babek en", row.getTitleEn());
        assertEquals("Babek ru", row.getTitleRu());
        assertEquals("aciqliq en", row.getDescriptionEn());
        assertEquals("aciqliq ru", row.getDescriptionRu());
        assertEquals(expire, row.getExpireDate());
    }

    @Test
    void aMissingTranslationIsRejected() {
        AdminBannerSaveRequest body = body("Babek", "aciqliq", 4L);
        body.setTitleEn(" ");

        assertThrows(MissingFieldException.class, () -> service.create(body));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void visibleReturnsTheRequestedLanguageFromTheSameBanner() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("Yağ")
                .description("az metn")
                .context("az kod")
                .titleEn("Oil")
                .descriptionEn("en text")
                .contextEn("en code")
                .titleRu("Масло")
                .descriptionRu("ru text")
                .contextRu("ru kod")
                .type(Banner.PROMO)
                .promoId(3L)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(banner));
        when(bannerRepository.findById(4L)).thenReturn(Optional.of(banner));

        BannerItem english = service.visible("en").get(0);
        BannerItem russian = service.visible("ru").get(0);
        BannerItem azerbaijani = service.visibleById(4L, "az");

        assertEquals(4L, english.getId());
        assertEquals("Oil", english.getTitle());
        assertEquals("en text", english.getDescription());
        assertEquals("en code", english.getContext());
        assertEquals(Banner.EN, english.getLang());
        assertEquals("Масло", russian.getTitle());
        assertEquals("ru text", russian.getDescription());
        assertEquals(Banner.RU, russian.getLang());
        assertEquals("Yağ", azerbaijani.getTitle());
        assertEquals("az metn", azerbaijani.getDescription());
        assertEquals(Banner.AZ, azerbaijani.getLang());
        assertEquals(3L, azerbaijani.getPromoId());
    }

    @Test
    void aBlankEnglishCopyFallsBackToAzerbaijani() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("Yağ")
                .description("az metn")
                .titleRu("Масло")
                .descriptionRu("ru text")
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(banner));

        BannerItem item = service.visible("en").get(0);

        assertEquals(4L, item.getId());
        assertEquals("Yağ", item.getTitle());
        assertEquals("az metn", item.getDescription());
        assertEquals(Banner.AZ, item.getLang());
    }

    @Test
    void expireDateCanMoveForwardAndShowingCanOpenAgain() {
        Banner existing = stored(false);
        existing.setExpireDate(LocalDate.now(AdminBannerService.BAKU).minusDays(1));
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest edit = body("Babek", "yeni metn", 3L);
        edit.setExpireDate(LocalDate.now(AdminBannerService.BAKU).plusDays(2));

        AdminBannerRow edited = service.update(1L, edit);

        assertEquals(edit.getExpireDate(), edited.getExpireDate());
        assertFalse(edited.getShowing());

        AdminBannerSaveRequest show = new AdminBannerSaveRequest();
        show.setShowing(true);
        AdminBannerRow opened = service.update(1L, show);

        assertTrue(opened.getShowing());
        assertEquals(edit.getExpireDate(), opened.getExpireDate());
    }

    @Test
    void showingCannotOpenWhileTheExpireDateHasPassed() {
        Banner existing = stored(false);
        existing.setExpireDate(LocalDate.now(AdminBannerService.BAKU).minusDays(1));
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(existing));
        AdminBannerSaveRequest show = new AdminBannerSaveRequest();
        show.setShowing(true);

        assertThrows(InvalidStatusException.class, () -> service.update(1L, show));
        verify(bannerRepository, never()).save(any());
        assertFalse(existing.getShowing());
    }

    @Test
    void expireDateItselfIsNotExpiredAndABlankDateNeverExpires() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        assertFalse(AdminBannerService.isExpired(null, today));
        assertFalse(AdminBannerService.isExpired(today, today));
        assertFalse(AdminBannerService.isExpired(today.plusDays(1), today));
        assertTrue(AdminBannerService.isExpired(today.minusDays(1), today));
        assertNull(AdminBannerService.parseExpireDate("  "));
        assertEquals(LocalDate.of(2026, 12, 1), AdminBannerService.parseExpireDate("2026-12-01"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parseExpireDate("01/12/2026"));
    }

    @Test
    void addsWithoutPhotoIsRejected() {
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setType(Banner.INFO);
        body.setTitle("Melumat");
        body.setDescription("qisa metn");

        assertThrows(MissingFieldException.class, () -> service.create(body, null));
    }

    @Test
    void createStoresAnOptionalPercent() {
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = body("Babek", "aciqliq", 4L);
        body.setPercent("20");

        AdminBannerRow row = service.create(body);

        assertEquals("20", row.getPercent());
    }

    @Test
    void createRejectsAPercentOutsideZeroToHundred() {
        AdminBannerSaveRequest body = body("Babek", "aciqliq", 4L);
        body.setPercent("101");

        assertThrows(InvalidStatusException.class, () -> service.create(body));
        verify(bannerRepository, never()).save(any());
    }

    @Test
    void mobileListReturnsPercentWhenItIsFilled() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("hyper babek prospekti")
                .description("Yağ dəyişimi")
                .titleEn("hyper babek avenue")
                .descriptionEn("Oil change")
                .titleRu("гипер бабек")
                .descriptionRu("Замена масла")
                .branchId(12L)
                .percent(20)
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(banner));

        BannerItem item = service.visible("az").get(0);

        assertEquals("20% endirim", item.getPercent());
        assertEquals("20% off", service.visible("en").get(0).getPercent());
        assertEquals("скидка 20%", service.visible("ru").get(0).getPercent());
    }

    @Test
    void editCanSetAndClearPercent() {
        Banner existing = stored(true);
        existing.setPercent(10);
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest set = body("Babek", "yeni metn", 3L);
        set.setPercent("25");

        AdminBannerRow edited = service.update(1L, set);

        assertEquals("25", edited.getPercent());
        assertTrue(edited.getShowing());

        AdminBannerSaveRequest clear = body("Babek", "yeni metn", 3L);
        AdminBannerRow cleared = service.update(1L, clear);

        assertNull(cleared.getPercent());
        assertTrue(cleared.getShowing());
    }

    @Test
    void showingToggleLeavesPercent() {
        Banner existing = stored(true);
        existing.setPercent(30);
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(bannerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setShowing(false);

        AdminBannerRow row = service.update(1L, body);

        assertFalse(row.getShowing());
        assertEquals("30", row.getPercent());
    }

    @Test
    void parsePercentAcceptsBlankAndRejectsJunk() {
        assertNull(AdminBannerService.parsePercent(null));
        assertNull(AdminBannerService.parsePercent(""));
        assertEquals(0, AdminBannerService.parsePercent("0"));
        assertEquals(100, AdminBannerService.parsePercent("100"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("  "));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent(" 15"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("15 "));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("20%"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("off"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("015"));
        assertThrows(InvalidStatusException.class, () -> AdminBannerService.parsePercent("101"));
    }

    @Test
    void formatPercentFollowsAcceptLanguage() {
        assertNull(AdminBannerService.formatPercent(null, "en"));
        assertEquals("15% endirim", AdminBannerService.formatPercent(15, "az"));
        assertEquals("15% off", AdminBannerService.formatPercent(15, "en"));
        assertEquals("скидка 15%", AdminBannerService.formatPercent(15, "ru"));
        assertEquals("24% off", AdminBannerService.formatPercent(24, "en-US"));
    }

    @Test
    void visibleWithModeKeepsOnlyAFilledPercent() {
        Banner withPercent = Banner.builder().id(1L).title("Faiz").description("endirim").lang(Banner.AZ)
                .percent(0).showing(true).status(Banner.ACTIVE).build();
        Banner blank = Banner.builder().id(2L).title("Sade").description("metn").lang(Banner.AZ)
                .showing(true).status(Banner.ACTIVE).build();
        when(bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)).thenReturn(Optional.of(
                BannerListSettings.builder().id(1L).percentMode(BannerListSettings.WITH).build()));
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(withPercent, blank));

        List<BannerItem> rows = service.visible("az");

        assertEquals(List.of(1L), rows.stream().map(BannerItem::getId).toList());
        assertEquals("0% endirim", rows.get(0).getPercent());
    }

    @Test
    void visibleWithoutModeKeepsOnlyABlankPercent() {
        Banner withPercent = Banner.builder().id(1L).title("Faiz").description("endirim").lang(Banner.AZ)
                .percent(15).showing(true).status(Banner.ACTIVE).build();
        Banner blank = Banner.builder().id(2L).title("Sade").description("metn").lang(Banner.AZ)
                .showing(true).status(Banner.ACTIVE).build();
        when(bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)).thenReturn(Optional.of(
                BannerListSettings.builder().id(1L).percentMode(BannerListSettings.WITHOUT).build()));
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(withPercent, blank));

        List<BannerItem> rows = service.visible("az");

        assertEquals(List.of(2L), rows.stream().map(BannerItem::getId).toList());
        assertNull(rows.get(0).getPercent());
    }

    @Test
    void oldHyperListAlsoHonorsThePercentMode() {
        Banner hyperPlain = Banner.builder().id(2L).title("Hyper").description("Yağ dəyişimi").branchId(10L)
                .showing(true).status(Banner.ACTIVE).build();
        Banner hyperPercent = Banner.builder().id(4L).title("Hyper faiz").description("Yağ dəyişimi").branchId(10L)
                .percent(15).showing(true).status(Banner.ACTIVE).build();
        when(bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)).thenReturn(Optional.of(
                BannerListSettings.builder().id(1L).percentMode(BannerListSettings.WITH).build()));
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(hyperPlain, hyperPercent));
        when(branchRepository.findByPartnerIdOrderByIdAsc(PartnerId.HYPER.getId()))
                .thenReturn(List.of(Branch.builder().id(10L).build()));

        List<BannerItem> rows = service.visibleForOldHyper("az");

        assertEquals(List.of(4L), rows.stream().map(BannerItem::getId).toList());
    }

    @Test
    void missingPercentModeReturnsEveryBanner() {
        Banner withPercent = Banner.builder().id(1L).title("Faiz").description("endirim").lang(Banner.AZ)
                .percent(15).showing(true).status(Banner.ACTIVE).build();
        Banner blank = Banner.builder().id(2L).title("Sade").description("metn").lang(Banner.AZ)
                .showing(true).status(Banner.ACTIVE).build();
        when(bannerRepository.findVisible(Banner.ACTIVE)).thenReturn(List.of(withPercent, blank));

        List<BannerItem> rows = service.visible("az");

        assertEquals(List.of(1L, 2L), rows.stream().map(BannerItem::getId).toList());
        assertEquals(BannerListSettings.ALL, service.percentMode().getMode());
    }

    @Test
    void savePercentModeWritesTheSingleRow() {
        when(bannerListSettingsRepository.findById(BannerListSettings.ROW_ID)).thenReturn(Optional.empty());
        when(bannerListSettingsRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(BannerListSettings.WITH, service.savePercentMode("WITH").getMode());

        ArgumentCaptor<BannerListSettings> saved = ArgumentCaptor.forClass(BannerListSettings.class);
        verify(bannerListSettingsRepository).save(saved.capture());
        assertEquals(BannerListSettings.ROW_ID, saved.getValue().getId());
        assertEquals(BannerListSettings.WITH, saved.getValue().getPercentMode());
    }

    @Test
    void unknownPercentModeIsRejected() {
        assertThrows(MissingFieldException.class, () -> service.savePercentMode(" "));
        assertThrows(InvalidStatusException.class, () -> service.savePercentMode("half"));
        verify(bannerListSettingsRepository, never()).save(any());
    }

    @Test
    void oneBannerIgnoresThePercentMode() {
        Banner banner = Banner.builder()
                .id(4L)
                .title("Yay")
                .description("endirim")
                .showing(true)
                .status(Banner.ACTIVE)
                .build();
        when(bannerRepository.findById(4L)).thenReturn(Optional.of(banner));

        BannerItem item = service.visibleById(4L, "az");

        assertEquals(4L, item.getId());
        verify(bannerListSettingsRepository, never()).findById(any());
    }

    @Test
    void createRejectsAPercentWithSpaceOrText() {
        AdminBannerSaveRequest spaced = body("Babek", "aciqliq", 4L);
        spaced.setPercent("15 ");
        assertThrows(InvalidStatusException.class, () -> service.create(spaced));

        AdminBannerSaveRequest text = body("Babek", "aciqliq", 4L);
        text.setPercent("15% off");
        assertThrows(InvalidStatusException.class, () -> service.create(text));
        verify(bannerRepository, never()).save(any());
    }

    private static AdminBannerSaveRequest body(String title, String description, Long branchId) {
        AdminBannerSaveRequest body = new AdminBannerSaveRequest();
        body.setTitle(title);
        body.setDescription(description);
        body.setBranchId(branchId);
        languages(body);
        return body;
    }

    private static void languages(AdminBannerSaveRequest body) {
        String title = body.getTitle() == null ? "" : body.getTitle().trim();
        String description = body.getDescription() == null ? "" : body.getDescription().trim();
        if (title.isEmpty()) {
            title = "Title";
        }
        if (description.length() < 3) {
            description = "text";
        }
        body.setTitleEn(title + " en");
        body.setTitleRu(title + " ru");
        body.setDescriptionEn(description + " en");
        body.setDescriptionRu(description + " ru");
        if (body.getContext() != null && !body.getContext().isBlank()) {
            String context = body.getContext().trim();
            body.setContextEn(context + " en");
            body.setContextRu(context + " ru");
        }
    }

    private static Banner stored(boolean showing) {
        return Banner.builder()
                .id(1L)
                .title("Babek")
                .description("abc")
                .branchId(3L)
                .showing(showing)
                .status(Banner.ACTIVE)
                .build();
    }
}
