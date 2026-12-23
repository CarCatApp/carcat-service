package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.FieldDefaults;

import java.time.OffsetDateTime;

import static lombok.AccessLevel.PRIVATE;

/**
 * tr: Şube ile müşteri arasındaki rezervasyonsuz konuşma. Bir çiftte bir satır.
 * en: Booking-less thread between a branch and a customer. One row per pair.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = PRIVATE)
@Table(
        name = "branch_direct_conversations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_direct_conv_branch_customer",
                columnNames = {"branch_id", "customer_user_id"}),
        indexes = @Index(name = "idx_direct_conv_branch", columnList = "branch_id")
)
public class BranchDirectConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false,
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    Branch branch;

    @Column(name = "customer_user_id", nullable = false)
    Long customerUserId;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime createdAt;

    /**
     * tr: Müşteri sohbeti listeden sildi. Partner tarafı ve mesajlar durur. Yeni mesajda boşalır.
     * en: Customer removed the chat from their list. Partner side and messages stay. Cleared on a new message.
     */
    @Column(name = "customer_hidden_at", columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime customerHiddenAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }
}
