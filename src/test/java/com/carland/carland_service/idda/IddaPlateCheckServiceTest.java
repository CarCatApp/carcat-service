package com.carland.carland_service.idda;

import com.carland.carland_service.digitalfinance.DigitalFinanceClient;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.dto.response.CarResponse;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IddaPlateCheckServiceTest {

    @Mock DigitalFinanceClient digitalFinanceClient;
    @Mock IddaPlateCheckRepository iddaPlateCheckRepository;
    @Mock CustomerRepository customerRepository;
    @Mock CarRepository carRepository;
    @Mock IddaPlateCheckMailService iddaPlateCheckMailService;

    IddaPlateCheckService service;

    @BeforeEach
    void setUp() {
        service = new IddaPlateCheckService(
                digitalFinanceClient,
                iddaPlateCheckRepository,
                customerRepository,
                carRepository,
                new ObjectMapper(),
                iddaPlateCheckMailService);
    }

    @Test
    void adjacentAaPlateIsRejectedBeforeIdda() throws Exception {
        for (String plate : List.of("10AA000", "10-AA-000", "10 AA 000", "99aa123", "10\u0410\u0410000")) {
            InvalidStatusException ex = assertThrows(InvalidStatusException.class,
                    () -> service.check(plate, "050", "7", "az"));
            assertEquals("AA qeydiyyat nişanı icazəsi yoxdur", ex.getMessage());
        }
        InvalidStatusException en = assertThrows(InvalidStatusException.class,
                () -> service.check("10AA000", "050", "7", "en"));
        assertEquals("AA registration plates are not allowed", en.getMessage());
        verify(digitalFinanceClient, never()).exchange(anyString(), anyString(), any(), any(), any());
        verify(iddaPlateCheckRepository, never())
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any());
        verify(customerRepository, never()).findByUserIdAndPhoneNumberAndStatus(any(), any(), any());
    }

    @Test
    void code4DoesNotCountAndIsNotServedFromCache() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", code4()));

        CarResponse response = service.check("77-BU-669", "050", "7", "az");

        assertEquals("77 BU 669", response.getPlateNumber());
        assertEquals(4, response.getIddaStatusCode());
        assertEquals("13e79e85-2e94-4f81-932a-a7b3cccbfb70", response.getRequestIdentifier());
        assertEquals("limit", response.getIddaStatusMessage());
        assertNull(response.getMessage());
        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertNull(response.getVin());
        assertNull(response.getBrand());
        assertNull(response.getCarId());
        JsonNode json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(response));
        assertEquals("77 BU 669", json.path("plateNumber").asText());
        assertTrue(json.path("isRestrict").asBoolean());
        assertFalse(json.has("restrict"));
        assertFalse(Boolean.TRUE.equals(response.getFromIdda()));
        ArgumentCaptor<IddaPlateCheck> saved = ArgumentCaptor.forClass(IddaPlateCheck.class);
        verify(iddaPlateCheckRepository).save(saved.capture());
        assertFalse(saved.getValue().isCountsTowardLimit());
        assertEquals("77BU669", saved.getValue().getPlateKey());

        service.check("77BU669", "050", "7", "az");
        verify(digitalFinanceClient, times(2)).exchange(eq("GET"), anyString(), any(), anyString(), any());
        verify(carRepository, never()).findAllByVinIgnoreCase(anyString());
        verify(iddaPlateCheckMailService, times(2)).send(any());
    }

    @Test
    void permissionDeniedHidesIddaPayloadAndTheStoredCar() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77BU669"), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", code4WithCar()));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse response = service.check("77BU669", "050", "7", "az");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertEquals(4, response.getIddaStatusCode());
        assertEquals("limit", response.getIddaStatusMessage());
        assertNull(response.getMessage());
        assertNull(response.getVin());
        assertNull(response.getBrand());
        assertNull(response.getModel());
        assertNull(response.getCarId());
        assertNull(response.getCustomerId());
        assertNull(response.getMileage());
        verify(carRepository, never()).findAllByVinIgnoreCase(anyString());
    }

    @Test
    void liveSuccessIsOpenAndTheSecondOwnQueryIsRestrictedWithoutIdda() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77BU669"), any()))
                .thenReturn(List.of())
                .thenReturn(List.of(successRow(7L)));
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", successJson()));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse live = service.check("77BU669", "050", "7", "az");
        CarResponse capped = service.check("77BU669", "050", "7", "az");

        assertEquals("19XZE4F54NE012640", live.getVin());
        assertEquals(Boolean.FALSE, live.getIsRestrict());
        assertEquals(MessagesLangValues.SUCCESS.getMessageByLang("az"), live.getMessage());
        assertEquals("77 BU 669", capped.getPlateNumber());
        assertEquals(Boolean.TRUE, capped.getIsRestrict());
        assertNull(capped.getVin());
        assertNull(capped.getBrand());
        assertNull(capped.getCarId());
        assertEquals(MessagesLangValues.PLATE_QUERY_LIMIT.getMessageByLang("az"), capped.getMessage());
        verify(digitalFinanceClient, times(1)).exchange(eq("GET"), anyString(), any(), anyString(), any());
        verify(carRepository, times(1)).findAllByVinIgnoreCase(anyString());
        ArgumentCaptor<IddaPlateCheck> saved = ArgumentCaptor.forClass(IddaPlateCheck.class);
        verify(iddaPlateCheckRepository).save(saved.capture());
        assertEquals("HONDA", saved.getValue().getBrand());
        assertEquals("INSIGHT", saved.getValue().getModel());
        verify(iddaPlateCheckMailService, never()).send(any());
    }

    @Test
    void timeoutDoesNotSaveAndIsRestricted() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenThrow(new IOException("timed out"));

        CarResponse response = service.check("77BU669", "050", "7", "az");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertNull(response.getVin());
        assertEquals(MessagesLangValues.IDDA_UNAVAILABLE.getMessageByLang("az"), response.getMessage());
        verify(iddaPlateCheckRepository, never()).save(any());
        verify(carRepository, never()).findAllByVinIgnoreCase(anyString());
        verify(iddaPlateCheckMailService, never()).send(any());
    }

    @Test
    void unknownHostDoesNotSaveAndIsRestrictedInThreeLanguages() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenThrow(new java.net.UnknownHostException("idda.example"));

        for (String lang : List.of("az", "en", "ru")) {
            CarResponse response = service.check("77BU669", "050", "7", lang);
            assertEquals(Boolean.TRUE, response.getIsRestrict());
            assertNull(response.getVin());
            assertEquals(MessagesLangValues.IDDA_UNAVAILABLE.getMessageByLang(lang), response.getMessage());
        }
        verify(iddaPlateCheckRepository, never()).save(any());
    }

    @Test
    void http502DoesNotSaveAndIsRestricted() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(502, "text/plain", "bad gateway".getBytes(StandardCharsets.UTF_8)));

        CarResponse response = service.check("77BU669", "050", "7", "en");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertNull(response.getVin());
        assertEquals(MessagesLangValues.IDDA_UNAVAILABLE.getMessageByLang("en"), response.getMessage());
        verify(iddaPlateCheckRepository, never()).save(any());
        verify(carRepository, never()).findAllByVinIgnoreCase(anyString());
        verify(iddaPlateCheckMailService, never()).send(any());
    }

    @Test
    void code2SavesAndMails() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", code2()));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse response = service.check("77BU669", "050", "7", "az");

        assertEquals(2, response.getIddaStatusCode());
        assertEquals("ServiceError", response.getIddaStatusName());
        assertEquals("Xəta baş verdi", response.getIddaStatusMessage());
        assertEquals(MessagesLangValues.IDDA_UNAVAILABLE.getMessageByLang("az"), response.getMessage());
        assertEquals(Boolean.TRUE, response.getIsRestrict());
        ArgumentCaptor<IddaPlateCheck> saved = ArgumentCaptor.forClass(IddaPlateCheck.class);
        verify(iddaPlateCheckRepository).save(saved.capture());
        verify(iddaPlateCheckMailService).send(saved.getValue());
    }

    @Test
    void guideUserOnDemoPlateSkipsTheFullCapAndDoesNotCount() throws Exception {
        when(customerRepository.findByUserIdAndPhoneNumberAndStatus(55L, "050", "ACTIVE"))
                .thenReturn(Customer.builder().userId(55L).name("N").surname("M").phoneNumber("050").build());
        List<IddaPlateCheck> ten = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(successRow(55L));
        }
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77BU669"), any()))
                .thenReturn(ten);
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", successJson()));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse response = service.check("77-BU-669", "050", "55", "az");

        assertEquals(Boolean.FALSE, response.getIsRestrict());
        assertEquals("19XZE4F54NE012640", response.getVin());
        assertEquals(Boolean.TRUE, response.getFromIdda());
        ArgumentCaptor<IddaPlateCheck> saved = ArgumentCaptor.forClass(IddaPlateCheck.class);
        verify(iddaPlateCheckRepository).save(saved.capture());
        assertFalse(saved.getValue().isCountsTowardLimit());
        verify(digitalFinanceClient, times(1)).exchange(eq("GET"), anyString(), any(), anyString(), any());
    }

    @Test
    void guideUser92OnOwnPlatesSkipsTheFullCapAndDoesNotCount() throws Exception {
        when(customerRepository.findByUserIdAndPhoneNumberAndStatus(92L, "050", "ACTIVE"))
                .thenReturn(Customer.builder().userId(92L).name("N").surname("M").phoneNumber("050").build());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", successJson()));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        for (String plate : List.of("77 RK 011", "10-SS-001")) {
            String key = IddaPlateKey.of(plate);
            List<IddaPlateCheck> ten = new java.util.ArrayList<>();
            for (int i = 0; i < 10; i++) {
                ten.add(successRow(92L));
            }
            when(iddaPlateCheckRepository
                    .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq(key), any()))
                    .thenReturn(ten);

            CarResponse response = service.check(plate, "050", "92", "az");

            assertEquals(Boolean.FALSE, response.getIsRestrict(), plate);
            assertEquals(Boolean.TRUE, response.getFromIdda(), plate);
        }

        ArgumentCaptor<IddaPlateCheck> saved = ArgumentCaptor.forClass(IddaPlateCheck.class);
        verify(iddaPlateCheckRepository, times(2)).save(saved.capture());
        assertEquals("77RK011", saved.getAllValues().get(0).getPlateKey());
        assertEquals("10SS001", saved.getAllValues().get(1).getPlateKey());
        assertFalse(saved.getAllValues().get(0).isCountsTowardLimit());
        assertFalse(saved.getAllValues().get(1).isCountsTowardLimit());
        verify(digitalFinanceClient, times(2)).exchange(eq("GET"), anyString(), any(), anyString(), any());
    }

    @Test
    void guideUserOnAnotherPlateStillHitsTheCap() throws Exception {
        when(customerRepository.findByUserIdAndPhoneNumberAndStatus(92L, "050", "ACTIVE"))
                .thenReturn(Customer.builder().userId(92L).name("N").surname("M").phoneNumber("050").build());
        List<IddaPlateCheck> ten = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(successRow(92L));
        }
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77BU669"), any()))
                .thenReturn(ten);

        CarResponse response = service.check("77BU669", "050", "92", "az");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertEquals(MessagesLangValues.PLATE_QUERY_LIMIT.getMessageByLang("az"), response.getMessage());
        verify(digitalFinanceClient, never()).exchange(anyString(), anyString(), any(), any(), any());
    }

    @Test
    void otherUserOnGuidePlateStillHitsTheCap() throws Exception {
        customer();
        List<IddaPlateCheck> ten = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(successRow(1L));
        }
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77RK011"), any()))
                .thenReturn(ten);

        CarResponse response = service.check("77 RK 011", "050", "7", "az");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertEquals(MessagesLangValues.PLATE_QUERY_LIMIT.getMessageByLang("az"), response.getMessage());
        verify(digitalFinanceClient, never()).exchange(anyString(), anyString(), any(), any(), any());
    }

    @Test
    void thirdPlateQueryIsRestrictedAndHidesTheStoredCar() throws Exception {
        customer();
        IddaPlateCheck newer = successRow(2L);
        newer.setVin("NEWERVIN000000001");
        List<IddaPlateCheck> two = List.of(newer, successRow(1L));
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(eq("77BU669"), any()))
                .thenReturn(two);

        CarResponse response = service.check("77BU669", "050", "7", "az");

        assertEquals("77 BU 669", response.getPlateNumber());
        assertNull(response.getVin());
        assertNull(response.getBrand());
        assertNull(response.getCarId());
        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertEquals(MessagesLangValues.PLATE_QUERY_LIMIT.getMessageByLang("az"), response.getMessage());
        verify(digitalFinanceClient, never()).exchange(anyString(), anyString(), any(), any(), any());
        verify(carRepository, never()).findAllByVinIgnoreCase(anyString());
    }

    @Test
    void code0WithoutAVehicleSaysThePlateWasNotFound() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", statusJson(
                        0, "Successful", "Məlumat tapılmadı")));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse response = service.check("77BU669", "050", "7", "ru");

        assertEquals(Boolean.TRUE, response.getIsRestrict());
        assertNull(response.getVin());
        assertEquals("Məlumat tapılmadı", response.getIddaStatusMessage());
        assertEquals(MessagesLangValues.IDDA_PLATE_NOT_FOUND.getMessageByLang("ru"), response.getMessage());
    }

    @Test
    void code5UsesOneSentenceForBothPinMessages() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", statusJson(
                        5, "PinValidationError", "FİN-nin uzunluğu 7 simvol olmalıdır")))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", statusJson(
                        5, "PinValidationError", "FİN - i daxil edin")));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse length = service.check("77BU669", "050", "7", "en");
        CarResponse missing = service.check("77BU669", "050", "7", "az");

        assertEquals(MessagesLangValues.IDDA_NOT_NATURAL_PERSON.getMessageByLang("en"), length.getMessage());
        assertEquals("FİN-nin uzunluğu 7 simvol olmalıdır", length.getIddaStatusMessage());
        assertEquals(MessagesLangValues.IDDA_NOT_NATURAL_PERSON.getMessageByLang("az"), missing.getMessage());
        assertEquals("FİN - i daxil edin", missing.getIddaStatusMessage());
    }

    @Test
    void unknownCodeUsesTheDigitalFinanceSentence() throws Exception {
        customer();
        when(iddaPlateCheckRepository
                .findByPlateKeyAndCountsTowardLimitTrueAndQueriedAtAfterOrderByQueriedAtDesc(anyString(), any()))
                .thenReturn(List.of());
        when(digitalFinanceClient.exchange(eq("GET"), anyString(), any(), anyString(), any()))
                .thenReturn(new DigitalFinanceClient.Upstream(200, "application/json", statusJson(
                        9, "SomethingElse", "gözlənilməz")));
        when(iddaPlateCheckRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CarResponse response = service.check("77BU669", "050", "7", "en");

        assertEquals(9, response.getIddaStatusCode());
        assertEquals("gözlənilməz", response.getIddaStatusMessage());
        assertEquals(MessagesLangValues.IDDA_UNAVAILABLE.getMessageByLang("en"), response.getMessage());
        assertEquals(Boolean.TRUE, response.getIsRestrict());
    }

    private void customer() {
        when(customerRepository.findByUserIdAndPhoneNumberAndStatus(7L, "050", "ACTIVE"))
                .thenReturn(Customer.builder().userId(7L).name("A").surname("B").phoneNumber("050").build());
    }

    private static IddaPlateCheck successRow(Long userId) {
        return IddaPlateCheck.builder()
                .id(userId)
                .plateKey("77BU669")
                .plateNumber("77BU669")
                .vin("19XZE4F54NE012640")
                .brand("Honda")
                .model("Insight")
                .querierUserId(userId)
                .queriedAt(LocalDateTime.now().minusDays(1))
                .countsTowardLimit(true)
                .statusCode(0)
                .statusName("Successful")
                .build();
    }

    private static byte[] successJson() {
        return """
                {"RequestIdentifier":"8ec23951-d0ae-4d7d-a6c1-0b9eb1bbff0f","Status":{"Name":"Successful","Code":0,"Message":""},"Response":{"Certificate":{"Number":"BA535286","GivenDate":"25.11.2025"},"Car":{"NumberPlate":"77BU669","Mark":"HONDA INSIGHT MINIK","BodyNumber":"19XZE4F54NE012640","ManufactoringYear":"2022","Color":"Gümüşü metallik","EngineCapacity":"1496","EngineNumber":"3513075","Type":{"Id":3,"Description":"MINIK"}}}}
                """.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] statusJson(int code, String name, String message) {
        String json = """
                {"RequestIdentifier":"071e6c66-9325-4359-a5f4-3b1ae609db77","Status":{"Name":"%s","Code":%d,"Message":"%s"},"Response":null}
                """.formatted(name, code, message);
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] code2() {
        return """
                {"RequestIdentifier":"071e6c66-9325-4359-a5f4-3b1ae609db77","Status":{"Name":"ServiceError","Code":2,"Message":"Xəta baş verdi"},"Response":null}
                """.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] code4() {
        return """
                {"RequestIdentifier":"13e79e85-2e94-4f81-932a-a7b3cccbfb70","Status":{"Name":"ServiceRestrictedByPerson","Code":4,"Message":"limit"},"Response":null}
                """.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] code4WithCar() {
        return """
                {"RequestIdentifier":"13e79e85-2e94-4f81-932a-a7b3cccbfb70","Status":{"Name":"ServiceRestrictedByPerson","Code":4,"Message":"limit"},"Response":{"Car":{"NumberPlate":"77BU669","Mark":"HONDA INSIGHT MINIK","BodyNumber":"19XZE4F54NE012640","ManufactoringYear":"2022","Color":"Gümüşü metallik","EngineCapacity":"1496"}}}
                """.getBytes(StandardCharsets.UTF_8);
    }
}
