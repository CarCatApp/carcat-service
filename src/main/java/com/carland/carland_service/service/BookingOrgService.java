package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingBranchView;
import com.carland.carland_service.dto.booking.BookingStaffOrgResponse;
import com.carland.carland_service.dto.booking.BookingStaffPartnerView;
import com.carland.carland_service.dto.booking.StaffDisableRequest;
import com.carland.carland_service.dto.booking.StaffLoginGateResponse;
import com.carland.carland_service.dto.booking.StaffManualRequest;
import com.carland.carland_service.dto.booking.StaffNotifySmsRequest;
import com.carland.carland_service.dto.booking.StaffProvisionRequest;
import com.carland.carland_service.dto.booking.StaffProvisionResponse;
import com.carland.carland_service.dto.booking.StaffRoleRequest;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchCompletion;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.BookingStaffStatus;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.feign.AuthStaffFeign;
import com.carland.carland_service.repository.BookingStaffRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.PartnerRepository;
import com.carland.carland_service.util.PhoneNumbers;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingOrgService {

    private static final String ADMIN_CREATED_SOURCE = "carcat";

    private final PartnerRepository partnerRepository;
    private final BranchRepository branchRepository;
    private final BookingStaffRepository staffRepository;
    private final AuthStaffFeign authStaffFeign;
    private final BookingStaffAuditService staffAuditService;
    private final MailService mailService;

    @Transactional(readOnly = true)
    public List<Partner> listPartners() {
        return partnerRepository.findAllByOrderByIdDesc();
    }

    @Transactional(readOnly = true)
    public Partner getPartner(Long id) {
        return partnerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Partner tapılmadı"));
    }

    @Transactional(readOnly = true)
    public List<BookingStaff> listStaff(Long partnerId) {
        return staffRepository.findByPartnerIdWithBranch(partnerId);
    }

    @Transactional(readOnly = true)
    public List<Branch> listBranches(Long partnerId) {
        getPartner(partnerId);
        return branchRepository.findByPartnerIdOrderByIdAsc(partnerId);
    }

    @Transactional(readOnly = true)
    public Branch requireBranch(Long partnerId, Long branchId) {
        if (branchId == null) {
            throw new MissingFieldException("Şöbə seçilməyib");
        }
        return branchRepository.findByIdAndPartner_Id(branchId, partnerId)
                .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
    }

    @Transactional
    public Partner createPartner(String name, boolean active, String photo, String contactPhone, String contactEmail) {
        if (name == null || name.isBlank()) {
            throw new MissingFieldException("Partner adı boş ola bilməz");
        }
        String trimmed = name.trim();
        if (partnerRepository.findFirstByNameIgnoreCase(trimmed).isPresent()) {
            throw new ConflictException("Bu adla partner artıq var — mövcud qeydi açın");
        }
        Partner partner = Partner.builder()
                .name(trimmed)
                .active(active)
                .logoUrl(blankToNull(photo))
                .contactPhone(blankToNull(contactPhone))
                .contactEmail(blankToNull(contactEmail))
                .source(ADMIN_CREATED_SOURCE)
                .build();
        return partnerRepository.save(partner);
    }

    @Transactional
    public Branch addBranch(Long partnerId, String name, String address, Double lat, Double lng, boolean active,
                            String contactPhone, String weekday, String saturday, String sunday,
                            boolean verified, String photo) {
        Partner partner = getPartner(partnerId);
        if (name == null || name.isBlank()) {
            throw new MissingFieldException("Branch adı boş ola bilməz");
        }
        Branch branch = Branch.builder()
                .partner(partner)
                .name(name.trim())
                .address(blankToNull(address))
                .lat(lat)
                .lng(lng)
                .active(active)
                .contactPhone(blankToNull(contactPhone))
                .verified(verified)
                .photo(blankToNull(photo))
                .completionMode(BranchCompletion.DETAILED)
                .build();
        BranchWorkingHours.apply(branch, blankToNull(weekday), blankToNull(saturday), blankToNull(sunday));
        return branchRepository.save(branch);
    }

    /**
     * tr: Mövcud şöbənin ad, ünvan, telefon, məkan, verified və saatını yazır.
     * en: Updates name, address, phone, place, verified, and hours on an existing branch.
     */
    @Transactional
    public Branch updateBranchHours(Long partnerId, Long branchId, boolean verified,
                                    String weekday, String saturday, String sunday,
                                    String name, String address, String contactPhone,
                                    Double lat, Double lng) {
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("branch not found"));
        if (branch.getPartner() == null || !partnerId.equals(branch.getPartner().getId())) {
            throw new ResourceNotFoundException("branch not found");
        }
        if (name == null || name.isBlank()) {
            throw new MissingFieldException("Branch adı boş ola bilməz");
        }
        String phone = blankToNull(contactPhone);
        if (phone != null && phone.length() > 32) {
            throw new MissingFieldException("Telefon 32 simvoldan uzun ola bilməz");
        }
        branch.setName(name.trim());
        branch.setAddress(blankToNull(address));
        branch.setContactPhone(phone);
        branch.setLat(lat);
        branch.setLng(lng);
        branch.setVerified(verified);
        BranchWorkingHours.apply(branch, blankToNull(weekday), blankToNull(saturday), blankToNull(sunday));
        return branchRepository.save(branch);
    }

    /**
     * Auth provision first; on local save failure disable the auth user.
     * Returns one-time password once (never logged).
     */
    @Transactional
    public StaffProvisionResponse addStaff(Long partnerId, Long branchId, String roleRaw, String phoneRaw,
                                           String name, String surname, String emailRaw, String notifyChannelRaw,
                                           String actor) {
        Partner partner = getPartner(partnerId);
        String phone = PhoneNumbers.normalize(phoneRaw);
        if (phone == null) {
            throw new MissingFieldException("Telefon +994XXXXXXXXX formatında olmalıdır");
        }
        String email = normalizeEmail(emailRaw);
        if (email == null) {
            throw new MissingFieldException("Email boş ola bilməz");
        }
        String notifyChannel = "EMAIL";
        if (staffRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Bu email artıq staff kimi mövcuddur");
        }
        String role = roleRaw == null ? "" : roleRaw.trim().toUpperCase();
        Branch branch = null;
        if (BookingStaffRole.PARTNER_ADMIN.name().equals(role)) {
            branch = null;
        } else if (BookingStaffRole.BRANCH_ADMIN.name().equals(role)) {
            if (branchId == null) {
                throw new MissingFieldException("Branch admin üçün şöbə seçilməlidir");
            }
            branch = branchRepository.findById(branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
            if (!branch.getPartner().getId().equals(partnerId)) {
                throw new ConflictException("Şöbə bu partnerə aid deyil");
            }
        } else {
            throw new MissingFieldException("Rol PARTNER_ADMIN və ya BRANCH_ADMIN olmalıdır");
        }

        StaffProvisionResponse provisioned;
        try {
            provisioned = authStaffFeign.provision(StaffProvisionRequest.builder()
                    .phoneNumber(phone)
                    .role(role)
                    .name(blankToNull(name))
                    .surname(blankToNull(surname))
                    .email(email)
                    .build());
        } catch (FeignException ex) {
            if (ex.status() == 409) {
                    throw new ConflictException("Bu telefon və ya email artıq mövcuddur");
            }
            log.warn("STAFF_PROVISION_FEIGN_FAIL status={}", ex.status());
            throw new ConflictException("Auth-da istifadəçi yaradıla bilmədi");
        }

        Long userId = provisioned.getUserId();
        try {
            if (staffRepository.existsByUserIdAndPartnerIdNot(userId, partnerId)
                    || (staffRepository.existsByUserId(userId)
                    && staffRepository.findByUserId(userId).stream()
                    .anyMatch(row -> !row.getPartner().getId().equals(partnerId)))) {
                authStaffFeign.disable(StaffDisableRequest.builder().userId(userId).build());
                throw new ConflictException("Bu istifadəçi başqa partnerə bağlıdır");
            }
            BookingStaff staff = BookingStaff.builder()
                    .userId(userId)
                    .partner(partner)
                    .branch(branch)
                    .role(role)
                    .status(BookingStaffStatus.INVITED.name())
                    .phoneNumber(phone)
                    .email(email)
                    .name(blankToNull(name))
                    .surname(blankToNull(surname))
                    .createdAt(LocalDateTime.now())
                    .build();
            staffRepository.save(staff);
            if (BookingStaffRole.PARTNER_ADMIN.name().equals(role) && partner.getHqUserId() == null) {
                partner.setHqUserId(userId);
                partnerRepository.save(partner);
            }
            staffAuditService.recordCreate(actor, userId, partnerId,
                    branch == null ? null : branch.getId(), phone, role);
        } catch (ConflictException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            try {
                authStaffFeign.disable(StaffDisableRequest.builder().userId(userId).build());
            } catch (Exception disableEx) {
                log.warn("STAFF_DISABLE_COMPENSATION_FAIL userId={}", userId);
            }
            throw ex;
        }
        log.info("BOOKING_STAFF_ADDED partnerId={} userId={} role={} channel={}",
                partnerId, userId, role, notifyChannel);
        deliverOneTimePassword(phone, email, "EMAIL", provisioned.getOneTimePassword());
        return provisioned;
    }

    @Transactional
    public void changeStaffRole(Long partnerId, Long staffId, String roleRaw, Long branchId, String actor) {
        BookingStaff staff = staffRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff tapılmadı"));
        if (staff.getPartner() == null || !partnerId.equals(staff.getPartner().getId())) {
            throw new ResourceNotFoundException("Staff tapılmadı");
        }
        String role = roleRaw == null ? "" : roleRaw.trim().toUpperCase();
        Branch branch = null;
        if (BookingStaffRole.PARTNER_ADMIN.name().equals(role)) {
            branch = null;
        } else if (BookingStaffRole.BRANCH_ADMIN.name().equals(role)) {
            if (branchId == null) {
                throw new MissingFieldException("Branch admin üçün şöbə seçilməlidir");
            }
            branch = branchRepository.findById(branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
            if (branch.getPartner() == null || !partnerId.equals(branch.getPartner().getId())) {
                throw new ConflictException("Şöbə bu partnerə aid deyil");
            }
        } else {
            throw new MissingFieldException("Rol PARTNER_ADMIN və ya BRANCH_ADMIN olmalıdır");
        }
        String fromRole = staff.getRole();
        try {
            authStaffFeign.setRole(StaffRoleRequest.builder()
                    .userId(staff.getUserId())
                    .role(role)
                    .build());
        } catch (FeignException ex) {
            log.warn("STAFF_ROLE_FEIGN_FAIL staffId={} status={}", staff.getUserId(), ex.status());
            throw new ConflictException("Auth-da staff rolu yenilənmədi");
        }
        staff.setRole(role);
        staff.setBranch(branch);
        staffRepository.save(staff);
        refreshHqUserId(staff.getPartner());
        staffAuditService.recordRoleChange(actor, staff.getUserId(), partnerId,
                branch == null ? null : branch.getId(), staff.getPhoneNumber(), fromRole, role);
        log.info("BOOKING_STAFF_ROLE partnerId={} userId={} from={} to={}",
                partnerId, staff.getUserId(), fromRole, role);
    }

    private void refreshHqUserId(Partner partner) {
        Long hq = staffRepository.findByPartnerIdOrderByIdAsc(partner.getId()).stream()
                .filter(row -> BookingStaffRole.PARTNER_ADMIN.name().equals(row.getRole()) && row.getBranch() == null)
                .map(BookingStaff::getUserId)
                .findFirst()
                .orElse(null);
        partner.setHqUserId(hq);
        partnerRepository.save(partner);
    }

    @Transactional(readOnly = true)
    public StaffLoginGateResponse loginGate(Long userId) {
        List<BookingStaff> rows = userId == null ? List.of() : staffRepository.findByUserId(userId);
        if (rows.isEmpty()) {
            return StaffLoginGateResponse.builder().result(StaffCooperation.ABSENT).build();
        }
        String result = rows.stream().anyMatch(StaffCooperation::placeOpen)
                ? StaffCooperation.ALLOWED
                : StaffCooperation.SUSPENDED;
        return StaffLoginGateResponse.builder().result(result).build();
    }

    /** Place flag only. Does not hire back a hand-closed person. */
    @Transactional
    public void setPartnerActive(Long partnerId, boolean active) {
        Partner partner = getPartner(partnerId);
        partner.setActive(active);
        partnerRepository.save(partner);
        for (Branch branch : branchRepository.findByPartnerIdOrderByIdAsc(partnerId)) {
            branch.setActive(active);
            branchRepository.save(branch);
        }
        log.info("BOOKING_PARTNER_ACTIVE partnerId={} active={}", partnerId, active);
    }

    @Transactional
    public void setBranchActive(Long partnerId, Long branchId, boolean active) {
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
        if (branch.getPartner() == null || !partnerId.equals(branch.getPartner().getId())) {
            throw new ResourceNotFoundException("Şöbə tapılmadı");
        }
        branch.setActive(active);
        branchRepository.save(branch);
        log.info("BOOKING_BRANCH_ACTIVE partnerId={} branchId={} active={}", partnerId, branchId, active);
    }

    /**
     * tr: Şöbənin tamamlama yolunu dərhal yazır. true = detailed, false = webhook.
     * en: Writes the branch completion path immediately. true = detailed, false = webhook.
     */
    @Transactional
    public Branch setBranchCompletion(Long partnerId, Long branchId, boolean detailed) {
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Şöbə tapılmadı"));
        if (branch.getPartner() == null || !partnerId.equals(branch.getPartner().getId())) {
            throw new ResourceNotFoundException("Şöbə tapılmadı");
        }
        branch.setCompletionMode(detailed ? BranchCompletion.DETAILED : BranchCompletion.WEBHOOK);
        branchRepository.save(branch);
        log.info("BOOKING_BRANCH_COMPLETION partnerId={} branchId={} mode={}",
                partnerId, branchId, branch.getCompletionMode());
        return branch;
    }

    /**
     * Hand-close or reopen one person. Leaves INVITED / ACTIVE as they are.
     * Auth is updated first; the local flag follows so a failed auth call does not mark them closed.
     */
    @Transactional
    public void setStaffManual(Long partnerId, Long staffId, boolean disabled) {
        BookingStaff staff = staffRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff tapılmadı"));
        if (staff.getPartner() == null || !partnerId.equals(staff.getPartner().getId())) {
            throw new ResourceNotFoundException("Staff tapılmadı");
        }
        try {
            authStaffFeign.setManual(StaffManualRequest.builder()
                    .userId(staff.getUserId())
                    .disabled(disabled)
                    .build());
        } catch (FeignException ex) {
            log.warn("STAFF_MANUAL_FEIGN_FAIL staffId={} status={}", staff.getUserId(), ex.status());
            throw new ConflictException("Auth-da staff vəziyyəti yenilənmədi");
        }
        staff.setManuallyDisabled(disabled);
        staffRepository.save(staff);
        log.info("BOOKING_STAFF_MANUAL partnerId={} userId={} disabled={}", partnerId, staff.getUserId(), disabled);
    }

    @Transactional
    public void activateStaff(Long userId) {
        List<BookingStaff> rows = staffRepository.findByUserId(userId);
        for (BookingStaff row : rows) {
            if (BookingStaffStatus.DISABLED.name().equals(row.getStatus())
                    || Boolean.TRUE.equals(row.getManuallyDisabled())) {
                continue;
            }
            row.setStatus(BookingStaffStatus.ACTIVE.name());
        }
        staffRepository.saveAll(rows);
    }

    @Transactional
    public BookingStaffOrgResponse visiblePartner(Long userId, boolean mustChangePassword) {
        return visiblePartner(userId, mustChangePassword, "az");
    }

    @Transactional
    public BookingStaffOrgResponse visiblePartner(Long userId, boolean mustChangePassword, String acceptLanguage) {
        if (userId == null) {
            throw new ForbiddenException("Staff token required");
        }
        if (mustChangePassword) {
            throw new ForbiddenException("Şifrəni dəyişdirməlisiniz");
        }
        List<BookingStaff> rows = staffRepository.findByUserId(userId).stream()
                .filter(row -> !BookingStaffStatus.DISABLED.name().equals(row.getStatus()))
                .toList();
        if (rows.isEmpty()) {
            throw new ForbiddenException("Booking staff tapılmadı");
        }
        if (rows.stream().noneMatch(StaffCooperation::placeOpen)) {
            throw new ForbiddenException(MessagesLangValues.COOPERATION_SUSPENDED.getMessageByLang(acceptLanguage));
        }
        boolean lazyActivate = rows.stream().anyMatch(row ->
                BookingStaffStatus.INVITED.name().equals(row.getStatus()));
        if (lazyActivate) {
            activateStaff(userId);
            rows = staffRepository.findByUserId(userId).stream()
                    .filter(row -> !BookingStaffStatus.DISABLED.name().equals(row.getStatus()))
                    .toList();
        }
        Partner partner = rows.get(0).getPartner();
        boolean hq = rows.stream().anyMatch(row ->
                BookingStaffRole.PARTNER_ADMIN.name().equals(row.getRole()) && row.getBranch() == null);
        List<Branch> branches;
        if (hq) {
            branches = branchRepository.findByPartnerIdOrderByIdAsc(partner.getId());
        } else {
            Map<Long, Branch> unique = new LinkedHashMap<>();
            for (BookingStaff row : rows) {
                if (row.getBranch() != null) {
                    unique.put(row.getBranch().getId(), row.getBranch());
                }
            }
            branches = new ArrayList<>(unique.values());
            branches.sort(Comparator.comparing(Branch::getId));
        }
        BookingStaff self = staffForBranches(rows, branches);
        return BookingStaffOrgResponse.builder()
                .partner(toPartnerView(partner, branches))
                .staffName(self.getName())
                .staffSurname(self.getSurname())
                .staffRole(self.getRole())
                .build();
    }

    /** The membership tied to a returned branch. A partner-wide row is only the fallback. */
    private static BookingStaff staffForBranches(List<BookingStaff> rows, List<Branch> branches) {
        for (Branch branch : branches) {
            for (BookingStaff row : rows) {
                if (row.getBranch() != null && branch.getId().equals(row.getBranch().getId())) {
                    return row;
                }
            }
        }
        return rows.get(0);
    }

    private BookingStaffPartnerView toPartnerView(Partner partner, List<Branch> branches) {
        List<BookingBranchView> views = branches.stream()
                .map(branch -> toView(partner, branch))
                .toList();
        return BookingStaffPartnerView.builder()
                .id(partner.getId())
                .name(partner.getName())
                .logoUrl(partner.getLogoUrl())
                .rating(partner.getRating())
                .ratingCount(BookingRatingService.storedCount(partner.getRatingCount()))
                .branches(views)
                .build();
    }

    private static BookingBranchView toView(Partner partner, Branch branch) {
        return BookingBranchView.builder()
                .id(branch.getId())
                .partnerId(partner.getId())
                .partnerName(partner.getName())
                .name(branch.getName())
                .address(branch.getAddress())
                .lat(branch.getLat())
                .lng(branch.getLng())
                .active(branch.getActive())
                .partnerActive(partner.getActive())
                .contactPhone(branch.getContactPhone())
                .contactEmail(branch.getContactEmail())
                .instagram(branch.getInstagram())
                .workingHours(BranchWorkingHours.display(branch.getWorkingHours()))
                .workingHoursWeekday(BranchWorkingHours.display(BranchWorkingHours.weekdayOf(branch)))
                .workingHoursSaturday(BranchWorkingHours.display(BranchWorkingHours.saturdayOf(branch)))
                .workingHoursSunday(BranchWorkingHours.display(BranchWorkingHours.sundayOf(branch)))
                .workingHoursWeekend(BranchWorkingHours.display(branch.getWorkingHoursWeekend()))
                .verified(Boolean.TRUE.equals(branch.getVerified()))
                .completionMode(BranchCompletion.shown(branch.getCompletionMode()))
                .photo(branch.getPhoto())
                .rating(branch.getRating())
                .ratingCount(BookingRatingService.storedCount(branch.getRatingCount()))
                .build();
    }

    private void deliverOneTimePassword(String phone, String email, String channel, String oneTime) {
        if (oneTime == null || oneTime.isBlank()) {
            return;
        }
        String notice = "Tek istifadelik sifreniz: '" + oneTime + "'";
        try {
            if ("EMAIL".equals(channel)) {
                mailService.sendPlainMail(email, "Tek istifadelik sifreniz",
                        "<p>" + notice + "</p>");
            } else {
                authStaffFeign.notifySms(StaffNotifySmsRequest.builder()
                        .phoneNumber(phone)
                        .text(notice)
                        .build());
            }
        } catch (Exception ex) {
            Throwable cause = ex;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            log.warn("STAFF_NOTIFY_FAIL channel={} phone={} cause={}", channel, phone, cause.getClass().getSimpleName());
        }
    }

    private static String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String email = raw.trim().toLowerCase();
        int at = email.indexOf('@');
        if (at < 1 || at != email.lastIndexOf('@') || at == email.length() - 1 || !email.contains(".")) {
            throw new MissingFieldException("Email formatı yanlışdır");
        }
        return email;
    }

    private static String normalizeNotifyChannel(String raw) {
        String channel = raw == null ? "SMS" : raw.trim().toUpperCase();
        if ("MAIL".equals(channel) || "E-MAIL".equals(channel)) {
            channel = "EMAIL";
        }
        if (!"SMS".equals(channel) && !"EMAIL".equals(channel)) {
            throw new MissingFieldException("Kanal SMS və ya EMAIL olmalıdır");
        }
        return channel;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
