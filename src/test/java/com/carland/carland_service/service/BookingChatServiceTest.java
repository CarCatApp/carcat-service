package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.ChatReadRequest;
import com.carland.carland_service.dto.booking.ChatSendRequest;
import com.carland.carland_service.dto.booking.ChatAttachmentView;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingChatUpload;
import com.carland.carland_service.entity.BookingMessage;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchDirectConversation;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingChatUploadRepository;
import com.carland.carland_service.repository.BookingMessageRepository;
import com.carland.carland_service.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingChatServiceTest {

    @Mock BookingRepository bookingRepository;
    @Mock BookingMessageRepository messageRepository;
    @Mock BookingChatUploadRepository uploadRepository;
    @Mock BookingStaffAccess bookingStaffAccess;
    @Mock BookingChatLiveService chatLiveService;
    @Mock StaffBookingLiveService staffBookingLiveService;
    @Mock com.carland.carland_service.repository.BranchRepository branchRepository;
    @Mock com.carland.carland_service.repository.BranchDirectConversationRepository conversationRepository;
    @Mock BookingPushService bookingPushService;
    @Mock StaffChatBookingContextLoader chatBookingContextLoader;
    @Mock org.springframework.transaction.PlatformTransactionManager transactionManager;
    @InjectMocks BookingChatService service;

    @BeforeEach
    void stubDock() {
        lenient().when(chatBookingContextLoader.snapshot(nullable(Long.class), nullable(Long.class), nullable(Long.class)))
                .thenReturn(new StaffChatBookingContextLoader.Snapshot(null, 0));
        lenient().when(conversationRepository.findByBranch_IdAndCustomerUserId(nullable(Long.class), nullable(Long.class)))
                .thenReturn(Optional.empty());
    }

    @Test
    void pendingIsOpen() {
        Booking booking = Booking.builder().id(1L).status("pending").build();
        assertEquals("open", BookingChatService.stateOf(booking));
        assertEquals(true, BookingChatService.timeChangeAllowed(booking));
    }

    @Test
    void confirmedIsOpenWithoutTimeChange() {
        Booking booking = Booking.builder().id(1L).status("confirmed").build();
        assertEquals("open", BookingChatService.stateOf(booking));
        assertEquals(false, BookingChatService.timeChangeAllowed(booking));
    }

    @Test
    void autoAcceptedIsOpenWithoutTimeChange() {
        Booking booking = Booking.builder().id(1L).status("auto_accepted").build();
        assertEquals("open", BookingChatService.stateOf(booking));
        assertEquals(false, BookingChatService.timeChangeAllowed(booking));
    }

    @Test
    void acceptedAliasIsOpen() {
        Booking booking = Booking.builder().id(1L).status("accepted").build();
        assertEquals("open", BookingChatService.stateOf(booking));
    }

    @Test
    void everyStatusStaysOpen() {
        for (String status : List.of("completed", "rejected", "cancelled", "canceled", "no_show")) {
            Booking booking = Booking.builder().id(1L).status(status).build();
            assertEquals("open", BookingChatService.stateOf(booking));
            assertEquals(false, BookingChatService.timeChangeAllowed(booking));
        }
    }

    @Test
    void ownerSendWritesAndPublishes() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = Booking.builder()
                .id(5L)
                .status("pending")
                .customerUserId(42L)
                .branch(branch)
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c1")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            m.setId(100L);
            return m;
        });

        var view = service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c1")
                .kind("text")
                .text("salam")
                .build());

        assertEquals("c1", view.getClientMessageId());
        assertEquals("100", view.getServerId());
        assertEquals("customer", view.getFromRole());
        assertEquals("salam", view.getText());
        verify(chatLiveService).publishNewMessageAfterCommit(org.mockito.ArgumentMatchers.eq(5L), any());
        verify(bookingPushService, never()).chatNewMessage(any(), any(), any());
    }

    @Test
    void idempotentSendDoesNotInsertTwice() {
        Booking booking = Booking.builder().id(5L).status("pending").customerUserId(42L).build();
        BookingMessage existing = BookingMessage.builder()
                .id(7L)
                .booking(booking)
                .clientMessageId("c1")
                .fromRole("customer")
                .authorUserId(42L)
                .kind("text")
                .body("salam")
                .delivery("sent")
                .rebook(false)
                .createdAt(OffsetDateTime.parse("2026-11-13T08:00:00Z"))
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c1")).thenReturn(Optional.of(existing));

        var view = service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c1")
                .kind("text")
                .text("salam")
                .build());

        assertEquals("7", view.getServerId());
        verify(messageRepository, never()).save(any());
        verify(chatLiveService, never()).publishNewMessageAfterCommit(any(), any());
        verify(bookingPushService, never()).chatNewMessage(any(), any(), any());
    }

    @Test
    void staffSendPushesOnlyWhenCustomerIsNotOnTheLiveLine() {
        Branch branch = Branch.builder().id(9L).name("Hyper Xəqani").build();
        Booking booking = pendingBooking(branch);
        BookingStaff staff = BookingStaff.builder().id(1L).userId(8L).build();
        when(bookingStaffAccess.requireStaff(8L, false, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 9L, "az")).thenReturn(branch);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "b1")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage row = inv.getArgument(0);
            row.setId(11L);
            return row;
        });
        when(chatLiveService.hasPeerListener(5L, "branch")).thenReturn(false);

        service.staffSend(8L, false, 5L, text("b1", "Salam"), "az");

        ArgumentCaptor<BookingMessage> saved = ArgumentCaptor.forClass(BookingMessage.class);
        verify(messageRepository).save(saved.capture());
        assertEquals("sent", saved.getValue().getDelivery());
        verify(bookingPushService).chatNewMessage(booking, "text", "Salam");
    }

    @Test
    void staffSendDoesNotPushWhenCustomerIsListening() {
        Branch branch = Branch.builder().id(9L).name("Hyper Xəqani").build();
        Booking booking = pendingBooking(branch);
        BookingStaff staff = BookingStaff.builder().id(1L).userId(8L).build();
        when(bookingStaffAccess.requireStaff(8L, false, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 9L, "az")).thenReturn(branch);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "b1")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage row = inv.getArgument(0);
            row.setId(11L);
            return row;
        });
        when(chatLiveService.hasPeerListener(5L, "branch")).thenReturn(true);

        service.staffSend(8L, false, 5L, text("b1", "Salam"), "az");

        ArgumentCaptor<BookingMessage> saved = ArgumentCaptor.forClass(BookingMessage.class);
        verify(messageRepository).save(saved.capture());
        assertEquals("delivered", saved.getValue().getDelivery());
        verify(bookingPushService, never()).chatNewMessage(any(), any(), any());
    }

    @Test
    void ownerReadMarksBranchMessagesSeenAndLeavesOwnMessages() {
        Booking booking = pendingBooking(Branch.builder().id(9L).build());
        booking.setCustomerUserId(42L);
        BookingMessage branchMessage = BookingMessage.builder()
                .id(1L)
                .booking(booking)
                .clientMessageId("b1")
                .fromRole("branch")
                .kind("text")
                .body("salam")
                .delivery("sent")
                .build();
        BookingMessage ownMessage = BookingMessage.builder()
                .id(2L)
                .booking(booking)
                .clientMessageId("c1")
                .fromRole("customer")
                .kind("text")
                .body("ozum")
                .delivery("sent")
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageIdIn(5L, List.of("b1", "c1")))
                .thenReturn(List.of(branchMessage, ownMessage));

        service.ownerRead(42L, "5", ChatReadRequest.builder().clientMessageIds(List.of("b1", "c1")).build());

        assertEquals("seen", branchMessage.getDelivery());
        assertEquals("sent", ownMessage.getDelivery());
    }

    @Test
    void audioMessageUsesProbeDurationWhenClientDisagrees() {
        Booking booking = Booking.builder().id(5L).status("pending").customerUserId(42L).build();
        BookingChatUpload upload = BookingChatUpload.builder()
                .publicId("upl_audio")
                .kind("audio")
                .fileName("6f1c9a20-1111-4111-8111-111111111111.m4a")
                .contentType("audio/mp4")
                .sizeBytes(1200L)
                .durationMs(12_000L)
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c-audio")).thenReturn(Optional.empty());
        when(uploadRepository.findByBooking_IdAndPublicId(5L, "upl_audio")).thenReturn(Optional.of(upload));
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage row = inv.getArgument(0);
            row.setId(21L);
            return row;
        });
        when(chatLiveService.hasPeerListener(5L, "customer")).thenReturn(true);

        var view = service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c-audio")
                .kind("audio")
                .uploadId("upl_audio")
                .fileName("voice-from-user.mp3")
                .durationMs(1_000L)
                .build());

        ArgumentCaptor<BookingMessage> saved = ArgumentCaptor.forClass(BookingMessage.class);
        verify(messageRepository).save(saved.capture());
        assertEquals("audio", saved.getValue().getKind());
        assertEquals(12_000L, saved.getValue().getDurationMs());
        assertEquals("6f1c9a20-1111-4111-8111-111111111111.m4a", saved.getValue().getFileName());
        assertEquals("audio/mp4", saved.getValue().getContentType());
        ChatAttachmentView attachment = (ChatAttachmentView) view.getAttachment();
        assertEquals(12_000L, attachment.getDurationMs());
        assertEquals("audio/mp4", attachment.getMime());
        assertEquals("audio", attachment.getKind());
        verify(chatLiveService).publishNewMessageAfterCommit(org.mockito.ArgumentMatchers.eq(5L), any());
    }

    private static Booking pendingBooking(Branch branch) {
        return Booking.builder()
                .id(5L)
                .status("pending")
                .customerUserId(42L)
                .branch(branch)
                .build();
    }

    private static ChatSendRequest text(String clientMessageId, String text) {
        return ChatSendRequest.builder()
                .clientMessageId(clientMessageId)
                .kind("text")
                .text(text)
                .build();
    }

    @Test
    void replyKeepsKindAndQuotesTheSameBookingMessage() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = Booking.builder()
                .id(5L)
                .status("pending")
                .customerUserId(42L)
                .branch(branch)
                .build();
        BookingMessage parent = BookingMessage.builder()
                .id(9L)
                .booking(booking)
                .fromRole("branch")
                .kind("text")
                .body("əvvəlki mesaj")
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c2")).thenReturn(Optional.empty());
        when(messageRepository.findByIdAndBooking_Id(9L, 5L)).thenReturn(Optional.of(parent));
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            m.setId(101L);
            return m;
        });

        var view = service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c2")
                .kind("text")
                .text("cavab")
                .repliedMessageId(9L)
                .build());

        ArgumentCaptor<BookingMessage> saved = ArgumentCaptor.forClass(BookingMessage.class);
        verify(messageRepository).save(saved.capture());
        assertEquals(9L, saved.getValue().getReplyToMessageId());
        assertEquals("text", view.getKind());
        assertEquals("9", view.getRepliedMessageId());
        assertEquals("əvvəlki mesaj", view.getReplyTo().getText());
        assertEquals("branch", view.getReplyTo().getFromRole());
    }

    @Test
    void replyToAnotherBookingIsRejected() {
        Booking booking = Booking.builder().id(5L).status("pending").customerUserId(42L).build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c3")).thenReturn(Optional.empty());
        when(messageRepository.findByIdAndBooking_Id(77L, 5L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c3")
                .kind("text")
                .text("cavab")
                .repliedMessageId(77L)
                .build()));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void plainMessageHasNoReply() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = Booking.builder()
                .id(5L)
                .status("pending")
                .customerUserId(42L)
                .branch(branch)
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c4")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            m.setId(102L);
            return m;
        });

        var view = service.ownerSend(42L, "5", text("c4", "salam"));

        assertNull(view.getRepliedMessageId());
        assertNull(view.getReplyTo());
    }

    @Test
    void ownerDirectSendWritesOnTheConversation() {
        Branch branch = Branch.builder().id(9L).name("Nizami").active(true).build();
        when(branchRepository.findById(9L)).thenReturn(Optional.of(branch));
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(BranchDirectConversation.class))).thenAnswer(inv -> {
            BranchDirectConversation row = inv.getArgument(0);
            row.setId(70L);
            return row;
        });
        when(messageRepository.findThreadByClientId(9L, 42L, "c1")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage message = inv.getArgument(0);
            message.setId(100L);
            return message;
        });

        var view = service.ownerDirectSend(42L, 9L, ChatSendRequest.builder()
                .clientMessageId("c1")
                .kind("text")
                .text("Salam")
                .build());

        ArgumentCaptor<BookingMessage> saved = ArgumentCaptor.forClass(BookingMessage.class);
        verify(messageRepository).save(saved.capture());
        assertNull(saved.getValue().getBooking());
        assertEquals(70L, saved.getValue().getConversation().getId());
        assertEquals("customer", saved.getValue().getFromRole());
        assertEquals("100", view.getServerId());
        verify(chatLiveService).publishDirectNewMessageAfterCommit(
                org.mockito.ArgumentMatchers.eq(70L), org.mockito.ArgumentMatchers.eq(9L), any());
        verify(chatLiveService, never()).publishNewMessageAfterCommit(any(), any());
        verify(bookingPushService, never()).chatNewMessage(any(), any(), any());
        verify(bookingPushService, never()).chatNewDirectMessage(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ownerDeleteRemovesOwnTextAndPublishes() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        BookingMessage own = BookingMessage.builder()
                .id(100L)
                .booking(booking)
                .clientMessageId("c1")
                .fromRole("customer")
                .authorUserId(42L)
                .kind("text")
                .body("salam")
                .delivery("sent")
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 100L)).thenReturn(Optional.of(own));

        service.ownerDelete(42L, "5", 100L);

        verify(messageRepository).delete(own);
        verify(uploadRepository, never()).delete(any());
        verify(chatLiveService).publishDeletedAfterCommit(5L, "c1", "100");
        verify(staffBookingLiveService).publishChatAfterCommit(
                org.mockito.ArgumentMatchers.eq(9L),
                org.mockito.ArgumentMatchers.eq(5L),
                org.mockito.ArgumentMatchers.eq("customer"),
                nullable(com.carland.carland_service.dto.booking.StaffChatBookingContext.class),
                org.mockito.ArgumentMatchers.eq(0));
    }

    @Test
    void ownerDeleteRemovesUploadOfOwnImage() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        BookingMessage own = BookingMessage.builder()
                .id(101L)
                .booking(booking)
                .clientMessageId("c-img")
                .fromRole("customer")
                .authorUserId(42L)
                .kind("image")
                .uploadId("upl_1")
                .body("")
                .delivery("sent")
                .build();
        BookingChatUpload upload = BookingChatUpload.builder()
                .id(3L)
                .publicId("upl_1")
                .messageId(101L)
                .kind("image")
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 101L)).thenReturn(Optional.of(own));
        when(uploadRepository.findByBooking_IdAndPublicId(5L, "upl_1")).thenReturn(Optional.of(upload));

        service.ownerDelete(42L, "5", 101L);

        verify(uploadRepository).delete(upload);
        verify(messageRepository).delete(own);
        verify(chatLiveService).publishDeletedAfterCommit(5L, "c-img", "101");
    }

    @Test
    void ownerCannotDeleteBranchMessage() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        BookingMessage branchMessage = BookingMessage.builder()
                .id(11L)
                .booking(booking)
                .clientMessageId("b1")
                .fromRole("branch")
                .authorUserId(8L)
                .kind("text")
                .body("Salam")
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 11L)).thenReturn(Optional.of(branchMessage));

        assertThrows(ForbiddenException.class, () -> service.ownerDelete(42L, "5", 11L));
        verify(messageRepository, never()).delete(any());
        verify(chatLiveService, never()).publishDeletedAfterCommit(any(), any(), any());
    }

    @Test
    void ownerCannotDeleteTimeProposal() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        BookingMessage proposal = BookingMessage.builder()
                .id(12L)
                .booking(booking)
                .clientMessageId("tp1")
                .fromRole("customer")
                .authorUserId(42L)
                .kind("time_proposal")
                .proposalId(4L)
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 12L)).thenReturn(Optional.of(proposal));

        assertThrows(ConflictException.class, () -> service.ownerDelete(42L, "5", 12L));
        verify(messageRepository, never()).delete(any());
    }

    @Test
    void ownerDeleteMissingMessageIsNotFound() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.ownerDelete(42L, "5", 404L));
        verify(messageRepository, never()).delete(any());
    }

    @Test
    void ownerDirectDeleteRemovesOwnMessage() {
        Branch branch = Branch.builder().id(9L).active(true).build();
        BranchDirectConversation conversation = BranchDirectConversation.builder()
                .id(70L)
                .branch(branch)
                .customerUserId(42L)
                .build();
        BookingMessage own = BookingMessage.builder()
                .id(200L)
                .conversation(conversation)
                .clientMessageId("d1")
                .fromRole("customer")
                .authorUserId(42L)
                .kind("text")
                .body("salam")
                .build();
        when(branchRepository.findById(9L)).thenReturn(Optional.of(branch));
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.of(conversation));
        when(messageRepository.findThreadById(9L, 42L, 200L)).thenReturn(Optional.of(own));

        service.ownerDirectDelete(42L, 9L, 200L);

        verify(messageRepository).delete(own);
        verify(chatLiveService).publishDirectDeletedAfterCommit(70L, 9L, "d1", "200");
        verify(staffBookingLiveService).publishDirectChatAfterCommit(9L, 70L, "customer");
    }

    @Test
    void staffDeleteRemovesOwnBranchMessage() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = pendingBooking(branch);
        BookingStaff staff = BookingStaff.builder().id(1L).userId(8L).build();
        BookingMessage own = BookingMessage.builder()
                .id(11L)
                .booking(booking)
                .clientMessageId("b1")
                .fromRole("branch")
                .authorUserId(8L)
                .kind("text")
                .body("Salam")
                .build();
        when(bookingStaffAccess.requireStaff(8L, false, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 9L, "az")).thenReturn(branch);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findThreadById(9L, 42L, 11L)).thenReturn(Optional.of(own));

        service.staffDelete(8L, false, 5L, 11L, "az");

        verify(messageRepository).delete(own);
        verify(chatLiveService).publishDeletedAfterCommit(5L, "b1", "11");
    }

    @Test
    void ownerHideChatMarksConversationWithoutDeletingMessages() {
        Branch branch = Branch.builder().id(9L).active(true).build();
        BranchDirectConversation conversation = BranchDirectConversation.builder()
                .id(70L)
                .branch(branch)
                .customerUserId(42L)
                .build();
        when(branchRepository.findById(9L)).thenReturn(Optional.of(branch));
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.of(conversation));

        service.ownerHideChat(42L, 9L);

        ArgumentCaptor<BranchDirectConversation> saved = ArgumentCaptor.forClass(BranchDirectConversation.class);
        verify(conversationRepository).save(saved.capture());
        assertEquals(70L, saved.getValue().getId());
        org.junit.jupiter.api.Assertions.assertNotNull(saved.getValue().getCustomerHiddenAt());
        verify(messageRepository, never()).delete(any());
        verify(staffBookingLiveService, never()).publishDirectChatAfterCommit(any(), any(), any());
        verify(staffBookingLiveService, never()).publishChatAfterCommit(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void ownerHideChatCreatesConversationWhenOnlyBookingMessagesExist() {
        Branch branch = Branch.builder().id(9L).active(true).build();
        BookingMessage existing = BookingMessage.builder().id(100L).build();
        when(branchRepository.findById(9L)).thenReturn(Optional.of(branch));
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.empty());
        when(messageRepository.findLatestThread(org.mockito.ArgumentMatchers.eq(9L),
                org.mockito.ArgumentMatchers.eq(42L), any())).thenReturn(List.of(existing));
        when(branchRepository.getReferenceById(9L)).thenReturn(branch);
        when(conversationRepository.save(any(BranchDirectConversation.class))).thenAnswer(inv -> {
            BranchDirectConversation row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(70L);
            }
            return row;
        });

        service.ownerHideChat(42L, 9L);

        ArgumentCaptor<BranchDirectConversation> saved = ArgumentCaptor.forClass(BranchDirectConversation.class);
        verify(conversationRepository, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        BranchDirectConversation last = saved.getValue();
        org.junit.jupiter.api.Assertions.assertNotNull(last.getCustomerHiddenAt());
        verify(messageRepository, never()).delete(any());
    }

    @Test
    void ownerHideMissingChatIsNotFound() {
        Branch branch = Branch.builder().id(9L).active(true).build();
        when(branchRepository.findById(9L)).thenReturn(Optional.of(branch));
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.empty());
        when(messageRepository.findLatestThread(org.mockito.ArgumentMatchers.eq(9L),
                org.mockito.ArgumentMatchers.eq(42L), any())).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.ownerHideChat(42L, 9L));
        verify(conversationRepository, never()).save(any());
    }

    @Test
    void ownerSendRevealsHiddenChat() {
        Branch branch = Branch.builder().id(9L).build();
        Booking booking = Booking.builder()
                .id(5L)
                .status("pending")
                .customerUserId(42L)
                .branch(branch)
                .build();
        BranchDirectConversation conversation = BranchDirectConversation.builder()
                .id(70L)
                .branch(branch)
                .customerUserId(42L)
                .customerHiddenAt(OffsetDateTime.parse("2026-12-23T10:00:00Z"))
                .build();
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(messageRepository.findByBooking_IdAndClientMessageId(5L, "c2")).thenReturn(Optional.empty());
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            m.setId(101L);
            return m;
        });
        when(conversationRepository.findByBranch_IdAndCustomerUserId(9L, 42L)).thenReturn(Optional.of(conversation));

        service.ownerSend(42L, "5", ChatSendRequest.builder()
                .clientMessageId("c2")
                .kind("text")
                .text("yine")
                .build());

        ArgumentCaptor<BranchDirectConversation> saved = ArgumentCaptor.forClass(BranchDirectConversation.class);
        verify(conversationRepository).save(saved.capture());
        assertNull(saved.getValue().getCustomerHiddenAt());
    }

    @Test
    void stampUtcUsesZulu() {
        OffsetDateTime at = OffsetDateTime.parse("2026-11-13T12:01:02.345+04:00");
        assertEquals("2026-11-13T08:01:02.345Z", BookingChatService.stampUtc(at));
    }
}
