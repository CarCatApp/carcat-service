package com.carland.carland_service.service;

import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.entity.PanelAccountOtp;
import com.carland.carland_service.repository.PanelAccountOtpRepository;
import com.carland.carland_service.repository.PanelAccountRepository;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.PanelAccounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PanelAccountServiceTest {

    private final Argon2PasswordEncoder passwords = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    @Mock
    private PanelAccountRepository accounts;
    @Mock
    private PanelAccountOtpRepository otps;
    @Mock
    private AdminAccessService adminAccessService;
    @Mock
    private MailService mailService;

    private PanelAccountService service;

    @BeforeEach
    void setUp() {
        service = new PanelAccountService(accounts, otps, adminAccessService, mailService);
    }

    @Test
    void loginUsesEmailPasswordAndIssuesToken() {
        PanelAccount row = account("Admin@Example.com", "secret-pass");
        when(accounts.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(row));
        when(adminAccessService.issueToken(row)).thenReturn("jwt");

        assertEquals("jwt", service.loginToken("Admin@Example.com", "secret-pass"));
        assertNull(service.loginToken("admin@example.com", "wrong-pass"));
        assertNull(service.loginToken("+994500000000", "secret-pass"));
    }

    @Test
    void unknownForgotDoesNotMail() {
        when(accounts.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        service.requestReset("missing@example.com");
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
        verify(otps, never()).save(any());
    }

    @Test
    void resetNeedsAFreshCodeAndLongPassword() {
        PanelAccount row = account("admin@example.com", "old-password");
        when(accounts.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(row));
        when(otps.findByEmailIgnoreCaseAndStatus("admin@example.com", PanelAccounts.OTP_PENDING))
                .thenReturn(List.of());

        service.requestReset("admin@example.com");
        ArgumentCaptor<PanelAccountOtp> savedOtp = ArgumentCaptor.forClass(PanelAccountOtp.class);
        verify(otps).save(savedOtp.capture());
        verify(mailService).sendPlainMail(eq("admin@example.com"), anyString(), anyString());
        assertNotEquals("000000", savedOtp.getValue().getCodeHash());

        PanelAccountOtp pending = PanelAccountOtp.builder()
                .email("admin@example.com")
                .codeHash(passwords.encode("123456"))
                .status(PanelAccounts.OTP_PENDING)
                .verifyFailCount(0)
                .createdAt(LocalDateTime.now())
                .build();
        when(otps.findTopByEmailIgnoreCaseAndStatusOrderByCreatedAtDesc(
                "admin@example.com", PanelAccounts.OTP_PENDING)).thenReturn(Optional.of(pending));
        assertTrue(service.verifyReset("admin@example.com", "123456"));

        assertFalse(service.resetPassword("admin@example.com", "short"));
        assertTrue(service.resetPassword("admin@example.com", "new-password"));
        assertTrue(passwords.matches("new-password", row.getPasswordHash()));
    }

    @Test
    void changePasswordChecksTheCurrentOne() {
        PanelAccount row = account("admin@example.com", "old-password");
        when(accounts.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(row));
        assertFalse(service.changePassword("admin@example.com", "wrong-pass", "new-password"));
        assertTrue(service.changePassword("admin@example.com", "old-password", "new-password"));
        assertTrue(passwords.matches("new-password", row.getPasswordHash()));
    }

    private PanelAccount account(String email, String password) {
        return PanelAccount.builder()
                .id(3L)
                .email(email.trim().toLowerCase())
                .passwordHash(passwords.encode(password))
                .role(PanelAccounts.ROLE_ADMIN)
                .status(PanelAccounts.STATUS_ACTIVE)
                .name("Admin")
                .createdAt(LocalDateTime.now())
                .build();
    }
}
