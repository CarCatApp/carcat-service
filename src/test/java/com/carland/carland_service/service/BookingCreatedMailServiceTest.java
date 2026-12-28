package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffBookingArrival;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.CommissionCustomerStatus;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CommissionCustomerStatusRepository;
import com.carland.carland_service.service.commission.CommissionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingCreatedMailServiceTest {

    @Mock MailService mailService;
    @Mock BookingRepository bookingRepository;
    @Mock CarRepository carRepository;
    @Mock ColorRepository colorRepository;
    @Mock CommissionCustomerStatusRepository statusRepository;

    @Test
    void sendsTheSameLetterToEachFixedAddress() {
        BookingCreatedMailService service = service(BookingCreatedMailService.DEFAULT_RECIPIENTS);
        StaffBookingArrival arrival = StaffBookingArrival.builder()
                .bookingId(9L)
                .branchId(7L)
                .partnerName("Hyper")
                .branchName("Xəqani")
                .ref("BK9")
                .bookingMode("approval")
                .status("pending")
                .day("26.10.2026")
                .start("09:00")
                .end("09:30")
                .brand("Toyota")
                .model("Camry")
                .vin("VIN1")
                .plateNumber("10-AA-010")
                .customerName("Ali <script>")
                .phone("0501112233")
                .packageName("Yağ")
                .packagePrice(4000)
                .serviceNames(List.of("Filter"))
                .issue("səs")
                .priceMin(12000)
                .priceMax(15000)
                .build();

        service.send(arrival);

        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(4)).sendPlainMail(to.capture(), eq("Yeni rezervasiya BK9 — Xəqani"), html.capture());
        assertEquals(List.of(
                "azadisali@gmail.com",
                "niftalizadeaziz@gmail.com",
                "nemat.mirzayev@gmail.com",
                "Nemat.Mirzayev@carcat.app"
        ), to.getAllValues());
        String body = html.getValue();
        assertTrue(body.contains("Təsdiq gözləyir"));
        assertTrue(body.contains("Təsdiqli"));
        assertTrue(body.contains("09:00–09:30"));
        assertTrue(body.contains("40.00 AZN"));
        assertTrue(body.contains("120.00 AZN – 150.00 AZN"));
        assertTrue(body.contains("Ali &lt;script&gt;"));
        assertFalse(body.contains("<script>"));
        assertTrue(body.contains("<b>Avtomobil statusu:</b> -"));
        assertTrue(body.contains("<b>Buraxılış ili:</b> -"));
        assertTrue(body.contains("<b>Yürüş:</b> -"));
        assertFalse(body.contains("null"));
    }

    @Test
    void letterCarriesVehicleFactsAndPanelCustomerType() {
        BookingCreatedMailService service = service("ops@x.com");
        when(bookingRepository.findById(9L)).thenReturn(Optional.of(Booking.builder()
                .id(9L)
                .carId(3L)
                .vin("VIN1")
                .carModelYear(2018)
                .carColor("Qara")
                .carBodyType("Sedan")
                .carEngineType("Benzin")
                .carEngineVolume(2494)
                .carMileage(120000L)
                .build()));
        when(carRepository.findByCarId(3L)).thenReturn(Car.builder()
                .carId(3L)
                .vin("VIN1")
                .transmissionType("Avtomat")
                .driveType("FWD")
                .timingBeltChoice("CHAIN")
                .build());
        when(statusRepository.findByVin("VIN1")).thenReturn(Optional.of(
                CommissionCustomerStatus.builder().vin("VIN1").status(CommissionStatus.OLD).build()));

        service.send(StaffBookingArrival.builder()
                .bookingId(9L)
                .branchId(7L)
                .ref("BK9")
                .branchName("Xəqani")
                .vin("VIN1")
                .brand("Toyota")
                .model("Camry")
                .build());

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Yeni rezervasiya BK9 — Xəqani"), html.capture());
        String body = html.getValue();
        assertTrue(body.contains("<b>Avtomobil statusu:</b> Təkrar avtomobil"));
        assertTrue(body.contains("<b>Buraxılış ili:</b> 2018"));
        assertTrue(body.contains("<b>Rəng:</b> Qara"));
        assertTrue(body.contains("<b>Ban növü:</b> Sedan"));
        assertTrue(body.contains("<b>Yanacaq növü:</b> Benzin"));
        assertTrue(body.contains("<b>Mühərrik həcmi:</b> 2494 sm³"));
        assertTrue(body.contains("<b>Sürətlər qutusu:</b> Avtomat"));
        assertTrue(body.contains("<b>Yürüş:</b> 120000 km"));
        assertTrue(body.contains("<b>Çəkiş tipi:</b> FWD"));
        assertTrue(body.contains("<b>Qaz paylama:</b> Zəncir"));
        assertTrue(body.contains("<b>Telefon:</b> -"));
        assertFalse(body.contains("null"));
    }

    @Test
    void branchTenAlsoGetsTheSameLetter() {
        BookingCreatedMailService service = service(BookingCreatedMailService.DEFAULT_RECIPIENTS);
        StaffBookingArrival arrival = StaffBookingArrival.builder()
                .bookingId(10L)
                .branchId(10L)
                .branchName("Bayramov")
                .ref("BK10")
                .build();

        service.send(arrival);

        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(5)).sendPlainMail(to.capture(), eq("Yeni rezervasiya BK10 — Bayramov"), html.capture());
        assertEquals("bayramovanarmin3@gmail.com", to.getAllValues().get(4));
        assertEquals(html.getAllValues().get(0), html.getAllValues().get(4));
    }

    @Test
    void oneBadAddressDoesNotStopTheOthers() {
        BookingCreatedMailService service = service("a@x.com,b@x.com");
        doThrow(new RuntimeException("brevo"))
                .when(mailService).sendPlainMail(eq("a@x.com"), anyString(), anyString());

        service.send(StaffBookingArrival.builder().bookingId(1L).ref("R").branchName("B").build());

        verify(mailService).sendPlainMail(eq("b@x.com"), eq("Yeni rezervasiya R — B"), anyString());
    }

    @Test
    void blankListSendsNothing() {
        BookingCreatedMailService service = service("  ");

        service.send(StaffBookingArrival.builder().bookingId(1L).build());

        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
    }

    private BookingCreatedMailService service(String emails) {
        return new BookingCreatedMailService(
                mailService, emails, bookingRepository, carRepository, colorRepository, statusRepository);
    }
}
