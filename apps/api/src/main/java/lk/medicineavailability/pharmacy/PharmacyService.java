package lk.medicineavailability.pharmacy;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.identity.UserAccount;
import lk.medicineavailability.location.LocalityResponse;
import lk.medicineavailability.location.LocationService;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.pharmacy.domain.Pharmacy;
import lk.medicineavailability.pharmacy.domain.PharmacyStaff;
import lk.medicineavailability.pharmacy.repository.PharmacyRepository;
import lk.medicineavailability.pharmacy.repository.PharmacyStaffRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pharmacy registration and the pharmacy a signed-in person manages. */
@Service
public class PharmacyService {

    private final PharmacyRepository repository;
    private final PharmacyStaffRepository staff;
    private final IdentityService identityService;
    private final LocationService locationService;

    public PharmacyService(
            PharmacyRepository repository,
            PharmacyStaffRepository staff,
            IdentityService identityService,
            LocationService locationService) {
        this.repository = repository;
        this.staff = staff;
        this.identityService = identityService;
        this.locationService = locationService;
    }

    /** True only for a pharmacy that exists and is approved, the only kind the public can see. */
    @Transactional(readOnly = true)
    public boolean isApproved(UUID pharmacyId) {
        return repository.existsByIdAndStatus(pharmacyId, PharmacyStatus.APPROVED);
    }

    /** The names of the given pharmacies in any status, for administrators reading reports about them. */
    @Transactional(readOnly = true)
    public Map<UUID, String> findNames(Collection<UUID> pharmacyIds) {
        return repository.findAllById(pharmacyIds).stream().collect(Collectors.toMap(Pharmacy::getId, Pharmacy::getName));
    }

    /**
     * Registers a pharmacy for the signed-in person. It starts as PENDING and is not public until
     * an administrator approves it. The person becomes pharmacy staff on first registration.
     */
    @Transactional
    public MyPharmacyResponse register(String subject, PharmacyRegistrationRequest request) {
        UserAccount user = identityService.registerStaff(subject);
        if (user.role() != Role.PHARMACY_STAFF) {
            throw new ForbiddenException("FORBIDDEN", "Only pharmacy staff can register a pharmacy.");
        }
        if (staff.existsById(user.id())) {
            throw new ConflictException("PHARMACY_ALREADY_REGISTERED", "You have already registered a pharmacy.");
        }
        if (!locationService.localityExists(request.localityId())) {
            throw new NotFoundException("LOCALITY_NOT_FOUND", "Locality not found.");
        }
        // Flushed so the creation time is set on the entity before the response is built.
        Pharmacy pharmacy = repository.saveAndFlush(new Pharmacy(
                request.name().trim(),
                request.localityId(),
                request.address().trim(),
                blankToNull(request.phone()),
                user.id()));
        staff.save(new PharmacyStaff(user.id(), pharmacy));
        return toResponse(pharmacy);
    }

    /**
     * The owner's corrections. A rejected registration returns to PENDING for another review; one that
     * is already approved or suspended is not changed this way.
     */
    @Transactional
    public MyPharmacyResponse updateOwn(String subject, PharmacyRegistrationRequest request) {
        UserAccount user = identityService.findBySubject(subject).orElseThrow(PharmacyService::notRegistered);
        if (user.role() != Role.PHARMACY_STAFF) {
            throw new ForbiddenException("FORBIDDEN", "Only pharmacy staff can change a pharmacy.");
        }
        Pharmacy pharmacy = staff.findById(user.id()).map(PharmacyStaff::getPharmacy).orElseThrow(PharmacyService::notRegistered);
        if (!pharmacy.getStatus().ownerMayEdit()) {
            throw new ConflictException("PHARMACY_NOT_EDITABLE", "This pharmacy can no longer be changed here.");
        }
        if (!locationService.localityExists(request.localityId())) {
            throw new NotFoundException("LOCALITY_NOT_FOUND", "Locality not found.");
        }
        pharmacy.resubmit(
                request.name().trim(), request.localityId(), request.address().trim(), blankToNull(request.phone()));
        return toResponse(repository.saveAndFlush(pharmacy));
    }

    /** The pharmacy this person manages. Another person's pharmacy can never be reached from here. */
    @Transactional(readOnly = true)
    public MyPharmacyResponse findOwn(String subject) {
        return identityService.findBySubject(subject)
                .flatMap(user -> staff.findById(user.id()))
                .map(link -> toResponse(link.getPharmacy()))
                .orElseThrow(PharmacyService::notRegistered);
    }

    /**
     * The approved pharmacy this staff member manages. Other modules call this before changing anything
     * on the pharmacy's behalf, so the pharmacy comes from the signed-in person and never from the client.
     */
    @Transactional(readOnly = true)
    public ManagedPharmacy requireOwnApproved(String subject) {
        UserAccount user = identityService.findBySubject(subject).orElseThrow(PharmacyService::notRegistered);
        if (user.role() != Role.PHARMACY_STAFF) {
            throw new ForbiddenException("FORBIDDEN", "Only pharmacy staff can do this.");
        }
        Pharmacy pharmacy = staff.findById(user.id()).map(PharmacyStaff::getPharmacy).orElseThrow(PharmacyService::notRegistered);
        if (pharmacy.getStatus() != PharmacyStatus.APPROVED) {
            throw new ConflictException("PHARMACY_NOT_APPROVED", "This pharmacy has not been approved.");
        }
        return new ManagedPharmacy(pharmacy.getId(), user.id());
    }

    private static NotFoundException notRegistered() {
        return new NotFoundException("PHARMACY_NOT_REGISTERED", "You have not registered a pharmacy.");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private MyPharmacyResponse toResponse(Pharmacy pharmacy) {
        LocalityResponse town = locationService.findLocalities(List.of(pharmacy.getLocalityId())).stream()
                .findFirst()
                .orElse(null);
        return new MyPharmacyResponse(
                pharmacy.getId(),
                pharmacy.getName(),
                pharmacy.getLocalityId(),
                town == null ? null : town.name(),
                town == null ? null : town.districtName(),
                pharmacy.getAddress(),
                pharmacy.getPhone(),
                pharmacy.getStatus(),
                pharmacy.getRejectionReason(),
                pharmacy.getCreatedAt());
    }
}
