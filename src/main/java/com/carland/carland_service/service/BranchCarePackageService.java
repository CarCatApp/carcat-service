package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffCarePackageItemView;
import com.carland.carland_service.dto.booking.StaffCarePackageListResponse;
import com.carland.carland_service.dto.booking.StaffCarePackageView;
import com.carland.carland_service.dto.booking.StaffPackageFitBrandView;
import com.carland.carland_service.dto.booking.StaffPackageFitEngineView;
import com.carland.carland_service.dto.booking.StaffPackageFitOptionsResponse;
import com.carland.carland_service.dto.request.StaffCarePackageSaveRequest;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Brand;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchCarePackage;
import com.carland.carland_service.entity.BranchCarePackageItem;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.entity.OfferedService;
import com.carland.carland_service.entity.ServiceBehavior;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.enums.EngineTypeTranslation;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BranchCarePackageItemRepository;
import com.carland.carland_service.repository.BranchCarePackageRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.EngineTypeRepository;
import com.carland.carland_service.repository.OfferedServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * tr: Şube dövri qulluq paketleri. Liste şubeye aittir. Müşteri kataloğu branch_packages değişmez.
 * en: Branch routine-care packages. The list belongs to the branch. Customer-catalog branch_packages is untouched.
 */
@Service
@RequiredArgsConstructor
public class BranchCarePackageService {

    private static final int NAME_MAX = 80;
    private static final int PACKAGE_INFO_MAX = 400;
    private static final int PRICE_MAX = 1_000_000;
    private static final int MAX_ACTIVE_PACKAGES = 3;

    private final BranchCarePackageRepository packageRepository;
    private final BranchCarePackageItemRepository itemRepository;
    private final OfferedServiceRepository offeredServiceRepository;
    private final BranchRepository branchRepository;
    private final BookingStaffAccess bookingStaffAccess;
    private final ServiceCategoryJson json;
    private final CarePackageFit carePackageFit;
    private final GroupByService groupByService;
    private final EngineTypeRepository engineTypeRepository;

    /**
     * tr: Şubenin paketleri, pasif olanlar dahil. branchId yoksa rolün şubesi seçilir.
     * en: Packages for the branch, including inactive ones. When branchId is omitted the role picks the branch.
     */
    @Transactional(readOnly = true)
    public StaffCarePackageListResponse list(Long userId, boolean mustChangePassword, Long branchId,
                                              String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        Branch branch = resolveBranch(staff, branchId, acceptLanguage);
        List<StaffCarePackageView> packages = new ArrayList<>();
        for (BranchCarePackage row : packageRepository.findByBranch_IdOrderByIdAsc(branch.getId())) {
            packages.add(toView(row));
        }
        return StaffCarePackageListResponse.builder()
                .branchId(branch.getId())
                .packages(packages)
                .build();
    }

    /**
     * tr: Seçilen xidmətlerle paket oluşturur. packageInfo boşsa null kalır.
     * en: Creates a package from the selected services. Blank packageInfo stays null.
     */
    @Transactional
    public StaffCarePackageView create(Long userId, boolean mustChangePassword, StaffCarePackageSaveRequest body,
                                       String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        if (body == null) {
            throw MissingFieldException.required("name");
        }
        Branch branch = resolveBranch(staff, body.getBranchId(), acceptLanguage);
        String name = requireName(body.getName());
        int price = requirePrice(body.getPrice());
        Set<Long> serviceIds = requireServiceIds(body.getServiceIds());
        boolean active = body.getActive() == null || body.getActive();
        if (active) {
            requireActiveRoom(branch.getId());
        }
        BranchCarePackage row = packageRepository.save(BranchCarePackage.builder()
                .branch(branch)
                .name(name)
                .packageInfo(optionalPackageInfo(body.getPackageInfo()))
                .price(price)
                .active(active)
                .fitBrands(carePackageFit.writeBrands(canonicalBrands(body.getBrands(), acceptLanguage)))
                .fitEngineTypeIds(carePackageFit.writeEngineTypeIds(requireEngineTypeIds(body.getEngineTypeIds())))
                .build());
        applyServices(row, serviceIds, false);
        return toView(row);
    }

    /**
     * tr: Ad, packageInfo, fiyat ve açık xidmətləri günceller. Boş packageInfo null olur.
     * en: Updates name, packageInfo, price, and the services switched on. Blank packageInfo becomes null.
     */
    @Transactional
    public StaffCarePackageView update(Long userId, boolean mustChangePassword, Long packageId,
                                       StaffCarePackageSaveRequest body, String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        if (body == null) {
            throw MissingFieldException.required("name");
        }
        Branch branch = resolveBranch(staff, body.getBranchId(), acceptLanguage);
        BranchCarePackage row = requirePackage(packageId, branch.getId());
        row.setName(requireName(body.getName()));
        row.setPackageInfo(optionalPackageInfo(body.getPackageInfo()));
        row.setPrice(requirePrice(body.getPrice()));
        row.setFitBrands(carePackageFit.writeBrands(canonicalBrands(body.getBrands(), acceptLanguage)));
        row.setFitEngineTypeIds(carePackageFit.writeEngineTypeIds(requireEngineTypeIds(body.getEngineTypeIds())));
        if (body.getActive() != null) {
            if (Boolean.TRUE.equals(body.getActive()) && !Boolean.TRUE.equals(row.getActive())) {
                requireActiveRoom(branch.getId());
            }
            row.setActive(body.getActive());
        }
        packageRepository.save(row);
        applyServices(row, requireServiceIds(body.getServiceIds()), true);
        return toView(row);
    }

