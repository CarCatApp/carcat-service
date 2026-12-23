package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.ChatAttachmentView;
import com.carland.carland_service.dto.booking.CustomerChatThread;
import com.carland.carland_service.dto.booking.ChatMessageView;
import com.carland.carland_service.dto.booking.ChatMessagesPage;
import com.carland.carland_service.dto.booking.ChatReadRequest;
import com.carland.carland_service.dto.booking.ChatSendRequest;
import com.carland.carland_service.dto.booking.ChatTypingRequest;
import com.carland.carland_service.dto.booking.StaffChatInboxResponse;
import com.carland.carland_service.dto.booking.TimeOfferOptions;
import com.carland.carland_service.dto.booking.TimeOfferRequest;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.security.BookingStaffRequestAuth;
import com.carland.carland_service.service.BookingChatService;
import com.carland.carland_service.service.BookingTimeOfferService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * tr: Owner + staff rezervasyon sohbeti (CRCT-286).
 * en: Owner + staff booking chat (CRCT-286).
 */
@RestController
@RequiredArgsConstructor
public class BookingChatController {

    private final BookingChatService bookingChatService;
    private final BookingTimeOfferService bookingTimeOfferService;
    private final BookingStaffRequestAuth bookingStaffRequestAuth;

    @GetMapping("/api/v1/booking/chats")
    public List<CustomerChatThread> ownerChats(@RequestHeader("X-User-Id") String userIdHeader) {
        return bookingChatService.ownerChats(parseUserId(userIdHeader));
    }

