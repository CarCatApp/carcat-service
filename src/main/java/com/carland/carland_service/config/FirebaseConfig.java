package com.carland.carland_service.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * tr: Firebase Admin SDK'yı uygulama açılışında başlatır. Müşteri push'u {@code /app/firebase.json}
 *     ({@code carcat-74ef5}), staff push'u {@code /app/firebase-partner.json} ({@code carcat-partner}).
 *     Partner dosyası yoksa müşteri push'u çalışmaya devam eder; staff FCM atlanır.
 * en: Initializes the Firebase Admin SDK at startup. Customer push uses {@code /app/firebase.json}
 *     ({@code carcat-74ef5}); staff push uses {@code /app/firebase-partner.json} ({@code carcat-partner}).
 *     A missing partner file leaves customer push running and skips staff FCM.
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    public static final String PARTNER_APP = "partner";
    public static final String PARTNER_PROJECT_ID = "carcat-partner";
    static final String CUSTOMER_CREDENTIALS = "/app/firebase.json";
    static final String PARTNER_CREDENTIALS = "/app/firebase-partner.json";

    private final ObjectMapper objectMapper;

    public FirebaseConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * tr: Uygulama ayağa kalkarken Firebase'i bir kez initialize eder; zaten başlatılmışsa tekrar başlatmaz.
     * en: Initializes Firebase once during application startup; skips when already initialized.
     */
    @PostConstruct
    public void initialize() throws IOException {
        if (FirebaseApp.getApps().isEmpty()) {
            FileSystemResource resource = new FileSystemResource(CUSTOMER_CREDENTIALS);
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(resource.getInputStream()))
                    .build();
            FirebaseApp.initializeApp(options);
            System.out.println("Firebase initialized successfully!");
        }
        initializePartner();
    }

    public static boolean partnerReady() {
        for (FirebaseApp app : FirebaseApp.getApps()) {
            if (PARTNER_APP.equals(app.getName())) {
                return true;
            }
        }
        return false;
    }

    private void initializePartner() {
        if (partnerReady()) {
            return;
        }
        FileSystemResource resource = new FileSystemResource(PARTNER_CREDENTIALS);
        if (!resource.exists()) {
            log.error("Partner Firebase credentials missing path={}", PARTNER_CREDENTIALS);
            return;
        }
        try (InputStream in = resource.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            String projectId = projectIdOf(bytes);
            if (!PARTNER_PROJECT_ID.equals(projectId)) {
                log.error("Partner Firebase project_id mismatch expected={} actual={}",
                        PARTNER_PROJECT_ID, projectId);
                return;
            }
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(new ByteArrayInputStream(bytes)))
                    .setProjectId(PARTNER_PROJECT_ID)
                    .build();
            FirebaseApp.initializeApp(options, PARTNER_APP);
            log.info("Partner Firebase initialized project_id={}", PARTNER_PROJECT_ID);
        } catch (Exception ex) {
            log.error("Partner Firebase initialization failed", ex);
        }
    }

    private String projectIdOf(byte[] bytes) throws IOException {
        JsonNode root = objectMapper.readTree(bytes);
        JsonNode projectId = root == null ? null : root.get("project_id");
        return projectId == null || projectId.isNull() ? "" : projectId.asText("");
    }
}
