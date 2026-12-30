package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.ChatAttachmentView;
import com.carland.carland_service.dto.booking.ChatConversationView;
import com.carland.carland_service.dto.booking.ChatMessageView;
import com.carland.carland_service.dto.booking.ChatMessagesPage;
import com.carland.carland_service.dto.booking.ChatReadRequest;
import com.carland.carland_service.dto.booking.ChatReplyView;
import com.carland.carland_service.dto.booking.ChatSendRequest;
import com.carland.carland_service.dto.booking.ChatTimeProposalView;
import com.carland.carland_service.dto.booking.ChatTypingRequest;
import com.carland.carland_service.dto.booking.StaffChatBranchOption;
import com.carland.carland_service.dto.booking.StaffChatInboxResponse;
import com.carland.carland_service.dto.booking.StaffChatThreadView;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingChatUpload;
import com.carland.carland_service.entity.BookingMessage;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchDirectConversation;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingChatUploadRepository;
import com.carland.carland_service.repository.BookingMessageRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchDirectConversationRepository;
import com.carland.carland_service.repository.BranchRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * tr: Rezervasyon sohbeti — metin/medya + SSE + iletildi/görüldü/yazıyor (CRCT-286).
 * en: Booking chat — text/media + SSE + delivered/seen/typing (CRCT-286).
 */
@Service
public class BookingChatService {

