package com.carland.carland_service.test_sima_idda.service;

import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.SimaKycRecord;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.SimaKycRecordRepository;
import com.carland.carland_service.test_sima_idda.SimaKycErrorCatalog;
import com.carland.carland_service.test_sima_idda.SimaPiiMask;
import com.carland.carland_service.test_sima_idda.SimaVerificationGate;
import com.carland.carland_service.test_sima_idda.config.SimaIddaProperties;
import com.carland.carland_service.test_sima_idda.dto.request.SimaCitizenVerifyRequest;
import com.carland.carland_service.test_sima_idda.dto.response.SimaVerifyOutcome;
import com.carland.carland_service.test_sima_idda.dto.response.SimaVerifyResponse;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaApiEnvelope;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaCitizenFeignBody;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaErrorBody;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaForeignFeignBody;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaIdentityResult;
import com.carland.carland_service.test_sima_idda.dto.sima.SimaPassportFeignBody;
import com.carland.carland_service.test_sima_idda.feign.SimaFeign;
import com.carland.carland_service.test_sima_idda.hmac.SimaHmacSigner;
import com.carland.carland_service.util.GenderNormalizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * SIMA KYC: citizen/foreign/passport persist every attempt; profile is updated only when verified.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SimaKycService {

    private static final List<String> ATTEMPT_CHANNELS = SimaAttemptLimitService.ATTEMPT_CHANNELS;

    private final SimaFeign simaFeign;
    private final CustomerRepository customerRepository;
    private final SimaKycRecordRepository simaKycRecordRepository;
    private final ObjectMapper objectMapper;
    private final SimaHmacSigner simaHmacSigner;
    private final SimaIddaProperties simaIddaProperties;
    private final SimaAttemptLimitService simaAttemptLimitService;
    private final SimaUnreachableMailService simaUnreachableMailService;

    public SimaApiEnvelope testIdentityVerify(
            String pin,
            String documentNumber,
            String birthDate,
            MultipartFile photo
    ) {
        return callCitizen(pin, documentNumber, birthDate, photo).envelope;
    }

    @Transactional
    public SimaVerifyOutcome verifyCitizen(
            String userIdHeader,
            String pin,
            String documentNumber,
            String birthDate,
            MultipartFile photo,
            String acceptLanguage
    ) {
        Customer customer = requireCustomer(userIdHeader);
        SimaVerifyOutcome blocked = preflight(customer, pin, acceptLanguage);
        if (blocked != null) {
            return blocked;
        }
        SimaCall call = callCitizen(pin, documentNumber, birthDate, photo);
        return finishAttempt(customer, call, "CITIZEN", acceptLanguage, pin, documentNumber, birthDate, null);
    }

    @Transactional
    public SimaVerifyOutcome verifyPassport(
            String userIdHeader,
            String pin,
            String documentNumber,
            MultipartFile photo,
            String acceptLanguage
    ) {
        Customer customer = requireCustomer(userIdHeader);
        SimaVerifyOutcome blocked = preflight(customer, pin, acceptLanguage);
        if (blocked != null) {
            return blocked;
        }
        SimaCall call = callPassport(pin, documentNumber, photo);
        return finishAttempt(customer, call, "PASSPORT", acceptLanguage, pin, documentNumber, null, null);
    }

    @Transactional
    public SimaVerifyOutcome verifyForeign(
            String userIdHeader,
            String pin,
            String documentType,
            MultipartFile photo,
            String acceptLanguage
    ) {
        Customer customer = requireCustomer(userIdHeader);
        validateForeignDocumentType(documentType);
        SimaVerifyOutcome blocked = preflight(customer, pin, acceptLanguage);
        if (blocked != null) {
            return blocked;
        }
        SimaCall call = callForeign(pin, documentType, photo);
        return finishAttempt(customer, call, "FOREIGN", acceptLanguage, pin, null, null, documentType);
    }

    private SimaVerifyOutcome preflight(Customer customer, String pin, String acceptLanguage) {
        if (Boolean.TRUE.equals(customer.getSimaVerified())) {
            return SimaVerifyOutcome.builder()
                    .httpStatus(HttpStatus.OK.value())
                    .body(SimaVerifyResponse.builder()
                            .verified(true)
                            .pin(customer.getPin())
                            .name(customer.getName())
                            .surname(customer.getSurname())
                            .code("SIMA_ALREADY_VERIFIED")
                            .message(MessagesLangValues.SIMA_ALREADY_VERIFIED.getMessageByLang(acceptLanguage))
                            .build())
                    .build();
        }
        SimaVerifyOutcome limited = checkAttemptLimits(customer, acceptLanguage);
        if (limited != null) {
            return limited;
        }
        if (pinTakenByOther(pin, customer.getUserId())) {
            persistPinTaken(customer, pin, "PRECHECK");
            return pinTakenOutcome(pin, acceptLanguage);
        }
        return null;
    }

    private SimaVerifyOutcome checkAttemptLimits(Customer customer, String acceptLanguage) {
        int totalLimit = simaAttemptLimitService.totalLimit();
        long total = simaAttemptLimitService.countTotal(customer);
        if (total >= totalLimit) {
            log.warn("SIMA KYC total limit exceeded userId={} attempts={} limit={}",
                    customer.getUserId(), total, totalLimit);
            return limitBlocked("SIMA_TOTAL_LIMIT",
                    SimaKycErrorCatalog.totalLimit(totalLimit, acceptLanguage));
        }
        int dailyLimit = simaAttemptLimitService.dailyLimit();
        long failsToday = simaAttemptLimitService.countDailyFails(customer);
        if (failsToday >= dailyLimit) {
            log.warn("SIMA KYC daily limit exceeded userId={} failCountToday={} limit={}",
                    customer.getUserId(), failsToday, dailyLimit);
            return limitBlocked("SIMA_DAILY_LIMIT",
                    SimaKycErrorCatalog.dailyLimit(dailyLimit, acceptLanguage));
        }
        return null;
    }

    private static SimaVerifyOutcome limitBlocked(String code, String message) {
        return SimaVerifyOutcome.builder()
                .httpStatus(HttpStatus.TOO_MANY_REQUESTS.value())
                .body(SimaVerifyResponse.builder()
                        .verified(false)
                        .code(code)
                        .message(message)
                        .build())
                .build();
    }

    private SimaVerifyOutcome finishAttempt(
            Customer customer,
            SimaCall call,
            String channel,
            String acceptLanguage,
            String requestPin,
            String requestDocumentNumber,
            String requestBirthDate,
            String requestDocumentType
    ) {
        if (call.unreachable) {
            return finishUnreachable(customer, call, channel, acceptLanguage,
                    requestPin, requestDocumentNumber, requestDocumentType);
        }
        SimaApiEnvelope envelope = call.envelope;
        SimaIdentityResult result = envelope != null ? envelope.getResult() : null;
        SimaErrorBody error = envelope != null ? envelope.getError() : null;
        Integer simaCode = error != null ? error.getErrorCode() : null;
        String simaMessage = error != null ? error.getErrorMessage() : null;
        String transactionId = firstNonBlank(
                result != null ? result.getTransactionId() : null,
                error != null ? error.getTransactionId() : null
        );
        boolean verified = SimaVerificationGate.attemptVerified(envelope);
        long attemptNo = simaKycRecordRepository.countByCustomerAndChannelIn(customer, ATTEMPT_CHANNELS) + 1;

        String outcome;
        int httpStatus;
        boolean applyProfile = false;
        String appCode;
        String appMessage;
        Integer userSimaCode = simaCode;

        if (envelope == null) {
            outcome = "SIMA_EMPTY";
            httpStatus = call.httpStatus > 0 ? call.httpStatus : 502;
            appCode = "SIMA_EMPTY";
            userSimaCode = 70000;
            appMessage = SimaKycErrorCatalog.message(70000, acceptLanguage);
        } else if (!Boolean.TRUE.equals(envelope.getIsSuccess()) || result == null) {
            outcome = "SIMA_ERROR";
            httpStatus = resolveSimaHttp(error, call.httpStatus);
            appCode = simaCode != null ? "SIMA_" + simaCode : "SIMA_FAIL";
            appMessage = SimaKycErrorCatalog.message(simaCode, acceptLanguage);
        } else if (!verified) {
            outcome = "SCORE_GATE";
            httpStatus = HttpStatus.OK.value();
            appCode = "SIMA_SCORE_GATE";
            userSimaCode = SimaKycErrorCatalog.scoreGateCode(result.getLivenessScore(), result.getSimilarityScore());
            appMessage = SimaKycErrorCatalog.message(userSimaCode, acceptLanguage);
        } else if (pinTakenByOther(result.getPin(), customer.getUserId())) {
            outcome = "PIN_TAKEN";
            httpStatus = HttpStatus.CONFLICT.value();
            appCode = "PIN_ALREADY_EXISTS";
            appMessage = MessagesLangValues.PIN_ALREADY_EXISTS.getMessageByLang(acceptLanguage);
        } else {
            outcome = "VERIFIED";
            httpStatus = HttpStatus.OK.value();
            applyProfile = true;
            appCode = "OK";
            appMessage = "Verified";
        }

        persistRecord(customer, channel, call.idempotencyKey, envelope, result, error,
                call.httpStatus, verified && applyProfile, applyProfile, outcome,
                requestPin, requestDocumentNumber, requestDocumentType);

        if (applyProfile) {
            applyVerifiedProfile(customer, result);
        }

        if (applyProfile) {
            log.info("SIMA KYC ok userId={} attempt={} pin={} transactionId={}",
                    customer.getUserId(), attemptNo, SimaPiiMask.fin(result.getPin()), transactionId);
        } else {
            log.warn("SIMA KYC fail userId={} attempt={} code={} outcome={} pin={} documentNumber={} birthDate={}",
                    customer.getUserId(),
                    attemptNo,
                    appCode,
                    outcome,
                    SimaPiiMask.fin(requestPin),
                    SimaPiiMask.documentNumber(requestDocumentNumber),
                    SimaPiiMask.birthDate(requestBirthDate));
        }

        return SimaVerifyOutcome.builder()
                .httpStatus(httpStatus)
                .body(SimaVerifyResponse.builder()
                        .verified(applyProfile)
                        .pin(result != null ? result.getPin() : null)
                        .name(result != null ? result.getName() : null)
                        .surname(result != null ? result.getSurname() : null)
                        .livenessScore(result != null ? result.getLivenessScore() : null)
                        .similarityScore(result != null ? result.getSimilarityScore() : null)
                        .transactionId(transactionId)
                        .code(appCode)
                        .message(appMessage)
                        .simaResponseCode(userSimaCode)
                        .simaMessage(simaMessage)
                        .simaErrorCode(userSimaCode)
                        .build())
                .build();
    }

    private void applyVerifiedProfile(Customer customer, SimaIdentityResult result) {
        if (result.getName() != null) {
            customer.setName(result.getName());
        }
        if (result.getSurname() != null) {
            customer.setSurname(result.getSurname());
        }
        if (result.getPin() != null && !result.getPin().isBlank()) {
            customer.setPin(result.getPin().trim().toUpperCase());
        }
        if (result.getGender() != null && !result.getGender().isBlank()) {
            customer.setGender(GenderNormalizer.normalize(result.getGender()));
        }
        customer.setSimaVerified(true);
        customerRepository.save(customer);
        log.info("SIMA verified userId={} pin={} transactionId={}",
                customer.getUserId(), SimaPiiMask.fin(result.getPin()), result.getTransactionId());
    }

    /**
     * tr: SIMA TCP/HTTP cevabı yok. 503 ve az/en/ru SIMA_UNAVAILABLE. Hak sayılmaz.
     *     Satır yazılır, commit sonrası aynı IDDA adreslerine mektup gider.
     * en: SIMA sent no TCP/HTTP answer. 503 and SIMA_UNAVAILABLE in az/en/ru. It does not count.
     *     The row is stored, and after commit the IDDA address list is mailed.
     */
    private SimaVerifyOutcome finishUnreachable(
            Customer customer,
            SimaCall call,
            String channel,
            String acceptLanguage,
            String requestPin,
            String requestDocumentNumber,
            String requestDocumentType
    ) {
        String message = MessagesLangValues.SIMA_UNAVAILABLE.getMessageByLang(acceptLanguage);
        boolean saved = persistRecord(customer, channel, call.idempotencyKey, call.envelope, null,
                call.envelope != null ? call.envelope.getError() : null,
                0, false, false, SimaAttemptLimitService.OUTCOME_UNREACHABLE,
                requestPin, requestDocumentNumber, requestDocumentType);
        if (saved) {
            mailUnreachableAfterCommit(customer.getUserId(), channel, nowLocal());
        }
        log.warn("SIMA unreachable userId={} channel={}", customer.getUserId(), channel);
        return SimaVerifyOutcome.builder()
                .httpStatus(HttpStatus.SERVICE_UNAVAILABLE.value())
                .body(SimaVerifyResponse.builder()
                        .verified(false)
                        .code("SIMA_UNAVAILABLE")
                        .message(message)
                        .build())
                .build();
    }

    private void mailUnreachableAfterCommit(Long userId, String channel, LocalDateTime createdAt) {
        Runnable send = () -> simaUnreachableMailService.send(userId, channel, createdAt);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private boolean persistRecord(
            Customer customer,
            String channel,
            String idempotencyKey,
            SimaApiEnvelope envelope,
            SimaIdentityResult result,
            SimaErrorBody error,
            int simaHttpStatus,
            boolean verified,
            boolean applied,
            String outcome,
            String requestPin,
            String requestDocumentNumber,
            String requestDocumentType
    ) {
        if (simaKycRecordRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            log.info("SIMA idempotency hit key={} — skip insert", idempotencyKey);
            return false;
        }
        SimaKycRecord.SimaKycRecordBuilder row = SimaKycRecord.builder()
                .customer(customer)
                .channel(channel)
                .verified(verified)
                .appliedToProfile(applied)
                .idempotencyKey(idempotencyKey)
                .simaHttpStatus(simaHttpStatus > 0 ? simaHttpStatus : null)
                .simaResponseCode(error != null ? error.getErrorCode() : null)
                .simaMessage(error != null ? error.getErrorMessage() : null)
                .outcome(outcome)
                .createdAt(nowLocal());
        if (result != null) {
            row.transactionId(result.getTransactionId())
                    .processTime(result.getProcessTime())
                    .pin(result.getPin())
                    .documentNumber(result.getDocumentNumber())
                    .name(result.getName())
                    .surname(result.getSurname())
                    .patronymic(result.getPatronymic())
                    .birthDate(result.getBirthDate())
                    .birthAddress(result.getBirthAddress())
                    .address(result.getAddress())
                    .nationality(result.getNationality())
                    .gender(result.getGender())
                    .expDate(result.getExpDate())
                    .documentType(result.getDocumentType())
                    .issuingCountry(result.getIssuingCountry())
                    .livenessScore(result.getLivenessScore())
                    .livenessStatus(result.getLivenessStatus())
                    .livenessFailureReason(result.getLivenessFailureReason())
                    .similarityScore(result.getSimilarityScore())
                    .similarityStatus(result.getSimilarityStatus());
        } else if (error != null) {
            row.transactionId(error.getTransactionId())
                    .processTime(error.getProcessTime());
        }
        if (result == null || result.getPin() == null || result.getPin().isBlank()) {
            if (requestPin != null && !requestPin.isBlank()) {
                row.pin(requestPin.trim().toUpperCase());
            }
        }
        if (result == null || result.getDocumentNumber() == null || result.getDocumentNumber().isBlank()) {
            if (requestDocumentNumber != null && !requestDocumentNumber.isBlank()) {
                row.documentNumber(requestDocumentNumber.trim());
            }
        }
        if (result == null || result.getDocumentType() == null || result.getDocumentType().isBlank()) {
            if (requestDocumentType != null && !requestDocumentType.isBlank()) {
                row.documentType(requestDocumentType.trim().toUpperCase());
            }
        }
        simaKycRecordRepository.save(row.build());
        return true;
    }

    private void persistPinTaken(Customer customer, String pin, String channel) {
        simaKycRecordRepository.save(SimaKycRecord.builder()
                .customer(customer)
                .channel(channel)
                .verified(false)
                .appliedToProfile(false)
                .idempotencyKey(UUID.randomUUID().toString())
                .pin(pin)
                .outcome("PIN_TAKEN")
                .createdAt(nowLocal())
                .build());
    }

    private SimaVerifyOutcome pinTakenOutcome(String pin, String acceptLanguage) {
        return SimaVerifyOutcome.builder()
                .httpStatus(HttpStatus.CONFLICT.value())
                .body(SimaVerifyResponse.builder()
                        .verified(false)
                        .pin(pin)
                        .code("PIN_ALREADY_EXISTS")
                        .message(MessagesLangValues.PIN_ALREADY_EXISTS.getMessageByLang(acceptLanguage))
                        .build())
                .build();
    }

    private boolean pinTakenByOther(String pin, Long userId) {
        if (pin == null || pin.isBlank() || userId == null) {
            return false;
        }
        return customerRepository.findAllByPinIgnoreCase(pin.trim()).stream()
                .anyMatch(owner -> owner.getUserId() != null
                        && !owner.getUserId().equals(userId)
                        && Boolean.TRUE.equals(owner.getSimaVerified()));
    }

    private SimaCall callCitizen(String pin, String documentNumber, String birthDate, MultipartFile photo) {
        SimaCitizenVerifyRequest request = SimaCitizenVerifyRequest.builder()
                .pin(pin)
                .documentNumber(blankToNull(documentNumber))
                .birthDate(blankToNull(birthDate))
                .livePhoto(toJpegBase64(photo))
                .build();
        validateCitizenXor(request);

        String idempotencyKey = UUID.randomUUID().toString();
        SimaCitizenFeignBody body = SimaCitizenFeignBody.builder()
                .pin(request.getPin())
                .documentNumber(request.getDocumentNumber())
                .birthDate(request.getBirthDate())
                .livePhoto(request.getLivePhoto())
                .idempotencyKey(idempotencyKey)
                .build();

        String minified = SimaHmacSigner.minify(body);
        String signature = simaHmacSigner.signBase64(minified);
        log.info("SIMA citizen verify idempotencyKey={} photoBytes={} bodyBytes={}",
                idempotencyKey, photo.getSize(), minified.length());
        try {
            SimaApiEnvelope envelope = simaFeign.verifyCitizen(
                    simaIddaProperties.getSimaIdentifier(),
                    simaIddaProperties.getSimaAuthScheme(),
                    signature,
                    simaIddaProperties.getSimaDeviceInfo(),
                    minified
            );
            return new SimaCall(envelope, idempotencyKey, 200, false);
        } catch (FeignException e) {
            return parseFeignError(e, idempotencyKey);
        }
    }

    private SimaCall callForeign(String pin, String documentType, MultipartFile photo) {
        String idempotencyKey = UUID.randomUUID().toString();
        SimaForeignFeignBody body = SimaForeignFeignBody.builder()
                .pin(pin)
                .livePhoto(toJpegBase64(photo))
                .documentType(documentType.trim().toUpperCase())
                .idempotencyKey(idempotencyKey)
                .build();
        String minified = SimaHmacSigner.minify(body);
        String signature = simaHmacSigner.signBase64(minified);
        log.info("SIMA foreign verify pin={} documentType={} idempotencyKey={}",
                SimaPiiMask.fin(pin), body.getDocumentType(), idempotencyKey);
        try {
            SimaApiEnvelope envelope = simaFeign.verifyForeign(
                    simaIddaProperties.getSimaIdentifier(),
                    simaIddaProperties.getSimaAuthScheme(),
                    signature,
                    simaIddaProperties.getSimaDeviceInfo(),
                    minified
            );
            return new SimaCall(envelope, idempotencyKey, 200, false);
        } catch (FeignException e) {
            return parseFeignError(e, idempotencyKey);
        }
    }

    private SimaCall callPassport(String pin, String documentNumber, MultipartFile photo) {
        String document = blankToNull(documentNumber);
        if (document == null) {
            throw new MissingFieldException("documentNumber required for passport");
        }
        String idempotencyKey = UUID.randomUUID().toString();
        SimaPassportFeignBody body = SimaPassportFeignBody.builder()
                .pin(pin)
                .documentNumber(document)
                .livePhoto(toJpegBase64(photo))
                .idempotencyKey(idempotencyKey)
                .build();
        String minified = SimaHmacSigner.minify(body);
        String signature = simaHmacSigner.signBase64(minified);
        log.info("SIMA passport verify pin={} idempotencyKey={} photoBytes={}",
                SimaPiiMask.fin(pin), idempotencyKey, photo.getSize());
        try {
            SimaApiEnvelope envelope = simaFeign.verifyPassport(
                    simaIddaProperties.getSimaIdentifier(),
                    simaIddaProperties.getSimaAuthScheme(),
                    signature,
                    simaIddaProperties.getSimaDeviceInfo(),
                    minified
            );
            return new SimaCall(envelope, idempotencyKey, 200, false);
        } catch (FeignException e) {
            return parseFeignError(e, idempotencyKey);
        }
    }

    private SimaCall parseFeignError(FeignException e, String idempotencyKey) {
        int rawStatus = e.status();
        String content = safeContent(e);
        boolean blank = content == null || content.isBlank();
        SimaApiEnvelope envelope = null;
        if (!blank) {
            try {
                envelope = objectMapper.readValue(content, SimaApiEnvelope.class);
            } catch (Exception parseEx) {
                log.warn("SIMA error body parse failed status={}", rawStatus);
            }
        }
        Integer errCode = envelope != null && envelope.getError() != null
                ? envelope.getError().getErrorCode()
                : null;
        boolean unreachable = errCode == null && (rawStatus <= 0 || (blank && rawStatus >= 500));
        int status = rawStatus > 0 ? rawStatus : 502;
        log.warn("SIMA Feign status={} errorCode={} unreachable={}", status, errCode, unreachable);
        if (envelope == null) {
            envelope = SimaApiEnvelope.builder()
                    .isSuccess(false)
                    .error(SimaErrorBody.builder()
                            .httpStatus(status)
                            .errorMessage(unreachable ? "connection failed" : e.getMessage())
                            .idempotencyKey(idempotencyKey)
                            .build())
                    .build();
        }
        return new SimaCall(envelope, idempotencyKey, status, unreachable);
    }

    private static String safeContent(FeignException e) {
        try {
            return e.contentUTF8();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static int resolveSimaHttp(SimaErrorBody error, int feignStatus) {
        if (error != null && error.getHttpStatus() != null && error.getHttpStatus() > 0) {
            return error.getHttpStatus();
        }
        if (feignStatus > 0) {
            return feignStatus;
        }
        return 400;
    }

    private LocalDateTime nowLocal() {
        return LocalDateTime.now(kycZone());
    }

    private ZoneId kycZone() {
        String zone = simaIddaProperties.getKycTimezone();
        return ZoneId.of(zone == null || zone.isBlank() ? "Asia/Baku" : zone);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b;
    }

    private String toJpegBase64(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            String name = photo == null ? "null" : photo.getOriginalFilename();
            long size = photo == null ? -1 : photo.getSize();
            String ct = photo == null ? "null" : photo.getContentType();
            throw new MissingFieldException(
                    "photo file required/empty (name=" + name + ", size=" + size + ", contentType=" + ct
                            + "). Postman: form-data key must be 'photo', type File.");
        }
        try {
            byte[] bytes = photo.getBytes();
            if (bytes.length > 1024 * 1024) {
                throw new MissingFieldException("photo must be <= 1MB (SIMA limit), got=" + bytes.length);
            }
            if (bytes.length < 2 || bytes[0] != (byte) 0xFF || bytes[1] != (byte) 0xD8) {
                throw new MissingFieldException("photo must be JPEG (SOI FF D8)");
            }
            return Base64.getEncoder().encodeToString(bytes);
        } catch (MissingFieldException e) {
            throw e;
        } catch (Exception e) {
            throw new MissingFieldException("Failed to read photo: " + e.getMessage());
        }
    }

    private Customer requireCustomer(String userIdHeader) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw new MissingFieldException("X-User-Id header required");
        }
        Customer customer = customerRepository.findByUserId(Long.valueOf(userIdHeader));
        if (customer == null) {
            throw new ResourceNotFoundException("Customer not found for userId=" + userIdHeader);
        }
        return customer;
    }

    private void validateCitizenXor(SimaCitizenVerifyRequest request) {
        boolean hasDoc = request.getDocumentNumber() != null && !request.getDocumentNumber().isBlank();
        boolean hasBirth = request.getBirthDate() != null && !request.getBirthDate().isBlank();
        if (hasDoc == hasBirth) {
            throw new MissingFieldException(
                    "Exactly one of documentNumber or birthDate must be filled (HTML XOR rule; SIMA 713/714)");
        }
    }

    private void validateForeignDocumentType(String documentType) {
        if (documentType == null || documentType.isBlank()) {
            throw new MissingFieldException("documentType required: TRC, PRC or ERP");
        }
        String normalized = documentType.trim().toUpperCase();
        if (!normalized.equals("TRC") && !normalized.equals("PRC") && !normalized.equals("ERP")) {
            throw new MissingFieldException("documentType must be one of: TRC, PRC, ERP");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record SimaCall(SimaApiEnvelope envelope, String idempotencyKey, int httpStatus, boolean unreachable) {
    }
}