    /**
     * tr: Paketi açar veya kapatır. Xidmət satırları aynı kalır.
     * en: Turns the package on or off. Service lines stay unchanged.
     */
    @Transactional
    public StaffCarePackageView setActive(Long userId, boolean mustChangePassword, Long packageId,
                                          Boolean active, String acceptLanguage) {
        return setActive(userId, mustChangePassword, packageId, active, null, acceptLanguage);
    }

    @Transactional
    public StaffCarePackageView setActive(Long userId, boolean mustChangePassword, Long packageId,
                                          Boolean active, Long branchId, String acceptLanguage) {
        BookingStaff staff = bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        if (active == null) {
            throw MissingFieldException.required("active");
        }
        Branch branch = resolveBranch(staff, branchId, acceptLanguage);
        BranchCarePackage row = requirePackage(packageId, branch.getId());
        if (Boolean.TRUE.equals(active) && !Boolean.TRUE.equals(row.getActive())) {
            requireActiveRoom(branch.getId());
        }
        row.setActive(active);
        packageRepository.save(row);
        return toView(row);
    }

    private void requireActiveRoom(Long branchId) {
        if (packageRepository.countByBranch_IdAndActiveTrue(branchId) >= MAX_ACTIVE_PACKAGES) {
            throw new ConflictException("Bu şöbədə artıq 3 aktiv paket var");
        }
    }

    private void applyServices(BranchCarePackage row, Set<Long> serviceIds, boolean keepMissingDisabled) {
        Map<Long, BranchCarePackageItem> existing = new HashMap<>();
        if (keepMissingDisabled) {
            for (BranchCarePackageItem item : itemRepository.findByCarePackage_IdOrderByIdAsc(row.getId())) {
                if (item.getOfferedService() != null && item.getOfferedService().getId() != null) {
                    existing.put(item.getOfferedService().getId(), item);
                }
            }
        }
        for (Long serviceId : serviceIds) {
            OfferedService service = offeredServiceRepository.findById(serviceId)
                    .orElseThrow(() -> new ResourceNotFoundException("service not found"));
            if (!Boolean.TRUE.equals(service.getActive())) {
                throw new ConflictException("service inactive");
            }
            BranchCarePackageItem item = existing.remove(serviceId);
            if (item == null) {
                item = BranchCarePackageItem.builder()
                        .carePackage(row)
                        .offeredService(service)
                        .enabled(true)
                        .build();
            } else {
                item.setEnabled(true);
            }
            itemRepository.save(item);
        }
        for (BranchCarePackageItem item : existing.values()) {
            item.setEnabled(false);
            itemRepository.save(item);
        }
    }

    private StaffCarePackageView toView(BranchCarePackage row) {
        List<StaffCarePackageItemView> services = new ArrayList<>();
        for (BranchCarePackageItem item : itemRepository.findByCarePackage_IdOrderByIdAsc(row.getId())) {
            OfferedService service = item.getOfferedService();
            if (service == null) {
                continue;
            }
            ServiceBehavior behavior = service.getBehavior();
            services.add(StaffCarePackageItemView.builder()
                    .offeredServiceId(service.getId())
                    .title(json.read(service.getTitleJson()))
                    .enabled(Boolean.TRUE.equals(item.getEnabled()))
                    .periodic(Boolean.TRUE.equals(service.getPeriodic()))
                    .behaviorId(behavior == null ? null : behavior.getId())
                    .behaviorCode(behavior == null ? null : behavior.getCode())
                    .behaviorTitle(behavior == null ? Map.of() : json.read(behavior.getTitleJson()))
                    .sortOrder(service.getSortOrder())
                    .build());
        }
        services.sort(Comparator
                .comparing((StaffCarePackageItemView item) -> item.getBehaviorId() == null ? Long.MAX_VALUE : item.getBehaviorId())
                .thenComparing(item -> item.getSortOrder() == null ? 0 : item.getSortOrder())
                .thenComparing(item -> item.getOfferedServiceId() == null ? 0L : item.getOfferedServiceId()));
        return StaffCarePackageView.builder()
                .id(row.getId())
                .branchId(row.getBranch() == null ? null : row.getBranch().getId())
                .name(row.getName())
                .packageInfo(row.getPackageInfo())
                .price(row.getPrice())
                .currency(row.getCurrency())
                .active(row.getActive())
                .services(services)
                .brands(carePackageFit.brandsOf(row))
                .engineTypeIds(carePackageFit.engineTypeIdsOf(row))
                .build();
    }

