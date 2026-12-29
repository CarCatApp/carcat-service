package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.CascoRequestBody;
import com.carland.carland_service.dto.response.CascoRequestResponse;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.CascoRequest;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CascoRequestRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CascoRequestServiceTest {

    @Mock CustomerRepository customerRepository;
    @Mock CarRepository carRepository;
    @Mock ColorRepository colorRepository;
    @Mock CascoRequestRepository cascoRequestRepository;
    @Mock VisitHistoryService visitHistoryService;
    @Mock CascoRequestMailService cascoRequestMailService;
    @InjectMocks CascoRequestService service;

    @Test
    void sendsOnlyTheChosenCar() {
        Customer customer = Customer.builder().userId(7L).name("Əli").surname("Məmmədov")
                .phoneNumber("0501112233").mail("ali@mail.az").pin("ABC1234").gender("MALE").build();
        Car car = Car.builder().carId(44L).vin("WBAJA9C50KB123456").plateNumber("10XX000")
                .brand("BMW").model("320").modelYear(2018).engineType("Benzin")
                .engineVolume(1998).mileage(45000L).customer(customer).build();
        CascoRequestBody body = new CascoRequestBody();
        body.setCarId(44L);

        when(customerRepository.findByUserId(7L)).thenReturn(customer);
        when(carRepository.findByCarIdAndCustomer(44L, customer)).thenReturn(car);
        when(visitHistoryService.listStoredByCar(car, "az")).thenReturn(List.of());
        when(cascoRequestRepository.save(any(CascoRequest.class))).thenAnswer(inv -> {
            CascoRequest row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(12L);
                row.setCreatedAt(LocalDateTime.of(2026, 12, 29, 8, 5));
            }
            return row;
        });
        when(cascoRequestMailService.send(any())).thenReturn(true);
        when(cascoRequestRepository.findById(12L)).thenAnswer(inv -> Optional.of(CascoRequest.builder()
                .id(12L).carId(44L).status(CascoRequest.PENDING).build()));

        CascoRequestResponse response = service.create(body, 7L, "az");

        assertEquals(12L, response.getId());
        assertEquals(44L, response.getCarId());
        assertEquals(CascoRequest.SENT, response.getStatus());
        assertEquals("Kasko sorğusu göndərildi.", response.getMessage());

        ArgumentCaptor<CascoRequestMailService.Notice> notice =
                ArgumentCaptor.forClass(CascoRequestMailService.Notice.class);
        verify(cascoRequestMailService).send(notice.capture());
        assertEquals(44L, car.getCarId());
        assertEquals("WBAJA9C50KB123456", notice.getValue().vin());
        assertEquals("Əli", notice.getValue().customerName());
        verify(carRepository).findByCarIdAndCustomer(eq(44L), eq(customer));
        verify(carRepository, never()).findByCarIdAndCustomer(eq(99L), any());
    }

    @Test
    void otherCustomersCarIsNotFound() {
        Customer customer = Customer.builder().userId(7L).build();
        CascoRequestBody body = new CascoRequestBody();
        body.setCarId(99L);
        when(customerRepository.findByUserId(7L)).thenReturn(customer);
        when(carRepository.findByCarIdAndCustomer(99L, customer)).thenReturn(null);

        assertThrows(ResourceNotFoundException.class, () -> service.create(body, 7L, "az"));
        verify(cascoRequestMailService, never()).send(any());
    }

    @Test
    void missingCarId() {
        assertThrows(MissingFieldException.class, () -> service.create(new CascoRequestBody(), 7L, "az"));
        assertThrows(MissingFieldException.class, () -> service.create(null, 7L, "az"));
        verify(customerRepository, never()).findByUserId(any());
    }

    @Test
    void mailFailureKeepsTheRow() {
        Customer customer = Customer.builder().userId(7L).name("Əli").build();
        Car car = Car.builder().carId(44L).vin("VIN1").customer(customer).build();
        CascoRequestBody body = new CascoRequestBody();
        body.setCarId(44L);
        when(customerRepository.findByUserId(7L)).thenReturn(customer);
        when(carRepository.findByCarIdAndCustomer(44L, customer)).thenReturn(car);
        when(visitHistoryService.listStoredByCar(car, "az")).thenReturn(List.of());
        when(cascoRequestRepository.save(any(CascoRequest.class))).thenAnswer(inv -> {
            CascoRequest row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(3L);
            }
            return row;
        });
        when(cascoRequestMailService.send(any())).thenReturn(false);
        when(cascoRequestRepository.findById(3L)).thenReturn(Optional.of(
                CascoRequest.builder().id(3L).carId(44L).status(CascoRequest.PENDING).build()));

        CascoRequestResponse response = service.create(body, 7L, "az");
        assertEquals(CascoRequest.MAIL_FAILED, response.getStatus());
        assertEquals("Kasko sorğusu saxlanıldı, e-mail göndərilmədi.", response.getMessage());
    }
}