    @DeleteMapping("/api/v1/booking/chats/{branchId}")
    public ResponseEntity<Void> ownerHideChat(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId
    ) {
        bookingChatService.ownerHideChat(parseUserId(userIdHeader), branchId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/booking/bookings/{bookingId}/messages")
    public ChatMessagesPage ownerMessages(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit
    ) {
        return bookingChatService.ownerMessages(parseUserId(userIdHeader), bookingId, cursor, limit);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/messages")
    public ResponseEntity<ChatMessageView> ownerSend(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestBody(required = false) ChatSendRequest request
    ) {
        ChatMessageView view = bookingChatService.ownerSend(parseUserId(userIdHeader), bookingId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @DeleteMapping("/api/v1/booking/bookings/{bookingId}/messages/{messageId}")
    public ResponseEntity<Void> ownerDelete(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @PathVariable Long messageId
    ) {
        bookingChatService.ownerDelete(parseUserId(userIdHeader), bookingId, messageId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/read")
    public ResponseEntity<Void> ownerRead(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestBody(required = false) ChatReadRequest request
    ) {
        bookingChatService.ownerRead(parseUserId(userIdHeader), bookingId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/typing")
    public ResponseEntity<Void> ownerTyping(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestBody(required = false) ChatTypingRequest request
    ) {
        bookingChatService.ownerTyping(parseUserId(userIdHeader), bookingId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/v1/booking/bookings/{bookingId}/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> ownerUpload(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestPart("file") MultipartFile file,
            @RequestParam String kind,
            @RequestParam(required = false) String clientMessageId,
            @RequestParam(required = false) String fileName,
            @RequestParam(required = false) Integer width,
            @RequestParam(required = false) Integer height
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookingChatService.ownerUpload(
                        parseUserId(userIdHeader), bookingId, file, kind, clientMessageId, fileName, width, height));
    }

    @PostMapping(value = "/api/v1/booking/bookings/{bookingId}/audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> ownerAudio(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookingChatService.ownerAudio(parseUserId(userIdHeader), bookingId, file));
    }

    @GetMapping("/api/v1/booking/bookings/{bookingId}/uploads/{uploadId}/file")
    public ResponseEntity<byte[]> ownerDownload(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @PathVariable String uploadId,
            @RequestHeader(value = "Range", required = false) String rangeHeader
    ) {
        return bookingChatService.ownerDownload(parseUserId(userIdHeader), bookingId, uploadId, rangeHeader);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/time-proposals/{proposalId}/accept")
    public ChatMessageView ownerAcceptTime(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @PathVariable Long proposalId
    ) {
        return bookingTimeOfferService.accept(parseUserId(userIdHeader), bookingId, proposalId);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/time-proposals/{proposalId}/decline")
    public ChatMessageView ownerDeclineTime(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @PathVariable Long proposalId
    ) {
        return bookingTimeOfferService.decline(parseUserId(userIdHeader), bookingId, proposalId);
    }

    @GetMapping(value = "/api/v1/booking/bookings/{bookingId}/messages/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ownerLive(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            HttpServletResponse response
    ) {
        prepareSse(response);
        return bookingChatService.ownerLive(parseUserId(userIdHeader), bookingId);
    }

    @GetMapping("/api/v1/booking/staff/chat/inbox")
    public StaffChatInboxResponse staffChatInbox(
            HttpServletRequest request,
            @RequestParam(required = false) Long branchId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingChatService.staffChatInbox(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                branchId,
                acceptLanguage);
    }

    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/time-options")
    public TimeOfferOptions staffTimeOptions(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingTimeOfferService.options(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId,
                acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/time-proposals")
    public ResponseEntity<ChatMessageView> staffProposeTime(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestBody(required = false) TimeOfferRequest body,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        ChatMessageView view = bookingTimeOfferService.propose(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId,
                body,
                acceptLanguage);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/messages")
    public ChatMessagesPage staffMessages(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingChatService.staffMessages(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, cursor, limit, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/messages")
    public ResponseEntity<ChatMessageView> staffSend(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestBody(required = false) ChatSendRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        ChatMessageView view = bookingChatService.staffSend(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, requestBody, acceptLanguage);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @DeleteMapping("/api/v1/booking/staff/bookings/{bookingId}/messages/{messageId}")
    public ResponseEntity<Void> staffDelete(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @PathVariable Long messageId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffDelete(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, messageId, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/read")
    public ResponseEntity<Void> staffRead(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestBody(required = false) ChatReadRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffRead(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, requestBody, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/typing")
    public ResponseEntity<Void> staffTyping(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestBody(required = false) ChatTypingRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffTyping(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, requestBody, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(
            value = "/api/v1/booking/staff/bookings/{bookingId}/uploads",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> staffUpload(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestPart("file") MultipartFile file,
            @RequestParam String kind,
            @RequestParam(required = false) String clientMessageId,
            @RequestParam(required = false) String fileName,
            @RequestParam(required = false) Integer width,
            @RequestParam(required = false) Integer height,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookingChatService.staffUpload(
                        bookingStaffRequestAuth.userId(request),
                        bookingStaffRequestAuth.mustChangePassword(request),
                        bookingId, file, kind, clientMessageId, fileName, width, height, acceptLanguage));
    }

    @PostMapping(
            value = "/api/v1/booking/staff/bookings/{bookingId}/audio",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> staffAudio(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestPart("file") MultipartFile file,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookingChatService.staffAudio(
                        bookingStaffRequestAuth.userId(request),
                        bookingStaffRequestAuth.mustChangePassword(request),
                        bookingId, file, acceptLanguage));
    }

    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/uploads/{uploadId}/file")
    public ResponseEntity<byte[]> staffDownload(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @PathVariable String uploadId,
            @RequestHeader(value = "Range", required = false) String rangeHeader,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingChatService.staffDownload(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, uploadId, rangeHeader, acceptLanguage);
    }

    @GetMapping(
            value = "/api/v1/booking/staff/bookings/{bookingId}/messages/live",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter staffLive(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            HttpServletResponse response
    ) {
        prepareSse(response);
        return bookingChatService.staffLive(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, acceptLanguage);
    }

    @GetMapping("/api/v1/booking/branches/{branchId}/direct/messages")
    public ChatMessagesPage ownerDirectMessages(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit
    ) {
        return bookingChatService.ownerDirectMessages(parseUserId(userIdHeader), branchId, cursor, limit);
    }

    @PostMapping("/api/v1/booking/branches/{branchId}/direct/messages")
    public ResponseEntity<ChatMessageView> ownerDirectSend(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestBody(required = false) ChatSendRequest request
    ) {
        ChatMessageView view = bookingChatService.ownerDirectSend(parseUserId(userIdHeader), branchId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @DeleteMapping("/api/v1/booking/branches/{branchId}/direct/messages/{messageId}")
    public ResponseEntity<Void> ownerDirectDelete(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @PathVariable Long messageId
    ) {
        bookingChatService.ownerDirectDelete(parseUserId(userIdHeader), branchId, messageId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/branches/{branchId}/direct/read")
    public ResponseEntity<Void> ownerDirectRead(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestBody(required = false) ChatReadRequest request
    ) {
        bookingChatService.ownerDirectRead(parseUserId(userIdHeader), branchId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/branches/{branchId}/direct/typing")
    public ResponseEntity<Void> ownerDirectTyping(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestBody(required = false) ChatTypingRequest request
    ) {
        bookingChatService.ownerDirectTyping(parseUserId(userIdHeader), branchId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/v1/booking/branches/{branchId}/direct/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> ownerDirectUpload(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestPart("file") MultipartFile file,
            @RequestParam String kind,
            @RequestParam(required = false) String clientMessageId,
            @RequestParam(required = false) String fileName,
            @RequestParam(required = false) Integer width,
            @RequestParam(required = false) Integer height
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingChatService.ownerDirectUpload(
                parseUserId(userIdHeader), branchId, file, kind, clientMessageId, fileName, width, height));
    }

    @PostMapping(value = "/api/v1/booking/branches/{branchId}/direct/audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> ownerDirectAudio(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookingChatService.ownerDirectAudio(parseUserId(userIdHeader), branchId, file));
    }

    @GetMapping("/api/v1/booking/branches/{branchId}/direct/uploads/{uploadId}/file")
    public ResponseEntity<byte[]> ownerDirectDownload(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            @PathVariable String uploadId,
            @RequestHeader(value = "Range", required = false) String rangeHeader
    ) {
        return bookingChatService.ownerDirectDownload(parseUserId(userIdHeader), branchId, uploadId, rangeHeader);
    }

    @GetMapping(value = "/api/v1/booking/branches/{branchId}/direct/messages/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ownerDirectLive(
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable Long branchId,
            HttpServletResponse response
    ) {
        prepareSse(response);
        return bookingChatService.ownerDirectLive(parseUserId(userIdHeader), branchId);
    }

    @GetMapping("/api/v1/booking/staff/direct/{conversationId}/messages")
    public ChatMessagesPage staffDirectMessages(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingChatService.staffDirectMessages(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, cursor, limit, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/direct/{conversationId}/messages")
    public ResponseEntity<ChatMessageView> staffDirectSend(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestBody(required = false) ChatSendRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        ChatMessageView view = bookingChatService.staffDirectSend(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, requestBody, acceptLanguage);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @DeleteMapping("/api/v1/booking/staff/direct/{conversationId}/messages/{messageId}")
    public ResponseEntity<Void> staffDirectDelete(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @PathVariable Long messageId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffDirectDelete(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, messageId, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/staff/direct/{conversationId}/read")
    public ResponseEntity<Void> staffDirectRead(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestBody(required = false) ChatReadRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffDirectRead(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, requestBody, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/booking/staff/direct/{conversationId}/typing")
    public ResponseEntity<Void> staffDirectTyping(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestBody(required = false) ChatTypingRequest requestBody,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingChatService.staffDirectTyping(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, requestBody, acceptLanguage);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/v1/booking/staff/direct/{conversationId}/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> staffDirectUpload(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestPart("file") MultipartFile file,
            @RequestParam String kind,
            @RequestParam(required = false) String clientMessageId,
            @RequestParam(required = false) String fileName,
            @RequestParam(required = false) Integer width,
            @RequestParam(required = false) Integer height,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingChatService.staffDirectUpload(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, file, kind, clientMessageId, fileName, width, height, acceptLanguage));
    }

    @PostMapping(value = "/api/v1/booking/staff/direct/{conversationId}/audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatAttachmentView> staffDirectAudio(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestPart("file") MultipartFile file,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingChatService.staffDirectAudio(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, file, acceptLanguage));
    }

    @GetMapping("/api/v1/booking/staff/direct/{conversationId}/uploads/{uploadId}/file")
    public ResponseEntity<byte[]> staffDirectDownload(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @PathVariable String uploadId,
            @RequestHeader(value = "Range", required = false) String rangeHeader,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingChatService.staffDirectDownload(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, uploadId, rangeHeader, acceptLanguage);
    }

    @GetMapping(value = "/api/v1/booking/staff/direct/{conversationId}/messages/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter staffDirectLive(
            HttpServletRequest request,
            @PathVariable Long conversationId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            HttpServletResponse response
    ) {
        prepareSse(response);
        return bookingChatService.staffDirectLive(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                conversationId, acceptLanguage);
    }

    private static void prepareSse(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Content-Encoding", "identity");
    }

    private static Long parseUserId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw MissingFieldException.required("X-User-Id");
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            throw MissingFieldException.required("X-User-Id");
        }
    }
}
