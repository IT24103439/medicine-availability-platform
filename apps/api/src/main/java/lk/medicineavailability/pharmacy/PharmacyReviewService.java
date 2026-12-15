package lk.medicineavailability.pharmacy;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.identity.UserAccount;
import lk.medicineavailability.location.LocalityResponse;
import lk.medicineavailability.location.LocationService;
import lk.medicineavailability.pharmacy.domain.Pharmacy;
import lk.medicineavailability.pharmacy.repository.PharmacyRepository;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrators review registrations. The role is checked here, from the database, on every call. */
@Service
public class PharmacyReviewService {

    // Oldest first, so registrations are reviewed in the order they arrived.
    private static final Sort REVIEW_ORDER = Sort.by("createdAt", "id");

    private final PharmacyRepository repository;
    private final IdentityService identityService;
    private final LocationService locationService;
    private final Clock clock;

    public PharmacyReviewService(
            PharmacyRepository repository,
            IdentityService identityService,
            LocationService locationService,
            Clock clock) {
        this.repository = repository;
        this.identityService = identityService;
        this.locationService = locationService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminPharmacyResponse> list(String subject, PharmacyStatus status, int page, int size) {
        requireAdmin(subject);
        PageRequest paging = PageRequest.of(page, size, REVIEW_ORDER);
        Page<Pharmacy> result = status == null ? repository.findAll(paging) : repository.findByStatus(status, paging);
        Map<Long, LocalityResponse> towns = locationService
                .findLocalities(result.stream().map(Pharmacy::getLocalityId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(LocalityResponse::id, Function.identity()));
        return PageResponse.of(
                result.stream().map(pharmacy -> toResponse(pharmacy, towns.get(pharmacy.getLocalityId()))).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional
    public AdminPharmacyResponse approve(String subject, UUID pharmacyId) {
        return decide(subject, pharmacyId, PharmacyStatus.APPROVED, null);
    }

    @Transactional
    public AdminPharmacyResponse reject(String subject, UUID pharmacyId, String reason) {
        return decide(subject, pharmacyId, PharmacyStatus.REJECTED, reason.trim());
    }

    @Transactional
    public AdminPharmacyResponse suspend(String subject, UUID pharmacyId) {
        return decide(subject, pharmacyId, PharmacyStatus.SUSPENDED, null);
    }

    private AdminPharmacyResponse decide(String subject, UUID pharmacyId, PharmacyStatus decision, String reason) {
        UserAccount admin = requireAdmin(subject);
        Pharmacy pharmacy = repository.findById(pharmacyId)
                .orElseThrow(() -> new NotFoundException("PHARMACY_NOT_FOUND", "Pharmacy not found."));
        if (!pharmacy.getStatus().canMoveTo(decision)) {
            throw new ConflictException(
                    "INVALID_STATUS_TRANSITION", "The pharmacy's current status does not allow this decision.");
        }
        pharmacy.review(decision, admin.id(), clock.instant(), reason);
        Pharmacy saved = repository.saveAndFlush(pharmacy);
        LocalityResponse town = locationService.findLocalities(java.util.List.of(saved.getLocalityId())).stream()
                .findFirst()
                .orElse(null);
        return toResponse(saved, town);
    }

    private UserAccount requireAdmin(String subject) {
        return identityService.findBySubject(subject)
                .filter(user -> user.role() == Role.ADMIN)
                .orElseThrow(() -> new ForbiddenException("FORBIDDEN", "Only administrators can do this."));
    }

    private static AdminPharmacyResponse toResponse(Pharmacy pharmacy, LocalityResponse town) {
        return new AdminPharmacyResponse(
                pharmacy.getId(),
                pharmacy.getName(),
                pharmacy.getLocalityId(),
                town == null ? null : town.name(),
                town == null ? null : town.districtName(),
                pharmacy.getAddress(),
                pharmacy.getPhone(),
                pharmacy.getStatus(),
                pharmacy.getRejectionReason(),
                pharmacy.getCreatedAt(),
                pharmacy.getReviewedAt());
    }
}
