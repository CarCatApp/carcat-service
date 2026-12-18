package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
