package com.carland.carland_service.repository;

import com.carland.carland_service.dto.booking.ChatActiveBooking;
import com.carland.carland_service.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

    long countByRange_RangeIdAndStatusIn(Long rangeId, Collection<String> statuses);

    long countByRange_RangeIdAndStatusInAndIdNot(Long rangeId, Collection<String> statuses, Long id);

    boolean existsByCarIdAndRange_RangeIdAndStatusIn(Long carId, Long rangeId, Collection<String> statuses);

    boolean existsByCarIdAndRange_RangeIdAndStatusInAndIdNot(
            Long carId, Long rangeId, Collection<String> statuses, Long id);

    @Query("select b.range.rangeId from Booking b where b.carId = :carId and b.status in :statuses")
    List<Long> findRangeIdsByCarIdAndStatusIn(
            @Param("carId") Long carId, @Param("statuses") Collection<String> statuses);

    boolean existsByRef(String ref);

    /**
     * tr: Eyni şöbə, eyni VIN, eyni təqvim günü.
     * en: Same branch, same VIN, same calendar day.
     */
    @Query("""
            select b from Booking b
            join fetch b.range r
            join fetch r.calendar c
            where b.branch.id = :branchId
              and upper(trim(b.vin)) = upper(trim(:vin))
              and c.day = :day
            """)
    List<Booking> findByBranchVinAndDay(
            @Param("branchId") Long branchId,
            @Param("vin") String vin,
            @Param("day") LocalDate day);

    boolean existsByCustomerUserIdAndBranch_Id(Long customerUserId, Long branchId);

    /** tr: Müşterinin ilk randevu anı. / en: The customer's earliest booking instant. */
    @Query("SELECT MIN(b.createdAt) FROM Booking b WHERE b.customerUserId = :userId")
    java.time.OffsetDateTime findEarliestCreatedAtByCustomer(@Param("userId") Long userId);

    boolean existsByCustomerUserIdAndBranch_Partner_Id(Long customerUserId, Long partnerId);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    Optional<Booking> findByRef(String ref);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Override
    Optional<Booking> findById(Long id);

    /**
     * tr: Partner siyahısı. staff_hidden null və ya false görünür; true gizlidir.
     * en: Partner list. staff_hidden null or false is visible; true is hidden.
     */
    @Query(
            value = """
                    select b from Booking b
                    where b.branch.id = :branchId
                      and b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.id = :branchId
                      and b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                    """
    )
    Page<Booking> findByBranch_IdAndStatusOrderByCreatedAtDesc(
            @Param("branchId") Long branchId, @Param("status") String status, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = """
                    select b from Booking b
                    where b.branch.id = :branchId
                      and b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.id = :branchId
                      and b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                    """
    )
    Page<Booking> findByBranch_IdAndStatusInOrderByCreatedAtDesc(
            @Param("branchId") Long branchId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    @Query(
            value = """
                    select b from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                    """
    )
    Page<Booking> findByBranch_Partner_IdAndStatusOrderByCreatedAtDesc(
            @Param("partnerId") Long partnerId, @Param("status") String status, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = """
                    select b from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                    """
    )
    Page<Booking> findByBranch_Partner_IdAndStatusInOrderByCreatedAtDesc(
            @Param("partnerId") Long partnerId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    /**
     * tr: Head admin tahtası. Aktif şube ve aktif partner. Gizli satır yok.
     * en: Head-admin board. Active branch and active partner. Hidden rows stay out.
     */
    @Query(
            value = """
                    select b from Booking b
                    where b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                      and (b.branch.active is null or b.branch.active = true)
                      and (b.branch.partner.active is null or b.branch.partner.active = true)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.status = :status
                      and (b.staffHidden is null or b.staffHidden = false)
                      and (b.branch.active is null or b.branch.active = true)
                      and (b.branch.partner.active is null or b.branch.partner.active = true)
                    """
    )
    Page<Booking> findVisibleOnActiveBranchesAndStatus(
            @Param("status") String status, Pageable pageable);

    @Query(
            value = """
                    select b from Booking b
                    where b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                      and (b.branch.active is null or b.branch.active = true)
                      and (b.branch.partner.active is null or b.branch.partner.active = true)
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.status in :statuses
                      and (b.staffHidden is null or b.staffHidden = false)
                      and (b.branch.active is null or b.branch.active = true)
                      and (b.branch.partner.active is null or b.branch.partner.active = true)
                    """
    )
    Page<Booking> findVisibleOnActiveBranchesAndStatusIn(
            @Param("statuses") Collection<String> statuses, Pageable pageable);

    /**
     * tr: Head admin sayfası. Sıra randevu günü, sonra range başlangıcı. Criteria sort yok.
     * en: Head-admin page. Order is the appointment day, then the range start. No Criteria sort.
     */
    String HEAD_SCOPE = """
              and (b.branch.active is null or b.branch.active = true)
              and (b.branch.partner.active is null or b.branch.partner.active = true)
              and b.range.calendar.day >= :dayFrom
              and b.range.calendar.day <= :dayTo
              and (:vin = '' or lower(coalesce(b.vin, '')) like concat('%', :vin, '%'))
              and (:plate = '' or exists (
                    select c.carId from Car c
                    where c.carId = b.carId
                      and upper(function('replace', function('replace', function('replace', function('replace', coalesce(c.plateNumber, ''), '-', ''), ' ', ''), '.', ''), '\u00A0', ''))
                          like concat('%', :plate, '%')))
              and (:firstName = '' or exists (
                    select cu.userId from Customer cu
                    where cu.userId = b.customerUserId
                      and lower(coalesce(cu.name, '')) like concat('%', :firstName, '%')))
              and (:lastName = '' or exists (
                    select cu2.userId from Customer cu2
                    where cu2.userId = b.customerUserId
                      and lower(coalesce(cu2.surname, '')) like concat('%', :lastName, '%')))
              and (:phone = '' or exists (
                    select cu3.userId from Customer cu3
                    where cu3.userId = b.customerUserId
                      and lower(function('replace', function('replace', coalesce(cu3.phoneNumber, ''), '-', ''), ' ', ''))
                          like concat('%', :phone, '%')))
            """;

    String HEAD_WHERE = """
            where b.status in :statuses
              and (b.staffHidden is null or b.staffHidden = false)
            """ + HEAD_SCOPE;

    /** tr: Head adminin silinmiş (staff_hidden) sətirləri. en: Head-admin rows hidden from the partner list. */
    String HEAD_HIDDEN_WHERE = """
            where b.status in :statuses
              and b.staffHidden = true
            """ + HEAD_SCOPE;

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = "select b from Booking b " + HEAD_WHERE
                    + " order by b.range.calendar.day asc, b.range.start asc, b.id asc",
            countQuery = "select count(b) from Booking b " + HEAD_WHERE
    )
    Page<Booking> findHeadByDayAsc(
            @Param("statuses") Collection<String> statuses,
            @Param("dayFrom") LocalDate dayFrom,
            @Param("dayTo") LocalDate dayTo,
            @Param("vin") String vin,
            @Param("plate") String plate,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("phone") String phone,
            Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = "select b from Booking b " + HEAD_WHERE
                    + " order by b.range.calendar.day desc, b.range.start asc, b.id asc",
            countQuery = "select count(b) from Booking b " + HEAD_WHERE
    )
    Page<Booking> findHeadByDayDesc(
            @Param("statuses") Collection<String> statuses,
            @Param("dayFrom") LocalDate dayFrom,
            @Param("dayTo") LocalDate dayTo,
            @Param("vin") String vin,
            @Param("plate") String plate,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("phone") String phone,
            Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = "select b from Booking b " + HEAD_HIDDEN_WHERE
                    + " order by b.range.calendar.day desc, b.range.start asc, b.id asc",
            countQuery = "select count(b) from Booking b " + HEAD_HIDDEN_WHERE
    )
    Page<Booking> findHeadHiddenByDayDesc(
            @Param("statuses") Collection<String> statuses,
            @Param("dayFrom") LocalDate dayFrom,
            @Param("dayTo") LocalDate dayTo,
            @Param("vin") String vin,
            @Param("plate") String plate,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("phone") String phone,
            Pageable pageable);

    @Query("select count(b) from Booking b " + HEAD_WHERE)
    long countHead(
            @Param("statuses") Collection<String> statuses,
            @Param("dayFrom") LocalDate dayFrom,
            @Param("dayTo") LocalDate dayTo,
            @Param("vin") String vin,
            @Param("plate") String plate,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("phone") String phone);

    @Query("""
            select count(b) from Booking b
            where b.branch.id = :branchId
              and b.status in :statuses
              and (b.staffHidden is null or b.staffHidden = false)
            """)
    long countBranch(@Param("branchId") Long branchId, @Param("statuses") Collection<String> statuses);

    @Query("""
            select count(b) from Booking b
            where b.branch.partner.id = :partnerId
              and b.status in :statuses
              and (b.staffHidden is null or b.staffHidden = false)
            """)
    long countPartner(@Param("partnerId") Long partnerId, @Param("statuses") Collection<String> statuses);

    /** tr: Inbox badge sayaçları — 4 COUNT yerine tek GROUP BY. / en: Inbox badge counts — one GROUP BY instead of 4 COUNTs. */
    @Query("""
            select b.status, count(b) from Booking b
            where b.branch.id = :branchId
              and b.status in :statuses
              and (b.staffHidden is null or b.staffHidden = false)
            group by b.status
            """)
    List<Object[]> countBranchGroupedByStatus(
            @Param("branchId") Long branchId,
            @Param("statuses") Collection<String> statuses);

    @Query("""
            select b.status, count(b) from Booking b
            where b.branch.partner.id = :partnerId
              and b.status in :statuses
              and (b.staffHidden is null or b.staffHidden = false)
            group by b.status
            """)
    List<Object[]> countPartnerGroupedByStatus(
            @Param("partnerId") Long partnerId,
            @Param("statuses") Collection<String> statuses);

    /**
     * tr: Şube siyahısından gizlədilmiş sətirlər. Status eyni qalır.
     * en: Rows hidden from the branch list. Status stays the same.
     */
    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = """
                    select b from Booking b
                    where b.branch.id = :branchId
                      and b.status in :statuses
                      and b.staffHidden = true
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.id = :branchId
                      and b.status in :statuses
                      and b.staffHidden = true
                    """
    )
    Page<Booking> findHiddenByBranch_IdAndStatusIn(
            @Param("branchId") Long branchId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query(
            value = """
                    select b from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status in :statuses
                      and b.staffHidden = true
                    order by b.createdAt desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.branch.partner.id = :partnerId
                      and b.status in :statuses
                      and b.staffHidden = true
                    """
    )
    Page<Booking> findHiddenByBranch_Partner_IdAndStatusIn(
            @Param("partnerId") Long partnerId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    boolean existsByCustomerUserId(Long customerUserId);

    List<Booking> findByRange_RangeIdAndStatus(Long rangeId, String status);

    List<Booking> findByRange_RangeIdInAndStatusIn(Collection<Long> rangeIds, Collection<String> statuses);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    Page<Booking> findByCustomerUserId(Long customerUserId, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    Page<Booking> findByCustomerUserIdAndStatusIn(Long customerUserId, Collection<String> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    Page<Booking> findByCustomerUserIdAndCarId(Long customerUserId, Long carId, Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    Page<Booking> findByCustomerUserIdAndCarIdAndStatusIn(
            Long customerUserId, Long carId, Collection<String> statuses, Pageable pageable);

    /**
     * tr: Şube başına son kayıt: created_at en büyük, eşitlikte id en büyük. Sayfa bu küme üzerinde, created_at azalan.
     * en: Latest row per branch: max created_at, then max id. Page that set, created_at descending.
     */
    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.createdAt = (
                        select max(b2.createdAt) from Booking b2
                        where b2.customerUserId = :userId
                          and b2.branch.id = b.branch.id
                      )
                      and b.id = (
                        select max(b3.id) from Booking b3
                        where b3.customerUserId = :userId
                          and b3.branch.id = b.branch.id
                          and b3.createdAt = b.createdAt
                      )
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(distinct b.branch.id) from Booking b
                    where b.customerUserId = :userId
                    """
    )
    Page<Long> findLatestIdPerBranch(@Param("userId") Long userId, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                      and b.createdAt = (
                        select max(b2.createdAt) from Booking b2
                        where b2.customerUserId = :userId
                          and b2.branch.id = b.branch.id
                          and b2.carId = :carId
                      )
                      and b.id = (
                        select max(b3.id) from Booking b3
                        where b3.customerUserId = :userId
                          and b3.branch.id = b.branch.id
                          and b3.carId = :carId
                          and b3.createdAt = b.createdAt
                      )
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(distinct b.branch.id) from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                    """
    )
    Page<Long> findLatestIdPerBranchByCarId(
            @Param("userId") Long userId, @Param("carId") Long carId, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.status in :statuses
                      and b.createdAt = (
                        select max(b2.createdAt) from Booking b2
                        where b2.customerUserId = :userId
                          and b2.branch.id = b.branch.id
                          and b2.status in :statuses
                      )
                      and b.id = (
                        select max(b3.id) from Booking b3
                        where b3.customerUserId = :userId
                          and b3.branch.id = b.branch.id
                          and b3.status in :statuses
                          and b3.createdAt = b.createdAt
                      )
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(distinct b.branch.id) from Booking b
                    where b.customerUserId = :userId
                      and b.status in :statuses
                    """
    )
    Page<Long> findLatestIdPerBranchByStatusIn(
            @Param("userId") Long userId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                      and b.status in :statuses
                      and b.createdAt = (
                        select max(b2.createdAt) from Booking b2
                        where b2.customerUserId = :userId
                          and b2.branch.id = b.branch.id
                          and b2.carId = :carId
                          and b2.status in :statuses
                      )
                      and b.id = (
                        select max(b3.id) from Booking b3
                        where b3.customerUserId = :userId
                          and b3.branch.id = b.branch.id
                          and b3.carId = :carId
                          and b3.status in :statuses
                          and b3.createdAt = b.createdAt
                      )
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(distinct b.branch.id) from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                      and b.status in :statuses
                    """
    )
    Page<Long> findLatestIdPerBranchByCarIdAndStatusIn(
            @Param("userId") Long userId,
            @Param("carId") Long carId,
            @Param("statuses") Collection<String> statuses,
            Pageable pageable);

    /**
     * tr: purpose=all. Bütün kayıtlar, created_at azalan, eşitlikte id azalan.
     * en: purpose=all. Every row, created_at descending, then id descending.
     */
    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.customerUserId = :userId
                    """
    )
    Page<Long> findAllIds(@Param("userId") Long userId, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                    """
    )
    Page<Long> findAllIdsByCarId(
            @Param("userId") Long userId, @Param("carId") Long carId, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.status in :statuses
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.customerUserId = :userId
                      and b.status in :statuses
                    """
    )
    Page<Long> findAllIdsByStatusIn(
            @Param("userId") Long userId, @Param("statuses") Collection<String> statuses, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                      and b.status in :statuses
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.customerUserId = :userId
                      and b.carId = :carId
                      and b.status in :statuses
                    """
    )
    Page<Long> findAllIdsByCarIdAndStatusIn(
            @Param("userId") Long userId,
            @Param("carId") Long carId,
            @Param("statuses") Collection<String> statuses,
            Pageable pageable);

    @EntityGraph(attributePaths = {"branch", "branch.partner", "range", "range.calendar"})
    @Query("select b from Booking b where b.id in :ids")
    List<Booking> findForMineByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select b.status, count(b) from Booking b where b.customerUserId = :userId group by b.status")
    List<Object[]> countGroupByStatus(@Param("userId") Long userId);

    @Query("select b.status, count(b) from Booking b where b.customerUserId = :userId and b.carId = :carId group by b.status")
    List<Object[]> countGroupByStatusAndCarId(@Param("userId") Long userId, @Param("carId") Long carId);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.carId in :carIds
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.carId in :carIds
                    """
    )
    Page<Long> findAllIdsByCarIdIn(@Param("carIds") Collection<Long> carIds, Pageable pageable);

    @Query(
            value = """
                    select b.id from Booking b
                    where b.carId in :carIds
                      and b.status in :statuses
                    order by b.createdAt desc, b.id desc
                    """,
            countQuery = """
                    select count(b) from Booking b
                    where b.carId in :carIds
                      and b.status in :statuses
                    """
    )
    Page<Long> findAllIdsByCarIdInAndStatusIn(
            @Param("carIds") Collection<Long> carIds,
            @Param("statuses") Collection<String> statuses,
            Pageable pageable);

    @Query("select b.status, count(b) from Booking b where b.carId in :carIds group by b.status")
    List<Object[]> countGroupByStatusAndCarIdIn(@Param("carIds") Collection<Long> carIds);

    boolean existsByRange_RangeIdIn(Collection<Long> rangeIds);

    /**
     * tr: Bir neçə range üçün tutulan booking sayı (group by). N+1 count əvəzinə.
     * en: Occupying booking counts for many ranges (group by). Replaces N+1 counts.
     */
    @Query("""
            select b.range.rangeId, count(b) from Booking b
            where b.range.rangeId in :rangeIds
              and b.status in :statuses
            group by b.range.rangeId
            """)
    List<Object[]> countGroupedByRangeIdAndStatusIn(
            @Param("rangeIds") Collection<Long> rangeIds,
            @Param("statuses") Collection<String> statuses);

    /**
     * tr: Bu range id-lərdən hansında ən az bir booking var.
     * en: Which of these range ids have at least one booking.
     */
    @Query("select distinct b.range.rangeId from Booking b where b.range.rangeId in :rangeIds")
    List<Long> findDistinctRangeIdsWithBookings(@Param("rangeIds") Collection<Long> rangeIds);

    /**
     * tr: Xatırlatma pəncərəsi. Status yalnız confirmed və auto_accepted gəlir; start yarım-açıq aralıqdadır.
     * en: Reminder window. Status is only confirmed and auto_accepted; start is a half-open range.
     */
    @Query("""
            select b from Booking b
            join fetch b.range r
            join fetch b.branch
            where b.status in :statuses
              and r.start >= :from
              and r.start < :to
            """)
    List<Booking> findReadyForReminder(
            @Param("statuses") Collection<String> statuses,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to);

    /**
     * tr: Hyper şöbəsində pəncərədə tamamlanmış bronlar.
     * en: Bookings completed at a Hyper branch inside the window.
     */
    @Query("""
            select b from Booking b
            join fetch b.branch br
            join fetch br.partner p
            where b.status = :status
              and b.completedTime >= :from
              and b.completedTime < :to
              and p.id = :partnerId
            order by b.completedTime asc, b.id asc
            """)
    List<Booking> findCompletedForPartnerBetween(
            @Param("status") String status,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            @Param("partnerId") Long partnerId);

    /**
     * tr: Sohbet bağlamı. Yalnız bu şubenin, bu müşterilerin, verilen durumlardaki rezervasyonları.
     * en: Chat context. Only this branch, these customers, and the given statuses.
     */
    @Query("""
            select new com.carland.carland_service.dto.booking.ChatActiveBooking(
                b.id, b.ref, b.status, b.customerUserId, b.packageName,
                b.carBrand, b.carModel, b.carId, r.start)
            from Booking b
            join b.range r
            where b.branch.id = :branchId
              and b.customerUserId in :customerIds
              and lower(b.status) in :statuses
            """)
    List<ChatActiveBooking> findActiveForChat(
            @Param("branchId") Long branchId,
            @Param("customerIds") Collection<Long> customerIds,
            @Param("statuses") Collection<String> statuses);
}