    /**
     * tr: Paket uyumu için marka ve yakıt listesi. Model yok.
     * en: Brand and fuel lists for package fit. No models.
     */
    @Transactional(readOnly = true)
    public StaffPackageFitOptionsResponse fitOptions(Long userId, boolean mustChangePassword, String acceptLanguage) {
        bookingStaffAccess.requireStaff(userId, mustChangePassword, acceptLanguage);
        List<StaffPackageFitBrandView> brands = new ArrayList<>();
        for (Brand brand : groupByService.getAllBrands(null, acceptLanguage)) {
            if (brand == null || brand.getBrandName() == null || brand.getBrandName().isBlank()) {
                continue;
            }
            brands.add(StaffPackageFitBrandView.builder()
                    .id(brand.getBrandId())
                    .name(brand.getBrandName().trim())
                    .build());
        }
        brands.sort(Comparator.comparing(StaffPackageFitBrandView::getName, String.CASE_INSENSITIVE_ORDER));
        List<StaffPackageFitEngineView> engineTypes = new ArrayList<>();
        for (EngineType type : engineTypeRepository.findAllByStatusOrderByEngineTypeIdAsc("ACTIVE")) {
            engineTypes.add(StaffPackageFitEngineView.builder()
                    .id(type.getEngineTypeId())
                    .name(EngineTypeTranslation.translate(type.getEngineType(), BookingMineService.langOf(acceptLanguage)))
                    .build());
        }
        return StaffPackageFitOptionsResponse.builder()
                .brands(brands)
                .engineTypes(engineTypes)
                .build();
    }

    private BranchCarePackage requirePackage(Long packageId, Long branchId) {
        BranchCarePackage row = packageRepository.findById(packageId == null ? -1L : packageId)
                .orElseThrow(() -> new ResourceNotFoundException("package not found"));
        Long owner = row.getBranch() == null ? null : row.getBranch().getId();
        if (owner == null || !owner.equals(branchId)) {
            throw new ResourceNotFoundException("package not found");
        }
        return row;
    }

    private Branch resolveBranch(BookingStaff staff, Long branchId, String acceptLanguage) {
        if (branchId != null) {
            return bookingStaffAccess.requireWritableBranch(staff, branchId, acceptLanguage);
        }
        if (BookingStaffRole.BRANCH_ADMIN.name().equals(staff.getRole())) {
            if (staff.getBranch() == null) {
                throw new ForbiddenException("branch required");
            }
            return staff.getBranch();
        }
        List<Branch> branches = branchRepository.findByPartnerOrderByIdAsc(staff.getPartner());
        if (branches.isEmpty()) {
            throw new ResourceNotFoundException("branch not found");
        }
        return branches.get(0);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw MissingFieldException.required("name");
        }
        String trimmed = name.trim();
        if (trimmed.length() > NAME_MAX) {
            throw new MissingFieldException("name is too long");
        }
        return trimmed;
    }

    private static String optionalPackageInfo(String packageInfo) {
        if (packageInfo == null || packageInfo.isBlank()) {
            return null;
        }
        String trimmed = packageInfo.trim();
        if (trimmed.length() > PACKAGE_INFO_MAX) {
            throw new MissingFieldException("packageInfo is too long");
        }
        return trimmed;
    }

    private static int requirePrice(Integer price) {
        if (price == null) {
            throw MissingFieldException.required("price");
        }
        if (price < 0 || price > PRICE_MAX) {
            throw new MissingFieldException("price is invalid");
        }
        return price;
    }

    private static Set<Long> requireServiceIds(List<Long> serviceIds) {
        if (serviceIds == null || serviceIds.isEmpty()) {
            throw MissingFieldException.required("serviceIds");
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Long id : serviceIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            throw MissingFieldException.required("serviceIds");
        }
        return ids;
    }

    private List<String> canonicalBrands(List<String> brands, String acceptLanguage) {
        if (brands == null || brands.isEmpty()) {
            return List.of();
        }
        List<Brand> catalog = groupByService.getAllBrands(null, acceptLanguage);
        List<String> canonical = new ArrayList<>();
        for (String raw : brands) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String match = null;
            for (Brand brand : catalog) {
                if (brand != null && brand.getBrandName() != null
                        && CarePackageFit.fold(brand.getBrandName()).equals(CarePackageFit.fold(raw))) {
                    match = brand.getBrandName().trim();
                    break;
                }
            }
            if (match == null) {
                throw new MissingFieldException("brand is invalid");
            }
            canonical.add(match);
        }
        return canonical;
    }

    private List<Long> requireEngineTypeIds(List<Long> engineTypeIds) {
        if (engineTypeIds == null || engineTypeIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (Long id : engineTypeIds) {
            if (id == null) {
                continue;
            }
            EngineType type = engineTypeRepository.findByEngineTypeId(id);
            if (type == null || type.getStatus() == null || !"ACTIVE".equalsIgnoreCase(type.getStatus())) {
                throw new MissingFieldException("engineTypeIds is invalid");
            }
            ids.add(id);
        }
        return ids;
    }
}
