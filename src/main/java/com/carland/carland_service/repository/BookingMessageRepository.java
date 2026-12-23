package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingMessageRepository extends JpaRepository<BookingMessage, Long> {

    List<BookingMessage> findByBooking_IdOrderByCreatedAtAsc(Long bookingId);

    Optional<BookingMessage> findByBooking_IdAndClientMessageId(Long bookingId, String clientMessageId);

    Optional<BookingMessage> findByIdAndBooking_Id(Long id, Long bookingId);

    List<BookingMessage> findByBooking_IdAndIdIn(Long bookingId, Collection<Long> ids);

    List<BookingMessage> findByBooking_IdAndClientMessageIdIn(Long bookingId, Collection<String> clientMessageIds);

    Optional<BookingMessage> findByConversation_IdAndClientMessageId(Long conversationId, String clientMessageId);

    Optional<BookingMessage> findByIdAndConversation_Id(Long id, Long conversationId);

    List<BookingMessage> findByConversation_IdAndIdIn(Long conversationId, Collection<Long> ids);

    List<BookingMessage> findByConversation_IdAndClientMessageIdIn(Long conversationId, Collection<String> clientMessageIds);

    List<BookingMessage> findByConversation_IdAndFromRoleNotAndDelivery(
            Long conversationId, String fromRole, String delivery);

    @Query("""
            select m from BookingMessage m
            where m.conversation.id = :conversationId
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findLatestDirect(@Param("conversationId") Long conversationId, Pageable pageable);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where (b.branch.id = :branchId and b.customerUserId = :customerUserId)
               or (c.branch.id = :branchId and c.customerUserId = :customerUserId)
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findLatestThread(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            Pageable pageable);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
              and (m.createdAt < :createdAt
                   or (m.createdAt = :createdAt and m.id < :id))
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findOlderThread(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("createdAt") OffsetDateTime createdAt,
            @Param("id") Long id,
            Pageable pageable);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where m.id in :ids
              and ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
            """)
    List<BookingMessage> findThreadByIds(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("ids") Collection<Long> ids);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where m.id = :id
              and ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
            """)
    Optional<BookingMessage> findThreadById(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("id") Long id);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where m.clientMessageId = :clientMessageId
              and ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
            """)
    Optional<BookingMessage> findThreadByClientId(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("clientMessageId") String clientMessageId);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where m.clientMessageId in :ids
              and ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
            """)
    List<BookingMessage> findThreadByClientIds(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("ids") Collection<String> ids);

    @Query("""
            select m from BookingMessage m
            left join m.booking b
            left join m.conversation c
            where m.fromRole <> :viewerRole
              and m.delivery = :delivery
              and ((b.branch.id = :branchId and b.customerUserId = :customerUserId)
                or (c.branch.id = :branchId and c.customerUserId = :customerUserId))
            """)
    List<BookingMessage> findThreadPending(
            @Param("branchId") Long branchId,
            @Param("customerUserId") Long customerUserId,
            @Param("viewerRole") String viewerRole,
            @Param("delivery") String delivery);

    @Modifying
    @Query(value = """
            delete from booking_chat_uploads u
            where u.created_at < :cutoff
               or u.message_id in (select m.id from booking_messages m where m.created_at < :cutoff)
            """, nativeQuery = true)
    int deleteUploadsOlderThan(@Param("cutoff") OffsetDateTime cutoff);

    @Modifying
    @Query("delete from BookingMessage m where m.createdAt < :cutoff")
    int deleteMessagesOlderThan(@Param("cutoff") OffsetDateTime cutoff);

    @Query("""
            select m from BookingMessage m
            where m.conversation.id = :conversationId
              and (m.createdAt < :createdAt
                   or (m.createdAt = :createdAt and m.id < :id))
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findOlderDirect(
            @Param("conversationId") Long conversationId,
            @Param("createdAt") OffsetDateTime createdAt,
            @Param("id") Long id,
            Pageable pageable);

    List<BookingMessage> findByBooking_IdAndFromRoleNotAndDelivery(
            Long bookingId, String fromRole, String delivery);

    /**
     * tr: Şubenin yazdığı ve müşterinin henüz seen yapmadığı mesajlar. Müşteri ve sistem satırı sayılmaz.
     * en: Branch messages the customer has not marked seen. Customer and system rows are excluded.
     */
    @Query("""
            select count(m)
            from BookingMessage m
            where m.booking.id = :bookingId
              and m.fromRole = 'branch'
              and m.delivery <> 'seen'
            """)
    long countBranchUnread(@Param("bookingId") Long bookingId);

    /**
     * tr: Liste sayfası için aynı sayım, rezervasyon id → adet.
     * en: The same count for a list page, booking id to total.
     */
    @Query("""
            select m.booking.id, count(m)
            from BookingMessage m
            where m.booking.id in :ids
              and m.fromRole = 'branch'
              and m.delivery <> 'seen'
            group by m.booking.id
            """)
    List<Object[]> countBranchUnreadByBookingId(@Param("ids") Collection<Long> ids);

    @Query("""
            select m from BookingMessage m
            where m.booking.id = :bookingId
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findLatest(@Param("bookingId") Long bookingId, Pageable pageable);

    @Query("""
            select m from BookingMessage m
            where m.booking.id = :bookingId
              and (m.createdAt < :createdAt
                   or (m.createdAt = :createdAt and m.id < :id))
            order by m.createdAt desc, m.id desc
            """)
    List<BookingMessage> findOlderThan(
            @Param("bookingId") Long bookingId,
            @Param("createdAt") OffsetDateTime createdAt,
            @Param("id") Long id,
            Pageable pageable);

    /**
     * tr: Şubedeki sohbeti olan rezervasyonlar. Son mesaj + müşterinin görülmemiş sayısı.
     * en: Bookings of a branch that already have a chat. Last message + customer's unseen count.
     */
    @Query(value = """
            select b.id,
                   b.ref,
                   b.branch_id,
                   br.name,
                   b.customer_user_id,
                   c.name,
                   c.surname,
                   c.phone_number,
                   lm.created_at,
                   lm.from_role,
                   lm.kind,
                   lm.body,
                   (select count(*)
                    from booking_messages u
                    where u.booking_id = b.id
                      and u.from_role = 'customer'
                      and u.delivery <> 'seen')
            from bookings b
            join branches br on br.id = b.branch_id
            join (
                select distinct on (m.booking_id)
                       m.booking_id,
                       m.created_at,
                       m.from_role,
                       m.kind,
                       m.body
                from booking_messages m
                order by m.booking_id, m.created_at desc, m.id desc
            ) lm on lm.booking_id = b.id
            left join customers c on c.user_id = b.customer_user_id
            where b.branch_id = :branchId
            """, nativeQuery = true)
    List<Object[]> summarizeForBranch(@Param("branchId") Long branchId);

    /**
     * tr: Şubedeki birbaşa konuşmalar. Son mesajı olanlar. Rezervasyon satırı karışmaz.
     * en: Direct threads of a branch. Only those that already have a message. Booking rows stay out.
     */
    @Query(value = """
            select c.id,
                   c.branch_id,
                   br.name,
                   c.customer_user_id,
                   cu.name,
                   cu.surname,
                   cu.phone_number,
                   lm.created_at,
                   lm.from_role,
                   lm.kind,
                   lm.body,
                   (select count(*)
                    from booking_messages u
                    where u.conversation_id = c.id
                      and u.from_role = 'customer'
                      and u.delivery <> 'seen')
            from branch_direct_conversations c
            join branches br on br.id = c.branch_id
            join (
                select distinct on (m.conversation_id)
                       m.conversation_id,
                       m.created_at,
                       m.from_role,
                       m.kind,
                       m.body
                from booking_messages m
                where m.conversation_id is not null
                order by m.conversation_id, m.created_at desc, m.id desc
            ) lm on lm.conversation_id = c.id
            left join customers cu on cu.user_id = c.customer_user_id
            where c.branch_id = :branchId
            """, nativeQuery = true)
    List<Object[]> summarizeDirectForBranch(@Param("branchId") Long branchId);

    /**
     * tr: Şubedeki tek müşteri sohbeti. Rezervasyon mesajı ve birbaşa mesaj aynı satırda.
     * en: One customer thread per branch. Booking messages and direct messages share the row.
     */
    @Query(value = """
            with scoped as (
                select m.id,
                       m.created_at,
                       m.from_role,
                       m.kind,
                       m.body,
                       m.delivery,
                       coalesce(c.customer_user_id, b.customer_user_id) as customer_user_id
                from booking_messages m
                left join branch_direct_conversations c on c.id = m.conversation_id
                left join bookings b on b.id = m.booking_id
                where coalesce(c.branch_id, b.branch_id) = :branchId
                  and coalesce(c.customer_user_id, b.customer_user_id) is not null
            )
            select x.customer_user_id,
                   conv.id,
                   br.id,
                   br.name,
                   cu.name,
                   cu.surname,
                   cu.phone_number,
                   lm.created_at,
                   lm.from_role,
                   lm.kind,
                   lm.body,
                   x.unread
            from (
                select customer_user_id,
                       count(*) filter (where from_role = 'customer' and delivery <> 'seen') as unread
                from scoped
                group by customer_user_id
            ) x
            join lateral (
                select s.created_at, s.from_role, s.kind, s.body
                from scoped s
                where s.customer_user_id = x.customer_user_id
                order by s.created_at desc, s.id desc
                limit 1
            ) lm on true
            join branches br on br.id = :branchId
            left join customers cu on cu.user_id = x.customer_user_id
            left join branch_direct_conversations conv
                   on conv.branch_id = :branchId
                  and conv.customer_user_id = x.customer_user_id
            """, nativeQuery = true)
    List<Object[]> summarizeCustomersForBranch(@Param("branchId") Long branchId);

    /**
     * tr: Müşterinin şube sohbetleri. Her şube bir satır.
     * en: The customer's branch chats. One row per branch.
     */
    @Query(value = """
            with scoped as (
                select m.id,
                       m.created_at,
                       m.from_role,
                       m.kind,
                       m.body,
                       m.delivery,
                       coalesce(c.branch_id, b.branch_id) as branch_id
                from booking_messages m
                left join branch_direct_conversations c on c.id = m.conversation_id
                left join bookings b on b.id = m.booking_id
                where coalesce(c.customer_user_id, b.customer_user_id) = :customerUserId
                  and coalesce(c.branch_id, b.branch_id) is not null
            )
            select x.branch_id,
                   br.name,
                   conv.id,
                   lm.created_at,
                   lm.from_role,
                   lm.kind,
                   lm.body,
                   x.unread
            from (
                select branch_id,
                       count(*) filter (where from_role = 'branch' and delivery <> 'seen') as unread
                from scoped
                group by branch_id
            ) x
            join lateral (
                select s.created_at, s.from_role, s.kind, s.body
                from scoped s
                where s.branch_id = x.branch_id
                order by s.created_at desc, s.id desc
                limit 1
            ) lm on true
            join branches br on br.id = x.branch_id
            left join branch_direct_conversations conv
                   on conv.branch_id = x.branch_id
                  and conv.customer_user_id = :customerUserId
            where conv.customer_hidden_at is null
            order by lm.created_at desc
            """, nativeQuery = true)
    List<Object[]> summarizeForCustomer(@Param("customerUserId") Long customerUserId);

    /**
     * tr: Super admin sohbet listesi. allBranches=1 bütün filiallar. Boş IN listesi -1 ile dolar.
     * en: Super-admin chat list. allBranches=1 is every branch. An empty IN list is filled with -1.
     */
    String ADMIN_INBOX_FROM = """
            from bookings b
            join branches br on br.id = b.branch_id
            join partners p on p.id = br.partner_id
            join (
                select distinct on (m.booking_id)
                       m.booking_id,
                       m.created_at,
                       m.kind,
                       m.body
                from booking_messages m
                order by m.booking_id, m.created_at desc, m.id desc
            ) lm on lm.booking_id = b.id
            left join customers c on c.user_id = b.customer_user_id
            where (:allBranches = 1 or b.branch_id in (:branchIds))
              and (:allPartners = 1 or p.id in (:partnerIds))
              and (
                    :q = ''
                    or lower(coalesce(c.name, '')) like concat('%', :q, '%')
                    or lower(coalesce(c.surname, '')) like concat('%', :q, '%')
                    or lower(coalesce(b.ref, '')) like concat('%', :q, '%')
                    or lower(coalesce(b.vin, '')) like concat('%', :q, '%')
                    or lower(coalesce(lm.body, '')) like concat('%', :q, '%')
                    or lower(replace(replace(coalesce(c.phone_number, ''), '-', ''), ' ', '')) like concat('%', :qPhone, '%')
                  )
            """;

    @Query(
            value = """
                    select b.id,
                           b.ref,
                           p.name,
                           br.name,
                           c.name,
                           c.surname,
                           c.phone_number,
                           lm.created_at,
                           lm.kind,
                           lm.body,
                           (select count(*)
                            from booking_messages u
                            where u.booking_id = b.id
                              and u.from_role = 'customer'
                              and u.delivery <> 'seen') as unread
                    """ + ADMIN_INBOX_FROM + """
                    order by unread desc, lm.created_at desc, b.id desc
                    """,
            countQuery = "select count(*) " + ADMIN_INBOX_FROM,
            nativeQuery = true)
    Page<Object[]> searchAdminInbox(
            @Param("allBranches") int allBranches,
            @Param("branchIds") Collection<Long> branchIds,
            @Param("allPartners") int allPartners,
            @Param("partnerIds") Collection<Long> partnerIds,
            @Param("q") String q,
            @Param("qPhone") String qPhone,
            Pageable pageable);
}
