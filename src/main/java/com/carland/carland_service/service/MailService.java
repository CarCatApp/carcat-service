package com.carland.carland_service.service;

/**
 * tr: E-posta gönderim işlemlerinin servis sözleşmesidir.
 * en: Service contract for e-mail sending operations.
 */
public interface MailService {

    /** Staff invite / OTP — plaintext in body, never log the secret. */
    void sendPlainMail(String toEmail, String subject, String htmlContent);

    /**
     * tr: Düz məktub. Fayl varsa Brevo əlavəsi kimi gedir. Fayl yoxdursa əlavə yoxdur.
     * en: Plain letter. When a file is present it goes as a Brevo attachment. No file means no attachment.
     */
    void sendPlainMail(String toEmail, String subject, String htmlContent, String attachmentName, byte[] attachment);
}
