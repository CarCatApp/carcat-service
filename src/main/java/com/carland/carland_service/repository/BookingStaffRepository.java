package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingStaff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookingStaffRepository extends JpaRepository<BookingStaff, Long> {

    @Query("SELECT s FROM BookingStaff s JOIN FETCH s.partner LEFT JOIN FETCH s.branch WHERE s.userId = :userId")
    List<BookingStaff> findByUserId(@Param("userId") Long userId);

    List<BookingStaff> findByPartnerIdOrderByIdAsc(Long partnerId);

    @Query("SELECT s FROM BookingStaff s LEFT JOIN FETCH s.branch WHERE s.partner.id = :partnerId ORDER BY s.id ASC")
    List<BookingStaff> findByPartnerIdWithBranch(@Param("partnerId") Long partnerId);

    List<BookingStaff> findByBranchId(Long branchId);

    /**
     * tr: Bu şubenin rezervasyonunu görmesi gereken aktif staff: şube admin, partner admin, head admin.
     * en: Active staff who should see this branch booking: branch admin, partner admin, head admin.
     */
    @Query("""
            SELECT s FROM BookingStaff s
            JOIN FETCH s.partner
            LEFT JOIN FETCH s.branch
            WHERE s.status = 'ACTIVE'
              AND (
                s.branch.id = :branchId
                OR s.role = 'HEAD_ADMIN'
                OR (s.role = 'PARTNER_ADMIN' AND s.branch IS NULL AND s.partner.id = :partnerId)
              )
            """)
    List<BookingStaff> findArrivalRecipients(
            @Param("branchId") Long branchId,
            @Param("partnerId") Long partnerId);

    Optional<BookingStaff> findByPartnerIdAndUserIdAndBranchIsNull(Long partnerId, Long userId);

    boolean existsByPartnerIdAndBranchIsNull(Long partnerId);

    boolean existsByUserIdAndPartnerIdNot(Long userId, Long partnerId);

    boolean existsByUserId(Long userId);

    boolean existsByEmailIgnoreCase(String email);
}