    private static final int DEFAULT_LIMIT = 40;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_TEXT = 2000;
    private static final int QUOTE_TEXT = 140;
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp");
    private static final Set<String> FILE_EXT = Set.of("pdf", "doc", "docx", "xls", "xlsx", "txt");
    private static final Set<String> DELETABLE_KINDS = Set.of("text", "image", "file", "audio");
    private static final DateTimeFormatter UTC_MILLIS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC);

    private final BookingRepository bookingRepository;
    private final BookingMessageRepository messageRepository;
    private final BookingChatUploadRepository uploadRepository;
    private final BranchRepository branchRepository;
    private final BranchDirectConversationRepository conversationRepository;
    private final BookingStaffAccess bookingStaffAccess;
    private final BookingChatLiveService chatLiveService;
    private final StaffBookingLiveService staffBookingLiveService;
    private final BookingPushService bookingPushService;
    private final StaffChatBookingContextLoader chatBookingContextLoader;
    private final TransactionTemplate transactionTemplate;

    public BookingChatService(
            BookingRepository bookingRepository,
            BookingMessageRepository messageRepository,
            BookingChatUploadRepository uploadRepository,
            BranchRepository branchRepository,
            BranchDirectConversationRepository conversationRepository,
            BookingStaffAccess bookingStaffAccess,
            BookingChatLiveService chatLiveService,
            StaffBookingLiveService staffBookingLiveService,
            BookingPushService bookingPushService,
            StaffChatBookingContextLoader chatBookingContextLoader,
            PlatformTransactionManager transactionManager
    ) {
        this.bookingRepository = bookingRepository;
        this.messageRepository = messageRepository;
        this.uploadRepository = uploadRepository;
        this.branchRepository = branchRepository;
        this.conversationRepository = conversationRepository;
        this.bookingStaffAccess = bookingStaffAccess;
        this.chatLiveService = chatLiveService;
        this.staffBookingLiveService = staffBookingLiveService;
        this.bookingPushService = bookingPushService;
        this.chatBookingContextLoader = chatBookingContextLoader;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Value("${chat.audio.ffprobe:ffprobe}")
    String ffprobeCommand;

    @Value("${chat.audio.ffmpeg:ffmpeg}")
    String ffmpegCommand;

    @Transactional(readOnly = true)
    public ChatMessagesPage ownerMessages(Long customerUserId, String bookingKey, String cursor, Integer limit) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return pageOf(bookingScope(booking), cursor, limit);
    }

    @Transactional
    public ChatMessageView ownerSend(Long customerUserId, String bookingKey, ChatSendRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return send(bookingScope(booking), "customer", customerUserId, request);
    }

    @Transactional
    public void ownerDelete(Long customerUserId, String bookingKey, Long messageId) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        deleteOwn(bookingScope(booking), "customer", customerUserId, messageId);
    }

    /**
     * tr: Auth + delivered kısa TX; SseEmitter TX dışında — stream Hikari tutmaz.
     * en: Auth + delivered in a short TX; SseEmitter outside TX — stream does not hold Hikari.
     */
    public SseEmitter ownerLive(Long customerUserId, String bookingKey) {
        Long bookingId = transactionTemplate.execute(status -> {
            Booking booking = loadOwned(customerUserId, bookingKey);
            markPeerDelivered(bookingScope(booking), "customer");
            return booking.getId();
        });
        return chatLiveService.listen(bookingId, "customer");
    }

    @Transactional
    public void ownerRead(Long customerUserId, String bookingKey, ChatReadRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        markSeen(bookingScope(booking), "customer", request);
    }

    @Transactional(readOnly = true)
    public void ownerTyping(Long customerUserId, String bookingKey, ChatTypingRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        requireOpen(booking);
        boolean typing = request != null && Boolean.TRUE.equals(request.getIsTyping());
        chatLiveService.publishTyping(booking.getId(), String.valueOf(customerUserId), "customer", typing);
    }

    /**
     * tr: Partner sohbet kutusu. Şubede müşteri başına bir satır. Rezervasyon ve birbaşa mesaj aynı satırdadır.
     * en: Partner chat dock. One row per customer at the branch. Booking and direct messages share that row.
     */
    @Transactional
    public StaffChatInboxResponse staffChatInbox(
            Long userId, boolean mustChangePassword, Long branchId, String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        boolean head = BookingStaffRole.HEAD_ADMIN.name().equals(staff.getRole());
        boolean partnerAdmin = BookingStaffRole.PARTNER_ADMIN.name().equals(staff.getRole());
        List<StaffChatBranchOption> branches = List.of();
        if (head) {
            branches = branchRepository.findActiveWithActivePartner().stream()
                    .map(branch -> StaffChatBranchOption.builder()
                            .id(branch.getId())
                            .name(branch.getName())
                            .build())
                    .toList();
            if (branchId == null) {
                return StaffChatInboxResponse.builder()
                        .threads(List.of())
                        .directThreads(List.of())
                        .branches(branches)
                        .build();
            }
        } else if (partnerAdmin) {
            if (staff.getPartner() == null || staff.getPartner().getId() == null) {
                throw new ForbiddenException("branch required");
            }
            branches = branchRepository.findByPartnerIdOrderByIdAsc(staff.getPartner().getId()).stream()
                    .filter(branch -> !Boolean.FALSE.equals(branch.getActive()))
                    .map(branch -> StaffChatBranchOption.builder()
                            .id(branch.getId())
                            .name(branch.getName())
                            .build())
                    .toList();
            if (branchId == null) {
                return StaffChatInboxResponse.builder()
                        .threads(List.of())
                        .directThreads(List.of())
                        .branches(branches)
                        .build();
            }
        }
        Long resolved = resolveChatBranch(staff, branchId, acceptLanguage);
        List<StaffChatThreadView> threads = new ArrayList<>(messageRepository.summarizeCustomersForBranch(resolved).stream()
                .map(this::toCustomerThreadView)
                .sorted(this::compareThreads)
                .toList());
        for (StaffChatThreadView thread : threads) {
            if (thread.getConversationId() == null && thread.getCustomerUserId() != null) {
                thread.setConversationId(ensureConversation(thread.getCustomerUserId(), resolved).getId());
            }
            thread.setDirect(true);
        }
        chatBookingContextLoader.attach(resolved, threads);
        return StaffChatInboxResponse.builder()
                .threads(threads)
                .directThreads(List.of())
                .branches(branches)
                .build();
    }

    @Transactional(readOnly = true)
    public List<com.carland.carland_service.dto.booking.CustomerChatThread> ownerChats(Long customerUserId) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        return messageRepository.summarizeForCustomer(customerUserId).stream()
                .map(BookingChatService::toOwnerChat)
                .toList();
    }

    /**
     * tr: Sohbeti müşteri listesinden kaldırır. Mesaj silinmez, partner kutusu değişmez.
     * en: Removes the chat from the customer's list. Messages stay. Partner inbox is unchanged.
     */
    @Transactional
    public void ownerHideChat(Long customerUserId, Long branchId) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        loadActiveBranch(branchId);
        Optional<BranchDirectConversation> existing =
                conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId);
        if (existing.isEmpty()
                && messageRepository.findLatestThread(branchId, customerUserId, PageRequest.of(0, 1)).isEmpty()) {
            throw new ResourceNotFoundException("chat not found");
        }
        BranchDirectConversation conversation = existing.orElseGet(() -> ensureConversation(customerUserId, branchId));
        if (conversation.getCustomerHiddenAt() == null) {
            conversation.setCustomerHiddenAt(OffsetDateTime.now());
            conversationRepository.save(conversation);
        }
    }

    /**
     * tr: Gizlenmiş müşteri sohbetini yeni mesajda listeye geri alır.
     * en: Puts a hidden customer chat back on the list when a new message arrives.
     */
    public void revealCustomerChat(Long customerUserId, Long branchId) {
        if (customerUserId == null || branchId == null) {
            return;
        }
        conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId)
                .filter(row -> row.getCustomerHiddenAt() != null)
                .ifPresent(row -> {
                    row.setCustomerHiddenAt(null);
                    conversationRepository.save(row);
                });
    }

    @Transactional(readOnly = true)
    public ChatMessagesPage staffMessages(
            Long userId, boolean mustChangePassword, Long bookingId, String cursor, Integer limit, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return pageOf(bookingScope(booking), cursor, limit);
    }

    @Transactional
    public ChatMessageView staffSend(
            Long userId, boolean mustChangePassword, Long bookingId, ChatSendRequest request, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return send(bookingScope(booking), "branch", userId, request);
    }

    @Transactional
    public void staffDelete(
            Long userId, boolean mustChangePassword, Long bookingId, Long messageId, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        deleteOwn(bookingScope(booking), "branch", userId, messageId);
    }

    /**
     * tr: Auth + delivered kısa TX; SseEmitter TX dışında — stream Hikari tutmaz.
     * en: Auth + delivered in a short TX; SseEmitter outside TX — stream does not hold Hikari.
     */
    public SseEmitter staffLive(Long userId, boolean mustChangePassword, Long bookingId, String acceptLanguage) {
        Long id = transactionTemplate.execute(status -> {
            Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
            markPeerDelivered(bookingScope(booking), "branch");
            return booking.getId();
        });
        return chatLiveService.listen(id, "branch");
    }

    @Transactional
    public void staffRead(
            Long userId, boolean mustChangePassword, Long bookingId, ChatReadRequest request, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        markSeen(bookingScope(booking), "branch", request);
    }

    @Transactional(readOnly = true)
    public void staffTyping(
            Long userId, boolean mustChangePassword, Long bookingId, ChatTypingRequest request, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        requireOpen(booking);
        boolean typing = request != null && Boolean.TRUE.equals(request.getIsTyping());
        chatLiveService.publishTyping(booking.getId(), String.valueOf(userId), "branch", typing);
    }

    @Transactional
    public ChatAttachmentView ownerUpload(
            Long customerUserId, String bookingKey, MultipartFile file, String kind, String clientMessageId,
            String fileName, Integer width, Integer height) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return storeUpload(bookingScope(booking), "customer", customerUserId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView staffUpload(
            Long userId, boolean mustChangePassword, Long bookingId, MultipartFile file, String kind,
            String clientMessageId, String fileName, Integer width, Integer height, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return storeUpload(bookingScope(booking), "branch", userId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView ownerAudio(Long customerUserId, String bookingKey, MultipartFile file) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return storeAudio(bookingScope(booking), "customer", customerUserId, file);
    }

    @Transactional
    public ChatAttachmentView staffAudio(
            Long userId, boolean mustChangePassword, Long bookingId, MultipartFile file, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return storeAudio(bookingScope(booking), "branch", userId, file);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ownerDownload(Long customerUserId, String bookingKey, String uploadId, String rangeHeader) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return download(bookingScope(booking), uploadId, rangeHeader);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> staffDownload(
            Long userId, boolean mustChangePassword, Long bookingId, String uploadId, String rangeHeader,
            String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return download(bookingScope(booking), uploadId, rangeHeader);
    }

    /**
     * tr: Kendi text/image/file/audio satırını ve dosyasını siler. system ve saat teklifi kalır.
     *     Kapalı rezervasyonda da geçmiş temizlenebilir.
     * en: Deletes the caller's own text/image/file/audio row and file. system and time offers stay.
     *     History can still be cleared on a closed booking.
     */
    private void deleteOwn(ChatScope scope, String fromRole, Long userId, Long messageId) {
        if (messageId == null || messageId <= 0) {
            throw MissingFieldException.required("messageId");
        }
        BookingMessage row = loadThreadMessage(scope, messageId);
        if (!fromRole.equals(row.getFromRole())
                || row.getAuthorUserId() == null
                || !userId.equals(row.getAuthorUserId())) {
            throw new ForbiddenException("message is not yours");
        }
        String kind = row.getKind() == null ? "" : row.getKind().trim().toLowerCase(Locale.ROOT);
        if (!DELETABLE_KINDS.contains(kind)) {
            throw new ConflictException("messageCannotDelete");
        }
        deleteUploadOf(scope, row);
        String clientMessageId = row.getClientMessageId();
        String serverId = String.valueOf(row.getId());
        messageRepository.delete(row);
        publishDeleted(scope, row, clientMessageId, serverId);
        notifyDock(scope, fromRole);
    }

    private BookingMessage loadThreadMessage(ChatScope scope, Long messageId) {
        Optional<BookingMessage> found;
        if (scope.branchId() != null && scope.customerUserId() != null) {
            found = messageRepository.findThreadById(scope.branchId(), scope.customerUserId(), messageId);
        } else if (scope.direct()) {
            found = messageRepository.findByIdAndConversation_Id(messageId, scope.scopeId());
        } else {
            found = messageRepository.findByIdAndBooking_Id(messageId, scope.booking().getId());
        }
        return found.orElseThrow(() -> new ResourceNotFoundException("message not found"));
    }

    private void deleteUploadOf(ChatScope scope, BookingMessage row) {
        BookingChatUpload upload = null;
        if (row.getUploadId() != null && !row.getUploadId().isBlank()) {
            upload = findUpload(scope, row.getUploadId()).orElse(null);
        }
        if (upload == null && row.getId() != null) {
            upload = uploadRepository.findByMessageId(row.getId()).orElse(null);
        }
        if (upload != null) {
            uploadRepository.delete(upload);
        }
    }

    private void publishDeleted(ChatScope scope, BookingMessage row, String clientMessageId, String serverId) {
        Long bookingId = row.getBooking() != null ? row.getBooking().getId() : null;
        if (bookingId == null && scope.booking() != null) {
            bookingId = scope.booking().getId();
        }
        if (bookingId != null) {
            chatLiveService.publishDeletedAfterCommit(bookingId, clientMessageId, serverId);
        }
        Long conversationId = row.getConversation() != null ? row.getConversation().getId() : null;
        if (conversationId == null && scope.conversation() != null) {
            conversationId = scope.conversation().getId();
        }
        if (conversationId == null && scope.branchId() != null && scope.customerUserId() != null) {
            conversationId = conversationRepository
                    .findByBranch_IdAndCustomerUserId(scope.branchId(), scope.customerUserId())
                    .map(BranchDirectConversation::getId)
                    .orElse(null);
        }
        if (conversationId != null) {
            chatLiveService.publishDirectDeletedAfterCommit(conversationId, scope.branchId(), clientMessageId, serverId);
        }
    }

    private ChatAttachmentView storeUpload(
            ChatScope scope, String fromRole, Long userId, MultipartFile file, String kindRaw,
            String clientMessageId, String fileNameHint, Integer width, Integer height) {
        requireOpen(scope);
        if (file == null || file.isEmpty()) {
            throw MissingFieldException.required("file");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new MissingFieldException("payloadTooLarge");
        }
        String kind = kindRaw == null ? "" : kindRaw.trim().toLowerCase(Locale.ROOT);
        if (!"image".equals(kind) && !"file".equals(kind)) {
            throw MissingFieldException.required("kind");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase(Locale.ROOT);
        String fileName = trimToNull(fileNameHint);
        if (fileName == null) {
            fileName = trimToNull(file.getOriginalFilename());
        }
        if (fileName == null) {
            fileName = "file";
        }
        if ("image".equals(kind)) {
            if (!IMAGE_TYPES.contains(contentType) && !looksLikeImageName(fileName)) {
                throw new MissingFieldException("unsupportedMedia");
            }
            if (!IMAGE_TYPES.contains(contentType)) {
                contentType = "image/jpeg";
            }
        } else {
            String ext = extensionOf(fileName);
            if (!FILE_EXT.contains(ext)) {
                throw new MissingFieldException("unsupportedMedia");
            }
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new MissingFieldException("Failed to read file");
        }
        String publicId = "upl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        BookingChatUpload upload = BookingChatUpload.builder()
                .publicId(publicId)
                .booking(scope.booking())
                .conversation(scope.conversation())
                .kind(kind)
                .fileName(fileName)
                .contentType(contentType)
                .sizeBytes((long) bytes.length)
                .width("image".equals(kind) ? width : null)
                .height("image".equals(kind) ? height : null)
                .data(bytes)
                .createdByRole(fromRole)
                .createdByUserId(userId)
                .createdAt(OffsetDateTime.now())
                .build();
        uploadRepository.save(upload);
        return attachmentOf(scope, upload, false);
    }

    private ChatAttachmentView storeAudio(ChatScope scope, String fromRole, Long userId, MultipartFile file) {
        requireOpen(scope);
        if (file == null || file.isEmpty()) {
            throw MissingFieldException.required("file");
        }
        if (file.getSize() > ChatAudioProbe.MAX_BYTES) {
            throw new MissingFieldException("payloadTooLarge");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new MissingFieldException("Failed to read file");
        }
        ChatAudioProbe.Encoded encoded = ChatAudioProbe.normalize(bytes, ffprobeCommand, ffmpegCommand);
        String publicId = "upl_" + UUID.randomUUID().toString().replace("-", "");
        String fileName = UUID.randomUUID() + ".m4a";
        BookingChatUpload upload = BookingChatUpload.builder()
                .publicId(publicId)
                .booking(scope.booking())
                .conversation(scope.conversation())
                .kind("audio")
                .fileName(fileName)
                .contentType("audio/mp4")
                .sizeBytes((long) encoded.bytes().length)
                .durationMs(encoded.durationMs())
                .data(encoded.bytes())
                .createdByRole(fromRole)
                .createdByUserId(userId)
                .createdAt(OffsetDateTime.now())
                .build();
        uploadRepository.save(upload);
        return attachmentOf(scope, upload, false);
    }

    private ResponseEntity<byte[]> download(ChatScope scope, String uploadId, String rangeHeader) {
        String id = trimToNull(uploadId);
        if (id == null) {
            throw MissingFieldException.required("uploadId");
        }
        BookingChatUpload upload = findUpload(scope, id)
                .orElseThrow(() -> new ResourceNotFoundException("file not found"));
        if (upload.getData() == null || upload.getData().length == 0) {
            throw new ResourceNotFoundException("file unavailable");
        }
        if ("audio".equals(upload.getKind())) {
            return audioBody(upload.getFileName(), upload.getData(), rangeHeader);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + sanitizeFileName(upload.getFileName()) + "\"")
                .contentType(MediaType.parseMediaType(upload.getContentType()))
                .contentLength(upload.getSizeBytes() == null ? upload.getData().length : upload.getSizeBytes())
                .body(upload.getData());
    }

    private static ResponseEntity<byte[]> audioBody(String fileName, byte[] data, String rangeHeader) {
        ChatAudioProbe.Slice slice = ChatAudioProbe.slice(data, rangeHeader);
        String name = sanitizeFileName(fileName);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(slice.status())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType("audio/mp4"));
        if (slice.contentRange() != null) {
            response.header(HttpHeaders.CONTENT_RANGE, slice.contentRange());
        }
        if (slice.status() == HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value()) {
            return response.body(slice.body());
        }
        return response.contentLength(slice.body().length).body(slice.body());
    }

    private ChatMessageView send(ChatScope scope, String fromRole, Long authorUserId, ChatSendRequest request) {
        requireOpen(scope);
        if (request == null) {
            throw MissingFieldException.required("body");
        }
        String clientMessageId = trimToNull(request.getClientMessageId());
        if (clientMessageId == null) {
            throw MissingFieldException.required("clientMessageId");
        }
        if (clientMessageId.length() > 64) {
            throw MissingFieldException.required("clientMessageId");
        }
        String kind = request.getKind() == null ? "text" : request.getKind().trim().toLowerCase(Locale.ROOT);
        if (!Set.of("text", "image", "file", "audio").contains(kind)) {
            throw new MissingFieldException("unsupported kind");
        }

        var existing = findClientMessage(scope, clientMessageId);
        if (existing.isPresent()) {
            return toView(existing.get());
        }

        String text = request.getText() == null ? "" : request.getText().trim();
        BookingChatUpload upload = null;
        if ("text".equals(kind)) {
            if (text.isEmpty()) {
                throw MissingFieldException.required("text");
            }
            if (text.length() > MAX_TEXT) {
                throw new MissingFieldException("Text exceeds 2000 characters");
            }
        } else {
            String uploadId = trimToNull(request.getUploadId());
            if (uploadId == null) {
                throw MissingFieldException.required("uploadId");
            }
            upload = findUpload(scope, uploadId)
                    .orElseThrow(() -> new ResourceNotFoundException("upload not found"));
            if (upload.getMessageId() != null) {
                throw new ConflictException("upload already used");
            }
            if (!kind.equals(upload.getKind())) {
                throw new MissingFieldException("kind does not match upload");
            }
            if (text.length() > MAX_TEXT) {
                throw new MissingFieldException("Text exceeds 2000 characters");
            }
        }

        boolean peerOnline = peerOnline(scope, fromRole);
        String delivery = peerOnline ? "delivered" : "sent";
        Long replyToMessageId = resolveReply(scope, request.getRepliedMessageId());

        BookingMessage.BookingMessageBuilder builder = BookingMessage.builder()
                .booking(scope.booking())
                .conversation(scope.conversation())
                .clientMessageId(clientMessageId)
                .fromRole(fromRole)
                .authorUserId(authorUserId)
                .kind(kind)
                .body(text)
                .replyToMessageId(replyToMessageId)
                .delivery(delivery)
                .rebook(false)
                .createdAt(OffsetDateTime.now());
        if (upload != null) {
            builder.uploadId(upload.getPublicId())
                    .fileName(upload.getFileName())
                    .contentType("audio".equals(kind) ? "audio/mp4" : upload.getContentType())
                    .sizeBytes(upload.getSizeBytes());
            if ("audio".equals(kind)) {
                builder.durationMs(ChatAudioProbe.resolveDuration(request.getDurationMs(), upload.getDurationMs()));
            } else {
                builder.width(upload.getWidth()).height(upload.getHeight());
                if (request.getWidth() != null) {
                    builder.width(request.getWidth());
                }
                if (request.getHeight() != null) {
                    builder.height(request.getHeight());
                }
            }
        }
        BookingMessage row = messageRepository.save(builder.build());
        revealCustomerChat(scope.customerUserId(), scope.branchId());
        if (upload != null) {
            upload.setMessageId(row.getId());
            if (row.getWidth() != null) {
                upload.setWidth(row.getWidth());
            }
            if (row.getHeight() != null) {
                upload.setHeight(row.getHeight());
            }
            uploadRepository.save(upload);
        }
        ChatMessageView view = toView(row);
        publishNew(scope, view);
        notifyDock(scope, fromRole);
        if (peerOnline) {
            publishDelivery(scope, row.getClientMessageId(), String.valueOf(row.getId()), "delivered");
        } else if ("branch".equals(fromRole) && "sent".equals(row.getDelivery())) {
            pushOffline(scope, row.getKind(), row.getBody());
        }
        return view;
    }

    private void markPeerDelivered(ChatScope scope, String viewerRole) {
        List<BookingMessage> pending = findPending(scope, viewerRole);
        if (pending.isEmpty()) {
            return;
        }
        for (BookingMessage row : pending) {
            row.setDelivery("delivered");
        }
        messageRepository.saveAll(pending);
        for (BookingMessage row : pending) {
            publishDelivery(
                    scope,
                    row.getClientMessageId(),
                    row.getId() == null ? null : String.valueOf(row.getId()),
                    "delivered");
        }
    }

    private void markSeen(ChatScope scope, String viewerRole, ChatReadRequest request) {
        if (request == null || request.getClientMessageIds() == null || request.getClientMessageIds().isEmpty()) {
            throw MissingFieldException.required("clientMessageIds");
        }
        List<String> ids = request.getClientMessageIds().stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            throw MissingFieldException.required("clientMessageIds");
        }
        List<BookingMessage> rows = findClientMessages(scope, ids);
        List<String> marked = new ArrayList<>();
        for (BookingMessage row : rows) {
            if (viewerRole.equals(row.getFromRole())) {
                continue; // kendi mesajını seen yapma
            }
            if ("seen".equals(row.getDelivery())) {
                marked.add(row.getClientMessageId());
                continue;
            }
            row.setDelivery("seen");
            marked.add(row.getClientMessageId());
        }
        if (!marked.isEmpty()) {
            messageRepository.saveAll(rows);
            publishRead(scope, marked);
            notifySeen(scope);
        }
    }

    private void notifyDock(ChatScope scope, String fromRole) {
        if (scope.direct()) {
            staffBookingLiveService.publishDirectChatAfterCommit(scope.branchId(), scope.scopeId(), fromRole);
            return;
        }
        Booking booking = scope.booking();
        StaffChatBookingContextLoader.Snapshot snapshot = chatBookingContextLoader.snapshot(
                scope.branchId(), booking.getCustomerUserId(), booking.getId());
        staffBookingLiveService.publishChatAfterCommit(
                scope.branchId(),
                booking.getId(),
                fromRole,
                snapshot.booking(),
                snapshot.otherActiveBookings());
    }

    private void notifySeen(ChatScope scope) {
        if (scope.direct()) {
            staffBookingLiveService.publishDirectChatAfterCommit(scope.branchId(), scope.scopeId(), "seen");
            return;
        }
        staffBookingLiveService.publishChatAfterCommit(scope.branchId(), scope.booking().getId(), "seen");
    }

    private Long resolveChatBranch(BookingStaff staff, Long branchId, String acceptLanguage) {
        if (branchId != null) {
            bookingStaffAccess.requireWritableBranch(staff, branchId, acceptLanguage);
            return branchId;
        }
        if (BookingStaffRole.BRANCH_ADMIN.name().equals(staff.getRole()) && staff.getBranch() != null) {
            return staff.getBranch().getId();
        }
        throw MissingFieldException.required("branchId");
    }

    private StaffChatThreadView toThreadView(Object[] row) {
        Long bookingId = row[0] == null ? null : ((Number) row[0]).longValue();
        String ref = row[1] == null ? null : String.valueOf(row[1]);
        Long branchId = row[2] == null ? null : ((Number) row[2]).longValue();
        String branchName = row[3] == null ? null : String.valueOf(row[3]);
        Long customerUserId = row[4] == null ? null : ((Number) row[4]).longValue();
        String name = row[5] == null ? "" : String.valueOf(row[5]).trim();
        String surname = row[6] == null ? "" : String.valueOf(row[6]).trim();
        String phone = row[7] == null ? null : String.valueOf(row[7]);
        String fullName = (name + " " + surname).trim();
        if (fullName.isEmpty()) {
            fullName = null;
        }
        String lastAt = formatUtc(row[8]);
        String fromRole = row[9] == null ? null : String.valueOf(row[9]);
        String kind = row[10] == null ? "text" : String.valueOf(row[10]);
        String body = row[11] == null ? "" : String.valueOf(row[11]);
        long unread = row[12] == null ? 0L : ((Number) row[12]).longValue();
        return StaffChatThreadView.builder()
                .bookingId(bookingId)
                .ref(ref)
                .branchId(branchId)
                .branchName(branchName)
                .customerUserId(customerUserId)
                .customerName(fullName)
                .phone(phone)
                .lastMessageAt(lastAt)
                .lastMessageFromRole(fromRole)
                .lastMessageKind(kind)
                .lastMessageText(body)
                .unreadCount(unread)
                .direct(false)
                .build();
    }

    private StaffChatThreadView toDirectThreadView(Object[] row) {
        Long conversationId = row[0] == null ? null : ((Number) row[0]).longValue();
        Long branchId = row[1] == null ? null : ((Number) row[1]).longValue();
        String branchName = row[2] == null ? null : String.valueOf(row[2]);
        Long customerUserId = row[3] == null ? null : ((Number) row[3]).longValue();
        String name = row[4] == null ? "" : String.valueOf(row[4]).trim();
        String surname = row[5] == null ? "" : String.valueOf(row[5]).trim();
        String phone = row[6] == null ? null : String.valueOf(row[6]);
        String fullName = (name + " " + surname).trim();
        if (fullName.isEmpty()) {
            fullName = null;
        }
        return StaffChatThreadView.builder()
                .conversationId(conversationId)
                .direct(true)
                .branchId(branchId)
                .branchName(branchName)
                .customerUserId(customerUserId)
                .customerName(fullName)
                .phone(phone)
                .lastMessageAt(formatUtc(row[7]))
                .lastMessageFromRole(row[8] == null ? null : String.valueOf(row[8]))
                .lastMessageKind(row[9] == null ? "text" : String.valueOf(row[9]))
                .lastMessageText(row[10] == null ? "" : String.valueOf(row[10]))
                .unreadCount(row[11] == null ? 0L : ((Number) row[11]).longValue())
                .build();
    }

    private StaffChatThreadView toCustomerThreadView(Object[] row) {
        Long customerUserId = row[0] == null ? null : ((Number) row[0]).longValue();
        Long conversationId = row[1] == null ? null : ((Number) row[1]).longValue();
        Long branchId = row[2] == null ? null : ((Number) row[2]).longValue();
        String branchName = row[3] == null ? null : String.valueOf(row[3]);
        String name = row[4] == null ? "" : String.valueOf(row[4]).trim();
        String surname = row[5] == null ? "" : String.valueOf(row[5]).trim();
        String phone = row[6] == null ? null : String.valueOf(row[6]);
        String fullName = (name + " " + surname).trim();
        return StaffChatThreadView.builder()
                .conversationId(conversationId)
                .direct(true)
                .branchId(branchId)
                .branchName(branchName)
                .customerUserId(customerUserId)
                .customerName(fullName.isEmpty() ? null : fullName)
                .phone(phone)
                .lastMessageAt(formatUtc(row[7]))
                .lastMessageFromRole(row[8] == null ? null : String.valueOf(row[8]))
                .lastMessageKind(row[9] == null ? "text" : String.valueOf(row[9]))
                .lastMessageText(row[10] == null ? "" : String.valueOf(row[10]))
                .unreadCount(row[11] == null ? 0L : ((Number) row[11]).longValue())
                .build();
    }

    private static com.carland.carland_service.dto.booking.CustomerChatThread toOwnerChat(Object[] row) {
        return com.carland.carland_service.dto.booking.CustomerChatThread.builder()
                .branchId(idText(row[0]))
                .branchName(row[1] == null ? null : String.valueOf(row[1]))
                .conversationId(idText(row[2]))
                .lastMessageAt(formatUtc(row[3]))
                .lastMessageFromRole(row[4] == null ? null : String.valueOf(row[4]))
                .lastMessageKind(row[5] == null ? "text" : String.valueOf(row[5]))
                .lastMessageText(row[6] == null ? "" : String.valueOf(row[6]))
                .unreadCount(row[7] == null ? 0L : ((Number) row[7]).longValue())
                .build();
    }

    private int compareThreads(StaffChatThreadView left, StaffChatThreadView right) {
        boolean leftUnread = left.getUnreadCount() > 0;
        boolean rightUnread = right.getUnreadCount() > 0;
        if (leftUnread != rightUnread) {
            return leftUnread ? -1 : 1;
        }
        String leftAt = left.getLastMessageAt() == null ? "" : left.getLastMessageAt();
        String rightAt = right.getLastMessageAt() == null ? "" : right.getLastMessageAt();
        int byTime = rightAt.compareTo(leftAt);
        if (byTime != 0) {
            return byTime;
        }
        long leftId = threadSortId(left);
        long rightId = threadSortId(right);
        return Long.compare(rightId, leftId);
    }

    private static long threadSortId(StaffChatThreadView row) {
        if (row.getConversationId() != null) {
            return row.getConversationId();
        }
        return row.getBookingId() == null ? 0L : row.getBookingId();
    }

    private static String idText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return Long.toString(number.longValue());
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static String formatUtc(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof OffsetDateTime odt) {
            return UTC_MILLIS.format(odt.toInstant());
        }
        if (value instanceof java.sql.Timestamp ts) {
            return UTC_MILLIS.format(ts.toInstant());
        }
        if (value instanceof Instant instant) {
            return UTC_MILLIS.format(instant);
        }
        if (value instanceof Date date) {
            return UTC_MILLIS.format(date.toInstant());
        }
        return String.valueOf(value);
    }

    private ChatMessagesPage pageOf(ChatScope scope, String cursor, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        List<BookingMessage> newestFirst;
        if (cursor == null || cursor.isBlank()) {
            newestFirst = findLatest(scope, PageRequest.of(0, size + 1));
        } else {
            CursorDecoded decoded = decodeCursor(cursor);
            newestFirst = findOlder(scope, decoded.createdAt(), decoded.id(), PageRequest.of(0, size + 1));
        }
        boolean hasMore = newestFirst.size() > size;
        if (hasMore) {
            newestFirst = new ArrayList<>(newestFirst.subList(0, size));
        }
        String nextCursor = null;
        if (hasMore && !newestFirst.isEmpty()) {
            BookingMessage oldestInPage = newestFirst.get(newestFirst.size() - 1);
            nextCursor = encodeCursor(oldestInPage.getCreatedAt(), oldestInPage.getId());
        }
        List<BookingMessage> ascending = new ArrayList<>(newestFirst);
        Collections.reverse(ascending);
        List<ChatMessageView> messages = views(scope, ascending);
        return ChatMessagesPage.builder()
                .messages(messages)
                .nextCursor(nextCursor)
                .hasMore(hasMore)
                .conversation(conversationOf(scope))
                .build();
    }

    private ChatConversationView conversationOf(ChatScope scope) {
        if (scope.direct()) {
            return ChatConversationView.builder()
                    .conversationId(String.valueOf(scope.scopeId()))
                    .branchId(scope.branchId() == null ? null : String.valueOf(scope.branchId()))
                    .state("open")
                    .timeChangeAllowed(false)
                    .providerTyping(false)
                    .build();
        }
        return conversationOf(scope.booking());
    }

    private ChatConversationView conversationOf(Booking booking) {
        return ChatConversationView.builder()
                .reservationId(String.valueOf(booking.getId()))
                .state(stateOf(booking))
                .timeChangeAllowed(timeChangeAllowed(booking))
                .providerTyping(false)
                .build();
    }

    /**
     * tr: Yazışma her rezervasyon durumunda açıq. Owner app və partner paneli aynı {@code conversation.state} değerini okur.
     * en: Chat is open for every booking status. The owner app and the partner panel both read {@code conversation.state}.
     */
    static String stateOf(Booking booking) {
        if (booking == null) {
            return "closed";
        }
        return BookingStatus.allowsChat(booking.getStatus()) ? "open" : "closed";
    }

    /** tr: Saat teklifi yalnız təsdiq gözləyəndə. en: Time offers only while pending. */
    static boolean timeChangeAllowed(Booking booking) {
        String status = booking.getStatus() == null ? "" : booking.getStatus().trim().toLowerCase(Locale.ROOT);
        return BookingStatus.PENDING.apiValue().equals(status);
    }

    private void requireOpen(ChatScope scope) {
        if (scope.direct()) {
            return;
        }
        requireOpen(scope.booking());
    }

    private void requireOpen(Booking booking) {
        if (!"open".equals(stateOf(booking))) {
            throw new ConflictException("conversationClosed");
        }
    }

    private Booking loadStaffBooking(Long userId, boolean mustChangePassword, Long bookingId, String acceptLanguage) {
        if (bookingId == null) {
            throw MissingFieldException.required("bookingId");
        }
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
        Long branchId = booking.getBranch() == null ? null : booking.getBranch().getId();
        bookingStaffAccess.requireWritableBranch(staff, branchId, acceptLanguage);
        return booking;
    }

    private Booking loadOwned(Long customerUserId, String bookingKey) {
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        Booking booking;
        if (bookingKey.regionMatches(true, 0, "CC-", 0, 3)) {
            booking = bookingRepository.findByRef(bookingKey.toUpperCase())
                    .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
        } else {
            Long id;
            try {
                id = Long.valueOf(bookingKey.trim());
            } catch (NumberFormatException ex) {
                throw new ResourceNotFoundException("booking not found");
            }
            booking = bookingRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
        }
        if (booking.getCustomerUserId() == null || !booking.getCustomerUserId().equals(customerUserId)) {
            throw new ForbiddenException("booking is not yours");
        }
        return booking;
    }

    ChatMessageView toView(BookingMessage row) {
        return toView(row, replyTargets(row));
    }

    private Map<Long, BookingMessage> replyTargets(BookingMessage row) {
        if (row == null || row.getReplyToMessageId() == null) {
            return Map.of();
        }
        if (row.getBooking() != null && row.getBooking().getId() != null) {
            return messageRepository.findByIdAndBooking_Id(row.getReplyToMessageId(), row.getBooking().getId())
                    .map(parent -> Map.of(parent.getId(), parent))
                    .orElse(Map.of());
        }
        if (row.getConversation() != null && row.getConversation().getId() != null) {
            return messageRepository.findByIdAndConversation_Id(row.getReplyToMessageId(), row.getConversation().getId())
                    .map(parent -> Map.of(parent.getId(), parent))
                    .orElse(Map.of());
        }
        return Map.of();
    }

    private List<ChatMessageView> views(ChatScope scope, List<BookingMessage> rows) {
        Map<Long, BookingMessage> parents = new HashMap<>();
        Set<Long> missing = new HashSet<>();
        for (BookingMessage row : rows) {
            if (row.getId() != null) {
                parents.put(row.getId(), row);
            }
            if (row.getReplyToMessageId() != null) {
                missing.add(row.getReplyToMessageId());
            }
        }
        missing.removeAll(parents.keySet());
        if (!missing.isEmpty()) {
            List<BookingMessage> loaded = scope.branchId() != null && scope.customerUserId() != null
                    ? messageRepository.findThreadByIds(scope.branchId(), scope.customerUserId(), missing)
                    : scope.direct()
                    ? messageRepository.findByConversation_IdAndIdIn(scope.scopeId(), missing)
                    : messageRepository.findByBooking_IdAndIdIn(scope.booking().getId(), missing);
            for (BookingMessage parent : loaded) {
                if (parent.getId() != null) {
                    parents.put(parent.getId(), parent);
                }
            }
        }
        return rows.stream().map(row -> toView(row, parents)).toList();
    }

    private ChatMessageView toView(BookingMessage row, Map<Long, BookingMessage> parents) {
        String authorId = row.getAuthorUserId() == null
                ? ("system".equals(row.getFromRole()) ? "system" : null)
                : String.valueOf(row.getAuthorUserId());
        ChatAttachmentView attachment = null;
        if (row.getUploadId() != null && ("image".equals(row.getKind()) || "file".equals(row.getKind())
                || "audio".equals(row.getKind()))) {
            ChatAttachmentView.ChatAttachmentViewBuilder attachmentBuilder = ChatAttachmentView.builder()
                    .uploadId(row.getUploadId())
                    .kind(row.getKind())
                    .url(attachmentUrl(row))
                    .fileName(row.getFileName())
                    .sizeBytes(row.getSizeBytes())
                    .width(row.getWidth())
                    .height(row.getHeight())
                    .unavailable(false);
            if ("audio".equals(row.getKind())) {
                attachmentBuilder.durationMs(row.getDurationMs()).mime("audio/mp4").contentType("audio/mp4");
            }
            attachment = attachmentBuilder.build();
        }
        String repliedId = row.getReplyToMessageId() == null ? null : String.valueOf(row.getReplyToMessageId());
        return ChatMessageView.builder()
                .clientMessageId(row.getClientMessageId())
                .serverId(row.getId() == null ? null : String.valueOf(row.getId()))
                .authorId(authorId)
                .fromRole(row.getFromRole())
                .createdAt(stampUtc(row.getCreatedAt()))
                .kind(row.getKind())
                .text(row.getBody() == null || row.getBody().isBlank() ? null : row.getBody())
                .repliedMessageId(repliedId)
                .replyTo(replyOf(row, parents))
                .delivery(row.getDelivery())
                .rebook(Boolean.TRUE.equals(row.getRebook()))
                .attachment(attachment)
                .proposal(proposalOf(row))
                .build();
    }

    private Long resolveReply(ChatScope scope, Long repliedMessageId) {
        if (repliedMessageId == null) {
            return null;
        }
        if (repliedMessageId <= 0 || scope.scopeId() == null) {
            throw new ResourceNotFoundException("message not found");
        }
        Optional<BookingMessage> parent;
        if (scope.direct() && scope.branchId() != null && scope.customerUserId() != null) {
            parent = messageRepository.findThreadById(scope.branchId(), scope.customerUserId(), repliedMessageId);
        } else if (scope.direct()) {
            parent = messageRepository.findByIdAndConversation_Id(repliedMessageId, scope.scopeId());
        } else {
            parent = messageRepository.findByIdAndBooking_Id(repliedMessageId, scope.booking().getId());
        }
        return parent.map(BookingMessage::getId)
                .orElseThrow(() -> new ResourceNotFoundException("message not found"));
    }

    private static ChatReplyView replyOf(BookingMessage row, Map<Long, BookingMessage> parents) {
        if (row.getReplyToMessageId() == null) {
            return null;
        }
        String serverId = String.valueOf(row.getReplyToMessageId());
        BookingMessage parent = parents == null ? null : parents.get(row.getReplyToMessageId());
        if (parent == null) {
            return ChatReplyView.builder().serverId(serverId).build();
        }
        String body = parent.getBody() == null ? "" : parent.getBody().trim();
        String text = body.isEmpty() ? null : (body.length() <= QUOTE_TEXT ? body : body.substring(0, QUOTE_TEXT));
        String fileName = parent.getFileName() == null || parent.getFileName().isBlank() ? null : parent.getFileName();
        return ChatReplyView.builder()
                .serverId(serverId)
                .fromRole(parent.getFromRole())
                .kind(parent.getKind())
                .text(text)
                .fileName(fileName)
                .build();
    }

    private static ChatTimeProposalView proposalOf(BookingMessage row) {
        if (row == null || !"time_proposal".equals(row.getKind()) || row.getProposalId() == null) {
            return null;
        }
        return ChatTimeProposalView.builder()
                .id(row.getProposalId())
                .status(row.getProposalStatus())
                .fromTime(row.getOfferFrom())
                .toTime(row.getOfferTo())
                .day(row.getOfferDay())
                .build();
    }

    private ChatAttachmentView attachmentOf(ChatScope scope, BookingChatUpload upload, boolean unavailable) {
        return ChatAttachmentView.builder()
                .uploadId(upload.getPublicId())
                .kind(upload.getKind())
                .url(uploadUrl(scope, upload.getPublicId()))
                .fileName(upload.getFileName())
                .sizeBytes(upload.getSizeBytes())
                .durationMs(upload.getDurationMs())
                .mime("audio".equals(upload.getKind()) ? "audio/mp4" : null)
                .contentType("audio".equals(upload.getKind()) ? "audio/mp4" : null)
                .width(upload.getWidth())
                .height(upload.getHeight())
                .unavailable(unavailable)
                .build();
    }

    private static String fileUrl(Long bookingId, String uploadId) {
        return "/api/v1/booking/bookings/" + bookingId + "/uploads/" + uploadId + "/file";
    }

    private static String attachmentUrl(BookingMessage row) {
        if (row.getUploadId() == null) {
            return null;
        }
        if (row.getBooking() != null && row.getBooking().getId() != null) {
            return fileUrl(row.getBooking().getId(), row.getUploadId());
        }
        BranchDirectConversation conversation = row.getConversation();
        Long branchId = conversation == null || conversation.getBranch() == null
                ? null
                : conversation.getBranch().getId();
        if (branchId == null) {
            return null;
        }
        return "/api/v1/booking/branches/" + branchId + "/direct/uploads/" + row.getUploadId() + "/file";
    }

    private static String uploadUrl(ChatScope scope, String uploadId) {
        if (scope.direct()) {
            return "/api/v1/booking/branches/" + scope.branchId() + "/direct/uploads/" + uploadId + "/file";
        }
        return fileUrl(scope.booking().getId(), uploadId);
    }

    private static boolean looksLikeImageName(String fileName) {
        String ext = extensionOf(fileName);
        return Set.of("jpg", "jpeg", "png", "webp").contains(ext);
    }

    private static String extensionOf(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String sanitizeFileName(String name) {
        if (name == null) {
            return "file";
        }
        return name.replace("\"", "").replace("\r", "").replace("\n", "");
    }

    static String stampUtc(OffsetDateTime time) {
        if (time == null) {
            return null;
        }
        return UTC_MILLIS.format(time.toInstant());
    }

    private static String encodeCursor(OffsetDateTime createdAt, Long id) {
        String raw = stampUtc(createdAt) + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static CursorDecoded decodeCursor(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int cut = raw.lastIndexOf('|');
            if (cut <= 0) {
                throw new IllegalArgumentException("bad cursor");
            }
            OffsetDateTime createdAt = OffsetDateTime.parse(raw.substring(0, cut));
            Long id = Long.valueOf(raw.substring(cut + 1));
            return new CursorDecoded(createdAt, id);
        } catch (Exception ex) {
            throw new ConflictException("invalid cursor");
        }
    }

    @Transactional(readOnly = true)
    public ChatMessagesPage ownerDirectMessages(Long customerUserId, Long branchId, String cursor, Integer limit) {
        loadActiveBranch(branchId);
        return conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId)
                .map(row -> pageOf(directScope(row), cursor, limit))
                .orElseGet(this::emptyDirectPage);
    }

    @Transactional
    public ChatMessageView ownerDirectSend(Long customerUserId, Long branchId, ChatSendRequest request) {
        return send(directScope(openConversation(customerUserId, branchId)), "customer", customerUserId, request);
    }

    @Transactional
    public void ownerDirectDelete(Long customerUserId, Long branchId, Long messageId) {
        deleteOwn(directScope(requireOwnedConversation(customerUserId, branchId)), "customer", customerUserId, messageId);
    }

    public SseEmitter ownerDirectLive(Long customerUserId, Long branchId) {
        Long id = transactionTemplate.execute(status -> {
            BranchDirectConversation conversation = openConversation(customerUserId, branchId);
            markPeerDelivered(directScope(conversation), "customer");
            return conversation.getId();
        });
        return chatLiveService.listenDirect(id, branchId, "customer");
    }

    @Transactional
    public void ownerDirectRead(Long customerUserId, Long branchId, ChatReadRequest request) {
        markSeen(directScope(requireOwnedConversation(customerUserId, branchId)), "customer", request);
    }

    @Transactional
    public void ownerDirectTyping(Long customerUserId, Long branchId, ChatTypingRequest request) {
        BranchDirectConversation conversation = openConversation(customerUserId, branchId);
        boolean typing = request != null && Boolean.TRUE.equals(request.getIsTyping());
        chatLiveService.publishDirectTyping(
                conversation.getId(), branchId, String.valueOf(customerUserId), "customer", typing);
    }

    @Transactional
    public ChatAttachmentView ownerDirectUpload(
            Long customerUserId, Long branchId, MultipartFile file, String kind, String clientMessageId,
            String fileName, Integer width, Integer height) {
        return storeUpload(
                directScope(openConversation(customerUserId, branchId)),
                "customer", customerUserId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView ownerDirectAudio(Long customerUserId, Long branchId, MultipartFile file) {
        return storeAudio(directScope(openConversation(customerUserId, branchId)), "customer", customerUserId, file);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ownerDirectDownload(
            Long customerUserId, Long branchId, String uploadId, String rangeHeader) {
        return download(directScope(requireOwnedConversation(customerUserId, branchId)), uploadId, rangeHeader);
    }

    @Transactional(readOnly = true)
    public ChatMessagesPage staffDirectMessages(
            Long userId, boolean mustChangePassword, Long conversationId, String cursor, Integer limit,
            String acceptLanguage) {
        return pageOf(directScope(loadStaffConversation(userId, mustChangePassword, conversationId, acceptLanguage)),
                cursor, limit);
    }

    @Transactional
    public ChatMessageView staffDirectSend(
            Long userId, boolean mustChangePassword, Long conversationId, ChatSendRequest request,
            String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        return send(directScope(conversation), "branch", userId, request);
    }

    @Transactional
    public void staffDirectDelete(
            Long userId, boolean mustChangePassword, Long conversationId, Long messageId, String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        deleteOwn(directScope(conversation), "branch", userId, messageId);
    }

    public SseEmitter staffDirectLive(
            Long userId, boolean mustChangePassword, Long conversationId, String acceptLanguage) {
        Long[] line = transactionTemplate.execute(status -> {
            BranchDirectConversation conversation = loadStaffConversation(
                    userId, mustChangePassword, conversationId, acceptLanguage);
            markPeerDelivered(directScope(conversation), "branch");
            Long branch = conversation.getBranch() == null ? null : conversation.getBranch().getId();
            return new Long[] { conversation.getId(), branch };
        });
        return chatLiveService.listenDirect(line[0], line[1], "branch");
    }

    @Transactional
    public void staffDirectRead(
            Long userId, boolean mustChangePassword, Long conversationId, ChatReadRequest request,
            String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        markSeen(directScope(conversation), "branch", request);
    }

    @Transactional(readOnly = true)
    public void staffDirectTyping(
            Long userId, boolean mustChangePassword, Long conversationId, ChatTypingRequest request,
            String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        boolean typing = request != null && Boolean.TRUE.equals(request.getIsTyping());
        Long branch = conversation.getBranch() == null ? null : conversation.getBranch().getId();
        chatLiveService.publishDirectTyping(
                conversation.getId(), branch, String.valueOf(userId), "branch", typing);
    }

    @Transactional
    public ChatAttachmentView staffDirectUpload(
            Long userId, boolean mustChangePassword, Long conversationId, MultipartFile file, String kind,
            String clientMessageId, String fileName, Integer width, Integer height, String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        return storeUpload(
                directScope(conversation), "branch", userId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView staffDirectAudio(
            Long userId, boolean mustChangePassword, Long conversationId, MultipartFile file, String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        return storeAudio(directScope(conversation), "branch", userId, file);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> staffDirectDownload(
            Long userId, boolean mustChangePassword, Long conversationId, String uploadId, String rangeHeader,
            String acceptLanguage) {
        BranchDirectConversation conversation = loadStaffConversation(
                userId, mustChangePassword, conversationId, acceptLanguage);
        return download(directScope(conversation), uploadId, rangeHeader);
    }

    private ChatMessagesPage emptyDirectPage() {
        return ChatMessagesPage.builder()
                .messages(List.of())
                .hasMore(false)
                .conversation(ChatConversationView.builder()
                        .state("open")
                        .timeChangeAllowed(false)
                        .providerTyping(false)
                        .build())
                .build();
    }

    private BranchDirectConversation ensureConversation(Long customerUserId, Long branchId) {
        return conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId)
                .orElseGet(() -> conversationRepository.save(BranchDirectConversation.builder()
                        .branch(branchRepository.getReferenceById(branchId))
                        .customerUserId(customerUserId)
                        .createdAt(OffsetDateTime.now())
                        .build()));
    }

    private BranchDirectConversation openConversation(Long customerUserId, Long branchId) {
        Branch branch = loadActiveBranch(branchId);
        return conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId)
                .orElseGet(() -> conversationRepository.save(BranchDirectConversation.builder()
                        .branch(branch)
                        .customerUserId(customerUserId)
                        .createdAt(OffsetDateTime.now())
                        .build()));
    }

    private BranchDirectConversation requireOwnedConversation(Long customerUserId, Long branchId) {
        loadActiveBranch(branchId);
        return conversationRepository.findByBranch_IdAndCustomerUserId(branchId, customerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("conversation not found"));
    }

    private Branch loadActiveBranch(Long branchId) {
        if (branchId == null) {
            throw MissingFieldException.required("branchId");
        }
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("branch not found"));
        if (!Boolean.TRUE.equals(branch.getActive())) {
            throw new ResourceNotFoundException("branch not found");
        }
        Partner partner = branch.getPartner();
        if (partner != null && !Boolean.TRUE.equals(partner.getActive())) {
            throw new ResourceNotFoundException("branch not found");
        }
        return branch;
    }

    private BranchDirectConversation loadStaffConversation(
            Long userId, boolean mustChangePassword, Long conversationId, String acceptLanguage) {
        if (conversationId == null) {
            throw MissingFieldException.required("conversationId");
        }
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        BranchDirectConversation conversation = conversationRepository.findWithBranch(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("conversation not found"));
        Long branchId = conversation.getBranch() == null ? null : conversation.getBranch().getId();
        bookingStaffAccess.requireWritableBranch(staff, branchId, acceptLanguage);
        return conversation;
    }

    private static ChatScope bookingScope(Booking booking) {
        return ChatScope.booking(booking);
    }

    private static ChatScope directScope(BranchDirectConversation conversation) {
        return ChatScope.direct(conversation);
    }

    private Optional<BookingMessage> findClientMessage(ChatScope scope, String clientMessageId) {
        if (scope.direct() && scope.branchId() != null && scope.customerUserId() != null) {
            return messageRepository.findThreadByClientId(scope.branchId(), scope.customerUserId(), clientMessageId);
        }
        if (scope.direct()) {
            return messageRepository.findByConversation_IdAndClientMessageId(scope.scopeId(), clientMessageId);
        }
        return messageRepository.findByBooking_IdAndClientMessageId(scope.booking().getId(), clientMessageId);
    }

    private List<BookingMessage> findClientMessages(ChatScope scope, List<String> ids) {
        if (scope.direct() && scope.branchId() != null && scope.customerUserId() != null) {
            return messageRepository.findThreadByClientIds(scope.branchId(), scope.customerUserId(), ids);
        }
        if (scope.direct()) {
            return messageRepository.findByConversation_IdAndClientMessageIdIn(scope.scopeId(), ids);
        }
        return messageRepository.findByBooking_IdAndClientMessageIdIn(scope.booking().getId(), ids);
    }

    private List<BookingMessage> findPending(ChatScope scope, String viewerRole) {
        if (scope.direct() && scope.branchId() != null && scope.customerUserId() != null) {
            return messageRepository.findThreadPending(scope.branchId(), scope.customerUserId(), viewerRole, "sent");
        }
        if (scope.direct()) {
            return messageRepository.findByConversation_IdAndFromRoleNotAndDelivery(scope.scopeId(), viewerRole, "sent");
        }
        return messageRepository.findByBooking_IdAndFromRoleNotAndDelivery(scope.booking().getId(), viewerRole, "sent");
    }

    private Optional<BookingChatUpload> findUpload(ChatScope scope, String uploadId) {
        Optional<BookingChatUpload> found = scope.direct()
                ? uploadRepository.findByConversation_IdAndPublicId(scope.scopeId(), uploadId)
                : uploadRepository.findByBooking_IdAndPublicId(scope.booking().getId(), uploadId);
        if (found != null && found.isPresent()) {
            return found;
        }
        Optional<BookingChatUpload> byPublic = uploadRepository.findByPublicId(uploadId);
        if (byPublic == null || byPublic.isEmpty() || !sameThread(scope, byPublic.get())) {
            return Optional.empty();
        }
        return byPublic;
    }

    private static boolean sameThread(ChatScope scope, BookingChatUpload upload) {
        Long branchId = scope.branchId();
        Long customerId = scope.customerUserId();
        if (branchId == null || customerId == null || upload == null) {
            return false;
        }
        if (upload.getConversation() != null) {
            Long uploadBranch = upload.getConversation().getBranch() == null
                    ? null
                    : upload.getConversation().getBranch().getId();
            return branchId.equals(uploadBranch)
                    && customerId.equals(upload.getConversation().getCustomerUserId());
        }
        if (upload.getBooking() != null) {
            Long uploadBranch = upload.getBooking().getBranch() == null
                    ? null
                    : upload.getBooking().getBranch().getId();
            return branchId.equals(uploadBranch)
                    && customerId.equals(upload.getBooking().getCustomerUserId());
        }
        return false;
    }

    private List<BookingMessage> findLatest(ChatScope scope, PageRequest page) {
        if (scope.branchId() != null && scope.customerUserId() != null) {
            return messageRepository.findLatestThread(scope.branchId(), scope.customerUserId(), page);
        }
        if (scope.direct()) {
            return messageRepository.findLatestDirect(scope.scopeId(), page);
        }
        return messageRepository.findLatest(scope.booking().getId(), page);
    }

    private List<BookingMessage> findOlder(ChatScope scope, OffsetDateTime createdAt, Long id, PageRequest page) {
        if (scope.branchId() != null && scope.customerUserId() != null) {
            return messageRepository.findOlderThread(scope.branchId(), scope.customerUserId(), createdAt, id, page);
        }
        if (scope.direct()) {
            return messageRepository.findOlderDirect(scope.scopeId(), createdAt, id, page);
        }
        return messageRepository.findOlderThan(scope.booking().getId(), createdAt, id, page);
    }

    private boolean peerOnline(ChatScope scope, String fromRole) {
        if (scope.direct()) {
            return chatLiveService.hasDirectPeerListener(scope.scopeId(), fromRole);
        }
        return chatLiveService.hasPeerListener(scope.booking().getId(), fromRole);
    }

    private void publishNew(ChatScope scope, ChatMessageView view) {
        if (scope.booking() != null && scope.booking().getId() != null) {
            chatLiveService.publishNewMessageAfterCommit(scope.booking().getId(), view);
        }
        Long conversationId = scope.conversation() == null ? null : scope.conversation().getId();
        if (conversationId == null && scope.branchId() != null && scope.customerUserId() != null) {
            conversationId = conversationRepository
                    .findByBranch_IdAndCustomerUserId(scope.branchId(), scope.customerUserId())
                    .map(BranchDirectConversation::getId)
                    .orElse(null);
        }
        if (conversationId != null) {
            chatLiveService.publishDirectNewMessageAfterCommit(conversationId, scope.branchId(), view);
        }
    }

    private void publishDelivery(ChatScope scope, String clientMessageId, String serverId, String delivery) {
        if (scope.direct()) {
            chatLiveService.publishDirectDelivery(
                    scope.scopeId(), scope.branchId(), clientMessageId, serverId, delivery);
            return;
        }
        chatLiveService.publishDelivery(scope.booking().getId(), clientMessageId, serverId, delivery);
    }

    private void publishRead(ChatScope scope, List<String> clientMessageIds) {
        if (scope.direct()) {
            chatLiveService.publishDirectRead(scope.scopeId(), scope.branchId(), clientMessageIds);
            return;
        }
        chatLiveService.publishRead(scope.booking().getId(), clientMessageIds);
    }

    private void pushOffline(ChatScope scope, String kind, String text) {
        if (scope.direct()) {
            Branch branch = scope.conversation().getBranch();
            String name = branch == null || branch.getName() == null ? "" : branch.getName().trim();
            bookingPushService.chatNewDirectMessage(
                    scope.customerUserId(), scope.branchId(), name, scope.scopeId(), kind, text);
            return;
        }
        bookingPushService.chatNewMessage(scope.booking(), kind, text);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record CursorDecoded(OffsetDateTime createdAt, Long id) {
    }

    private record ChatScope(Booking booking, BranchDirectConversation conversation) {
        private static ChatScope booking(Booking booking) {
            return new ChatScope(booking, null);
        }

        private static ChatScope direct(BranchDirectConversation conversation) {
            return new ChatScope(null, conversation);
        }

        private boolean direct() {
            return conversation != null;
        }

        private Long scopeId() {
            return direct() ? conversation.getId() : booking.getId();
        }

        private Long branchId() {
            if (direct()) {
                return conversation.getBranch() == null ? null : conversation.getBranch().getId();
            }
            return booking.getBranch() == null ? null : booking.getBranch().getId();
        }

        private Long customerUserId() {
            return direct() ? conversation.getCustomerUserId() : booking.getCustomerUserId();
        }
    }
}
