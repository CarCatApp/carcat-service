package com.carland.carland_service.service;

import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.entity.PanelAccountOtp;
import com.carland.carland_service.repository.PanelAccountOtpRepository;
import com.carland.carland_service.repository.PanelAccountRepository;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.PanelAccounts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * tr: Admin panel e-posta girişi, şifre sıfırlama ve şifre değiştirme. Redis yok.
 * en: Admin-panel email login, password reset, and password change. No Redis.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PanelAccountService {

    private final PanelAccountRepository accounts;
    private final PanelAccountOtpRepository otps;
    private final AdminAccessService adminAccessService;
    private final MailService mailService;
    private final Argon2PasswordEncoder passwords = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final SecureRandom random = new SecureRandom();

    public String loginToken(String rawEmail, String password) {
        String email = normalizeEmail(rawEmail);
        if (email == null || password == null || password.isBlank()) {
            return null;
        }
        PanelAccount row = accounts.findByEmailIgnoreCase(email).orElse(null);
        if (row == null
                || !PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus())
                || row.getPasswordHash() == null
                || !passwordMatches(password, row.getPasswordHash())) {
            log.info("Panel login rejected");
            return null;
        }
        log.info("Panel login ok email={}", email);
        return adminAccessService.issueToken(row);
    }

    public PanelAccount helperAccount() {
        return accounts.findFirstByRoleAndStatusOrderByIdAsc(
                PanelAccounts.ROLE_HELPER, PanelAccounts.STATUS_ACTIVE).orElse(null);
    }

    public PanelAccount activeAccount(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        if (email == null) {
            return null;
        }
        return accounts.findByEmailIgnoreCase(email)
                .filter(row -> PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus()))
                .orElse(null);
    }

    /**
     * tr: Hesap yoksa da aynı sessiz dönüş. Düz kod loglanmaz.
     * en: Same quiet return when the account is missing. The plain code is not logged.
     */
    @Transactional
    public void requestReset(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        if (email == null) {
            return;
        }
        PanelAccount row = accounts.findByEmailIgnoreCase(email).orElse(null);
        if (row == null || !PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus())) {
            return;
        }
        expirePending(email);
        String code = String.format("%06d", random.nextInt(1_000_000));
        otps.save(PanelAccountOtp.builder()
                .email(email)
                .codeHash(passwords.encode(code))
                .status(PanelAccounts.OTP_PENDING)
                .verifyFailCount(0)
                .createdAt(LocalDateTime.now())
                .build());
        try {
            mailService.sendPlainMail(email, "CarCat admin kodu",
                    "<p>CarCat admin kodunuz: <b>" + code + "</b></p>");
        } catch (RuntimeException ex) {
            log.warn("Panel reset mail failed email={}", email);
        }
    }

    @Transactional
    public boolean verifyReset(String rawEmail, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();
        if (email == null || !code.matches("\\d{6}")) {
            return false;
        }
        PanelAccountOtp otp = otps.findTopByEmailIgnoreCaseAndStatusOrderByCreatedAtDesc(
                email, PanelAccounts.OTP_PENDING).orElse(null);
        if (otp == null || otp.getCreatedAt() == null
                || otp.getCreatedAt().plusMinutes(PanelAccounts.OTP_MINUTES).isBefore(LocalDateTime.now())) {
            if (otp != null) {
                otp.setStatus(PanelAccounts.OTP_EXPIRED);
                otps.save(otp);
            }
            return false;
        }
        if (!passwordMatches(code, otp.getCodeHash())) {
            otp.setVerifyFailCount(otp.getVerifyFailCount() + 1);
            if (otp.getVerifyFailCount() >= PanelAccounts.OTP_MAX_ATTEMPTS) {
                otp.setStatus(PanelAccounts.OTP_EXPIRED);
            }
            otps.save(otp);
            return false;
        }
        otp.setStatus(PanelAccounts.OTP_USED);
        otps.save(otp);
        return accounts.findByEmailIgnoreCase(email)
                .filter(row -> PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus()))
                .isPresent();
    }

    @Transactional
    public boolean resetPassword(String rawEmail, String newPassword) {
        String email = normalizeEmail(rawEmail);
        if (email == null || !passwordLongEnough(newPassword)) {
            return false;
        }
        PanelAccount row = accounts.findByEmailIgnoreCase(email).orElse(null);
        if (row == null || !PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus())) {
            return false;
        }
        row.setPasswordHash(passwords.encode(newPassword));
        accounts.save(row);
        expirePending(email);
        log.info("Panel password reset email={}", email);
        return true;
    }

    @Transactional
    public boolean changePassword(String rawEmail, String currentPassword, String newPassword) {
        String email = normalizeEmail(rawEmail);
        if (email == null || currentPassword == null || !passwordLongEnough(newPassword)) {
            return false;
        }
        PanelAccount row = accounts.findByEmailIgnoreCase(email).orElse(null);
        if (row == null
                || !PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus())
                || !passwordMatches(currentPassword, row.getPasswordHash())) {
            return false;
        }
        row.setPasswordHash(passwords.encode(newPassword));
        accounts.save(row);
        log.info("Panel password changed email={}", email);
        return true;
    }

    public static String normalizeEmail(String raw) {
        if (raw == null) {
            return null;
        }
        String email = raw.trim().toLowerCase(Locale.ROOT);
        int at = email.indexOf('@');
        if (at < 1 || at != email.lastIndexOf('@') || at == email.length() - 1 || !email.contains(".")) {
            return null;
        }
        return email;
    }

    public static boolean passwordLongEnough(String password) {
        return password != null && password.length() >= PanelAccounts.MIN_PASSWORD;
    }

    private void expirePending(String email) {
        for (PanelAccountOtp otp : otps.findByEmailIgnoreCaseAndStatus(email, PanelAccounts.OTP_PENDING)) {
            otp.setStatus(PanelAccounts.OTP_EXPIRED);
            otps.save(otp);
        }
    }

    private boolean passwordMatches(String raw, String hash) {
        try {
            return hash != null && passwords.matches(raw, hash);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
