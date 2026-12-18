package com.carland.carland_service.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.OffsetDateTime;

/**
 * tr: Booking sohbeti (CRCT-286). Metin + resim/belge/ses.
 * en: Booking chat (CRCT-286). Text + image/file/audio.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(
        name = "booking_messages",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_booking_messages_client",
                        columnNames = {"booking_id", "client_message_id"}),
                @UniqueConstraint(
                        name = "uk_booking_messages_direct_client",
                        columnNames = {"conversation_id", "client_message_id"})
        },
        indexes = {
                @Index(name = "idx_booking_messages_booking_created", columnList = "booking_id, created_at, id"),
                @Index(name = "idx_booking_messages_direct_created", columnList = "conversation_id, created_at, id")
        }
)
public class BookingMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    /**
     * tr: Rezervasyon sohbetinde dolu. Birbaşa konuşmada boş. İkisi birden dolu yazılmaz.
     * en: Set on a booking thread. Empty on a direct thread. Both are not stored together.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    BranchDirectConversation conversation;

    /** Client UUID / timestamp_seq — idempotent send. Legacy rows may be null. */
    @Column(name = "client_message_id", length = 64)
    String clientMessageId;

    /** customer | branch | system */
    @Column(name = "from_role", nullable = false, length = 16)
    String fromRole;

    /** Writer user id when customer/branch; null for system. */
    @Column(name = "author_user_id")
    Long authorUserId;

    /** text | image | file | audio | time_proposal | system */
    @Column(nullable = false, length = 16)
    @Builder.Default
    String kind = "text";

    /** Text body; for media may be empty or caption. */
    @Column(length = 2000)
    String body;

    /** booking_chat_uploads.public_id when kind is image|file|audio */
    @Column(name = "upload_id", length = 40)
    String uploadId;

    @Column(name = "file_name", length = 255)
    String fileName;

    @Column(name = "content_type", length = 120)
    String contentType;

    @Column(name = "size_bytes")
    Long sizeBytes;

    /** Ses süresi. Client ffprobe ile uyuşmazsa ffprobe değeri yazılır. */
    @Column(name = "duration_ms")
    Long durationMs;

    Integer width;
    Integer height;

    /** Saat teklifi. Kart bu alanlardan çizilir. */
    @Column(name = "proposal_id")
    Long proposalId;

    @Column(name = "proposal_status", length = 16)
    String proposalStatus;

    @Column(name = "offer_from", length = 8)
    String offerFrom;

    @Column(name = "offer_to", length = 8)
    String offerTo;

    @Column(name = "offer_day", length = 8)
    String offerDay;

    /**
     * tr: Cavab verilən mesaj. Boşdursa adi mesajdır. Başqa rezervasiyanın id-si yazılmır.
     * en: The message this one answers. Empty means a normal message. Another booking's id is not stored.
     */
    @Column(name = "reply_to_message_id")
    Long replyToMessageId;

    /** sent | delivered | seen */
    @Column(nullable = false, length = 16)
    @Builder.Default
    String delivery = "sent";

    @Builder.Default
    @Column(nullable = false)
    Boolean rebook = false;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
        if (kind == null || kind.isBlank()) {
            kind = "text";
        }
        if (delivery == null || delivery.isBlank()) {
            delivery = "sent";
        }
        if (rebook == null) {
            rebook = false;
        }
        if (body == null) {
            body = "";
        }
    }
}
