package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffBookingArrival;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.BookingStaffStatus;
import com.carland.carland_service.repository.BookingStaffRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.DeviceTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffBookingPushServiceTest {

    @Mock BookingStaffRepository staffRepository;
    @Mock BranchRepository branchRepository;
    @Mock DeviceTokenRepository deviceTokenRepository;
    @Mock PushNotificationService pushNotificationService;
    @InjectMocks StaffBookingPushService service;

    @Test
    void sendsToStaffUserIdNotCustomer() {
        StaffBookingArrival arrival = arrival();
        when(branchRepository.findByIdWithPartner(12L)).thenReturn(Optional.of(branch()));
        when(staffRepository.findArrivalRecipients(12L, 9L)).thenReturn(List.of(staff(100000013L)));
        when(deviceTokenRepository.findByUserId(100000013L)).thenReturn(token(100000013L, "staff-tok"));
        when(pushNotificationService.sendPartner(anyString(), anyString(), eq("staff-tok"), anyMap()))
                .thenReturn("projects/carcat-partner/messages/abc");

        service.sendNewBooking(arrival);

        verify(deviceTokenRepository).findByUserId(100000013L);
        verify(deviceTokenRepository, never()).findByUserId(53L);
        ArgumentCaptor<Map<String, String>> data = ArgumentCaptor.forClass(Map.class);
        verify(pushNotificationService).sendPartner(
                eq("Yeni rezervasiya"),
                eq("Bosch Avtoservis Xırdalan: CC-397480. 28.12.2026, 11:00"),
                eq("staff-tok"),
                data.capture());
        assertEquals("782", data.getValue().get("bookingId"));
        assertEquals("12", data.getValue().get("branchId"));
        verify(pushNotificationService, never()).send(anyString(), anyString(), anyString());
        verify(pushNotificationService, never()).send(anyString(), anyString(), anyString(), any());
    }

    @Test
    void skipsStaffWithoutToken() {
        when(branchRepository.findByIdWithPartner(12L)).thenReturn(Optional.of(branch()));
        when(staffRepository.findArrivalRecipients(12L, 9L)).thenReturn(List.of(staff(100000013L)));
        when(deviceTokenRepository.findByUserId(100000013L)).thenReturn(null);

        service.sendNewBooking(arrival());

        verifyNoInteractions(pushNotificationService);
    }

    @Test
    void missingArrivalDoesNothing() {
        service.sendNewBooking(StaffBookingArrival.builder().branchId(12L).build());
        verifyNoInteractions(staffRepository, branchRepository, deviceTokenRepository, pushNotificationService);
    }

    @Test
    void bodyFallsBackWhenFieldsAreBlank() {
        assertEquals("Yeni rezervasiya gəldi.", StaffBookingPushService.bodyOf(
                StaffBookingArrival.builder().bookingId(1L).branchId(2L).build()));
    }

    private static StaffBookingArrival arrival() {
        return StaffBookingArrival.builder()
                .bookingId(782L)
                .branchId(12L)
                .branchName("Bosch Avtoservis Xırdalan")
                .ref("CC-397480")
                .day("28.12.2026")
                .start("11:00")
                .build();
    }

    private static Branch branch() {
        Partner partner = Partner.builder().id(9L).name("Bosch").active(true).build();
        return Branch.builder().id(12L).name("Bosch Avtoservis Xırdalan").partner(partner).active(true).build();
    }

    private static BookingStaff staff(Long userId) {
        return BookingStaff.builder()
                .userId(userId)
                .partner(Partner.builder().id(9L).active(true).build())
                .branch(Branch.builder().id(12L).active(true).build())
                .role(BookingStaffRole.BRANCH_ADMIN.name())
                .status(BookingStaffStatus.ACTIVE.name())
                .manuallyDisabled(false)
                .phoneNumber("+994500000000")
                .build();
    }

    private static DeviceToken token(Long userId, String value) {
        return DeviceToken.builder()
                .userId(userId)
                .deviceToken(value)
                .platform("ios")
                .build();
    }
}
