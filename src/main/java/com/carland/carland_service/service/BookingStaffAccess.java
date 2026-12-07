package com.carland.carland_service.service;

import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.BookingStaffStatus;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingStaffRepository;
import com.carland.carland_service.repository.BranchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * tr: Takvim/geçmiş yazımı için aktif BookingStaff + şube yetkisi.
 * en: Active BookingStaff + branch permission for calendar/history writes.
 */
@Service
@RequiredArgsConstructor
public class BookingStaffAccess {

    private final BookingStaffRepository staffRepository;
    private final BranchRepository branchRepository;

    /**
     * tr: Staff token, şifre değişim kilidi ve aktif üyelik. StaffBookingService.requireStaff ile aynı kural.
     * en: Staff token, password-change lock, and active membership. Same rule as StaffBookingService.requireStaff.
     */
    @Transactional(readOnly = true)
    public BookingStaff requireStaff(Long userId, boolean mustChangePassword, String acceptLanguage) {
        if (userId == null) {
            throw new ForbiddenException("Staff token required");
        }
        if (mustChangePassword) {
            throw new ForbiddenException("Şifrəni dəyişdirməlisiniz");
        }
        String lang = acceptLanguage == null ? "az" : acceptLanguage;
        return requireActive(userId, lang);
    }

    @Transactional(readOnly = true)
    public BookingStaff requireActive(Long userId, String acceptLanguage) {
        String lang = acceptLanguage == null ? "az" : acceptLanguage;
        List<BookingStaff> rows = staffRepository.findByUserId(userId);
        return rows.stream()
                .filter(row -> BookingStaffStatus.ACTIVE.name().equals(row.getStatus()))
                .filter(StaffCooperation::placeOpen)
                .findFirst()
                .orElseThrow(() -> {
                    if (rows.stream().anyMatch(row -> !StaffCooperation.placeOpen(row))) {
                        return new ForbiddenException(
                                MessagesLangValues.COOPERATION_SUSPENDED.getMessageByLang(lang));
                    }
                    return new InvalidStatusException(
                            MessagesLangValues.INVALID_ROLE_PERMISSION.getMessageByLang(lang));
                });
    }

    public boolean isActiveStaff(Long userId) {
        if (userId == null) {
            return false;
        }
        return staffRepository.findByUserId(userId).stream()
                .anyMatch(row -> BookingStaffStatus.ACTIVE.name().equals(row.getStatus())
                        && StaffCooperation.placeOpen(row));
    }

    @Transactional(readOnly = true)
    public Branch requireWritableBranch(BookingStaff staff, Long branchId, String acceptLanguage) {
        if (branchId == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        MessagesLangValues.AUTO_SERVICE_NOT_FOUND.getMessageByLang(acceptLanguage)));
        String role = staff.getRole();
        boolean head = BookingStaffRole.HEAD_ADMIN.name().equals(role);
        if (!head && (staff.getPartner() == null
                || !branch.getPartner().getId().equals(staff.getPartner().getId()))) {
            throw new ConflictException(MessagesLangValues.INVALID_ROLE_PERMISSION.getMessageByLang(acceptLanguage));
        }
        if (branch.getPartner() == null
                || Boolean.FALSE.equals(branch.getActive())
                || Boolean.FALSE.equals(branch.getPartner().getActive())) {
            throw new ForbiddenException(MessagesLangValues.COOPERATION_SUSPENDED.getMessageByLang(acceptLanguage));
        }
        if (head || BookingStaffRole.PARTNER_ADMIN.name().equals(role)) {
            return branch;
        }
        if (BookingStaffRole.BRANCH_ADMIN.name().equals(role)) {
            if (staff.getBranch() == null || !staff.getBranch().getId().equals(branchId)) {
                throw new InvalidStatusException(
                        MessagesLangValues.INVALID_ROLE_PERMISSION.getMessageByLang(acceptLanguage));
            }
            return branch;
        }
        throw new InvalidStatusException(MessagesLangValues.INVALID_ROLE_PERMISSION.getMessageByLang(acceptLanguage));
    }
}
