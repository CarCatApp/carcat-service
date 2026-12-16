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
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingChatUploadRepository;
import com.carland.carland_service.repository.BookingMessageRepository;
import com.carland.carland_service.repository.BookingRepository;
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
    private static final DateTimeFormatter UTC_MILLIS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC);

    private final BookingRepository bookingRepository;
    private final BookingMessageRepository messageRepository;
    private final BookingChatUploadRepository uploadRepository;
    private final BranchRepository branchRepository;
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
        return pageOf(booking, cursor, limit);
    }

    @Transactional
    public ChatMessageView ownerSend(Long customerUserId, String bookingKey, ChatSendRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return send(booking, "customer", customerUserId, request);
    }

    /**
     * tr: Auth + delivered kısa TX; SseEmitter TX dışında — stream Hikari tutmaz.
     * en: Auth + delivered in a short TX; SseEmitter outside TX — stream does not hold Hikari.
     */
    public SseEmitter ownerLive(Long customerUserId, String bookingKey) {
        Long bookingId = transactionTemplate.execute(status -> {
            Booking booking = loadOwned(customerUserId, bookingKey);
            markPeerDelivered(booking, "customer");
            return booking.getId();
        });
        return chatLiveService.listen(bookingId, "customer");
    }

    @Transactional
    public void ownerRead(Long customerUserId, String bookingKey, ChatReadRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        markSeen(booking, "customer", request);
    }

    @Transactional(readOnly = true)
    public void ownerTyping(Long customerUserId, String bookingKey, ChatTypingRequest request) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        requireOpen(booking);
        boolean typing = request != null && Boolean.TRUE.equals(request.getIsTyping());
        chatLiveService.publishTyping(booking.getId(), String.valueOf(customerUserId), "customer", typing);
    }

    /**
     * tr: Partner sohbet kutusu. Sadece mesajı olan rezervasyonlar; okunmamışlar üstte.
     * en: Partner chat dock. Only bookings with messages; unread first.
     */
    @Transactional(readOnly = true)
    public StaffChatInboxResponse staffChatInbox(
            Long userId, boolean mustChangePassword, Long branchId, String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        boolean head = BookingStaffRole.HEAD_ADMIN.name().equals(staff.getRole());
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
                        .branches(branches)
                        .build();
            }
        }
        Long resolved = resolveChatBranch(staff, branchId, acceptLanguage);
        List<StaffChatThreadView> threads = messageRepository.summarizeForBranch(resolved).stream()
                .map(this::toThreadView)
                .sorted(this::compareThreads)
                .toList();
        chatBookingContextLoader.attach(resolved, threads);
        return StaffChatInboxResponse.builder()
                .threads(threads)
                .branches(branches)
                .build();
    }

    @Transactional(readOnly = true)
    public ChatMessagesPage staffMessages(
            Long userId, boolean mustChangePassword, Long bookingId, String cursor, Integer limit, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return pageOf(booking, cursor, limit);
    }

    @Transactional
    public ChatMessageView staffSend(
            Long userId, boolean mustChangePassword, Long bookingId, ChatSendRequest request, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return send(booking, "branch", userId, request);
    }

    /**
     * tr: Auth + delivered kısa TX; SseEmitter TX dışında — stream Hikari tutmaz.
     * en: Auth + delivered in a short TX; SseEmitter outside TX — stream does not hold Hikari.
     */
    public SseEmitter staffLive(Long userId, boolean mustChangePassword, Long bookingId, String acceptLanguage) {
        Long id = transactionTemplate.execute(status -> {
            Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
            markPeerDelivered(booking, "branch");
            return booking.getId();
        });
        return chatLiveService.listen(id, "branch");
    }

    @Transactional
    public void staffRead(
            Long userId, boolean mustChangePassword, Long bookingId, ChatReadRequest request, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        markSeen(booking, "branch", request);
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
        return storeUpload(booking, "customer", customerUserId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView staffUpload(
            Long userId, boolean mustChangePassword, Long bookingId, MultipartFile file, String kind,
            String clientMessageId, String fileName, Integer width, Integer height, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return storeUpload(booking, "branch", userId, file, kind, clientMessageId, fileName, width, height);
    }

    @Transactional
    public ChatAttachmentView ownerAudio(Long customerUserId, String bookingKey, MultipartFile file) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return storeAudio(booking, "customer", customerUserId, file);
    }

    @Transactional
    public ChatAttachmentView staffAudio(
            Long userId, boolean mustChangePassword, Long bookingId, MultipartFile file, String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return storeAudio(booking, "branch", userId, file);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ownerDownload(Long customerUserId, String bookingKey, String uploadId, String rangeHeader) {
        Booking booking = loadOwned(customerUserId, bookingKey);
        return download(booking, uploadId, rangeHeader);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> staffDownload(
            Long userId, boolean mustChangePassword, Long bookingId, String uploadId, String rangeHeader,
            String acceptLanguage) {
        Booking booking = loadStaffBooking(userId, mustChangePassword, bookingId, acceptLanguage);
        return download(booking, uploadId, rangeHeader);
    }

    private ChatAttachmentView storeUpload(
            Booking booking, String fromRole, Long userId, MultipartFile file, String kindRaw,
            String clientMessageId, String fileNameHint, Integer width, Integer height) {
        requireOpen(booking);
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
                .booking(booking)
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
        return attachmentOf(booking.getId(), upload, false);
    }

    private ChatAttachmentView storeAudio(Booking booking, String fromRole, Long userId, MultipartFile file) {
        requireOpen(booking);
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
                .booking(booking)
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
        return attachmentOf(booking.getId(), upload, false);
    }

    private ResponseEntity<byte[]> download(Booking booking, String uploadId, String rangeHeader) {
        String id = trimToNull(uploadId);
        if (id == null) {
            throw MissingFieldException.required("uploadId");
        }
        BookingChatUpload upload = uploadRepository.findByBooking_IdAndPublicId(booking.getId(), id)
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

    private ChatMessageView send(Booking booking, String fromRole, Long authorUserId, ChatSendRequest request) {
        requireOpen(booking);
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

        var existing = messageRepository.findByBooking_IdAndClientMessageId(booking.getId(), clientMessageId);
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
            upload = uploadRepository.findByBooking_IdAndPublicId(booking.getId(), uploadId)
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

        boolean peerOnline = chatLiveService.hasPeerListener(booking.getId(), fromRole);
        String delivery = peerOnline ? "delivered" : "sent";
        Long replyToMessageId = resolveReply(booking, request.getRepliedMessageId());

        BookingMessage.BookingMessageBuilder builder = BookingMessage.builder()
                .booking(booking)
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
        chatLiveService.publishNewMessageAfterCommit(booking.getId(), view);
        Long branchId = booking.getBranch() == null ? null : booking.getBranch().getId();
        notifyDock(booking, branchId, fromRole);
        if (peerOnline) {
            chatLiveService.publishDelivery(
                    booking.getId(), row.getClientMessageId(), String.valueOf(row.getId()), "delivered");
        } else if ("branch".equals(fromRole) && "sent".equals(row.getDelivery())) {
            bookingPushService.chatNewMessage(booking, row.getKind(), row.getBody());
        }
        return view;
    }

    private void markPeerDelivered(Booking booking, String viewerRole) {
        List<BookingMessage> pending = messageRepository.findByBooking_IdAndFromRoleNotAndDelivery(
                booking.getId(), viewerRole, "sent");
        if (pending.isEmpty()) {
            return;
        }
        for (BookingMessage row : pending) {
            row.setDelivery("delivered");
        }
        messageRepository.saveAll(pending);
        for (BookingMessage row : pending) {
            chatLiveService.publishDelivery(
                    booking.getId(),
                    row.getClientMessageId(),
                    row.getId() == null ? null : String.valueOf(row.getId()),
                    "delivered");
        }
    }

    private void markSeen(Booking booking, String viewerRole, ChatReadRequest request) {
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
        List<BookingMessage> rows = messageRepository.findByBooking_IdAndClientMessageIdIn(booking.getId(), ids);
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
            chatLiveService.publishRead(booking.getId(), marked);
            Long branchId = booking.getBranch() == null ? null : booking.getBranch().getId();
            staffBookingLiveService.publishChatAfterCommit(branchId, booking.getId(), "seen");
        }
    }

    private void notifyDock(Booking booking, Long branchId, String fromRole) {
        StaffChatBookingContextLoader.Snapshot snapshot = chatBookingContextLoader.snapshot(
                branchId, booking.getCustomerUserId(), booking.getId());
        staffBookingLiveService.publishChatAfterCommit(
                branchId,
                booking.getId(),
                fromRole,
                snapshot.booking(),
                snapshot.otherActiveBookings());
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
        long leftId = left.getBookingId() == null ? 0L : left.getBookingId();
        long rightId = right.getBookingId() == null ? 0L : right.getBookingId();
        return Long.compare(rightId, leftId);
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

    private ChatMessagesPage pageOf(Booking booking, String cursor, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        List<BookingMessage> newestFirst;
        if (cursor == null || cursor.isBlank()) {
            newestFirst = messageRepository.findLatest(booking.getId(), PageRequest.of(0, size + 1));
        } else {
            CursorDecoded decoded = decodeCursor(cursor);
            newestFirst = messageRepository.findOlderThan(
                    booking.getId(), decoded.createdAt(), decoded.id(), PageRequest.of(0, size + 1));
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
        List<ChatMessageView> messages = views(booking.getId(), ascending);
        return ChatMessagesPage.builder()
                .messages(messages)
                .nextCursor(nextCursor)
                .hasMore(hasMore)
                .conversation(conversationOf(booking))
                .build();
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
     * tr: Chat pending + xidmətə hazır (confirmed / auto_accepted) açık. Completed / iptal / no-show kapalı.
     * en: Chat is open for pending and ready-for-service (confirmed / auto_accepted). Completed / cancel / no-show closed.
     *     Owner app and partner panel both read {@code conversation.state} — keep them in sync via {@link BookingStatus#allowsChat}.
     */
    static String stateOf(Booking booking) {
        return BookingStatus.allowsChat(booking == null ? null : booking.getStatus()) ? "open" : "closed";
    }

    /** tr: Saat teklifi yalnız təsdiq gözləyəndə. en: Time offers only while pending. */
    static boolean timeChangeAllowed(Booking booking) {
        String status = booking.getStatus() == null ? "" : booking.getStatus().trim().toLowerCase(Locale.ROOT);
        return BookingStatus.PENDING.apiValue().equals(status);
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
        if (row == null || row.getReplyToMessageId() == null || row.getBooking() == null || row.getBooking().getId() == null) {
            return Map.of();
        }
        return messageRepository.findByIdAndBooking_Id(row.getReplyToMessageId(), row.getBooking().getId())
                .map(parent -> Map.of(parent.getId(), parent))
                .orElse(Map.of());
    }

    private List<ChatMessageView> views(Long bookingId, List<BookingMessage> rows) {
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
            for (BookingMessage parent : messageRepository.findByBooking_IdAndIdIn(bookingId, missing)) {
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
                    .url(fileUrl(row.getBooking().getId(), row.getUploadId()))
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

    private Long resolveReply(Booking booking, Long repliedMessageId) {
        if (repliedMessageId == null) {
            return null;
        }
        if (repliedMessageId <= 0 || booking.getId() == null) {
            throw new ResourceNotFoundException("message not found");
        }
        return messageRepository.findByIdAndBooking_Id(repliedMessageId, booking.getId())
                .map(BookingMessage::getId)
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

    private ChatAttachmentView attachmentOf(Long bookingId, BookingChatUpload upload, boolean unavailable) {
        return ChatAttachmentView.builder()
                .uploadId(upload.getPublicId())
                .kind(upload.getKind())
                .url(fileUrl(bookingId, upload.getPublicId()))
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

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record CursorDecoded(OffsetDateTime createdAt, Long id) {
    }
}
