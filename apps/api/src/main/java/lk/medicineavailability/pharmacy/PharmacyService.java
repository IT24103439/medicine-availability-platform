package lk.medicineavailability.pharmacy;

import java.util.UUID;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.identity.UserAccount;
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

    /** The pharmacy this person manages. Another person's pharmacy can never be reached from here. */
    @Transactional(readOnly = true)
    public MyPharmacyResponse findOwn(String subject) {
        return identityService.findBySubject(subject)
                .flatMap(user -> staff.findById(user.id()))
                .map(link -> toResponse(link.getPharmacy()))
                .orElseThrow(() -> new NotFoundException("PHARMACY_NOT_REGISTERED", "You have not registered a pharmacy."));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static MyPharmacyResponse toResponse(Pharmacy pharmacy) {
        return new MyPharmacyResponse(
                pharmacy.getId(),
                pharmacy.getName(),
                pharmacy.getLocalityId(),
                pharmacy.getAddress(),
                pharmacy.getPhone(),
                pharmacy.getStatus(),
                pharmacy.getRejectionReason(),
                pharmacy.getCreatedAt());
    }
}
