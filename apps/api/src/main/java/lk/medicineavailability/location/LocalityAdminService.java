package lk.medicineavailability.location;

import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.location.domain.District;
import lk.medicineavailability.location.domain.Locality;
import lk.medicineavailability.location.repository.LocalityRepository;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators maintain the towns that pharmacies can be registered in. The role is checked here,
 * from the database, on every call. Localities are renamed but never deleted, because pharmacies
 * refer to them and this module must not depend on the pharmacy module to check that.
 */
@Service
public class LocalityAdminService {

    private final LocalityRepository localities;
    private final LocationService locationService;
    private final IdentityService identityService;

    public LocalityAdminService(
            LocalityRepository localities, LocationService locationService, IdentityService identityService) {
        this.localities = localities;
        this.locationService = locationService;
        this.identityService = identityService;
    }

    /** One district when {@code districtName} is given, otherwise every locality grouped by district. */
    @Transactional(readOnly = true)
    public PageResponse<LocalityResponse> list(String subject, String districtName, int page, int size) {
        requireAdmin(subject);
        if (districtName != null && !districtName.isBlank()) {
            return locationService.listLocalities(districtName, page, size);
        }
        Page<Locality> result = localities.findAllWithDistrict(PageRequest.of(page, size));
        return PageResponse.of(
                result.stream().map(LocalityAdminService::toResponse).toList(), page, size, result.getTotalElements());
    }

    @Transactional
    public LocalityResponse create(String subject, LocalityRequest request) {
        requireAdmin(subject);
        District district = localities.findDistrictByName(request.districtName().trim())
                .orElseThrow(() -> new NotFoundException("DISTRICT_NOT_FOUND", "District not found."));
        String name = request.name().trim();
        requireNameFree(district.getId(), name, null);
        return toResponse(localities.saveAndFlush(new Locality(district, name)));
    }

    @Transactional
    public LocalityResponse rename(String subject, Long localityId, LocalityRenameRequest request) {
        requireAdmin(subject);
        Locality locality = localities.findById(localityId)
                .orElseThrow(() -> new NotFoundException("LOCALITY_NOT_FOUND", "Locality not found."));
        String name = request.name().trim();
        // Checked before the change, because a query inside the transaction would write the change first.
        requireNameFree(locality.getDistrict().getId(), name, localityId);
        locality.rename(name);
        return toResponse(localities.saveAndFlush(locality));
    }

    private void requireNameFree(Long districtId, String name, Long excludedId) {
        if (localities.nameTaken(districtId, name, excludedId)) {
            throw new ConflictException("LOCALITY_ALREADY_EXISTS", "This district already has a locality with that name.");
        }
    }

    private void requireAdmin(String subject) {
        identityService.findBySubject(subject)
                .filter(user -> user.role() == Role.ADMIN)
                .orElseThrow(() -> new ForbiddenException("FORBIDDEN", "Only administrators can do this."));
    }

    private static LocalityResponse toResponse(Locality locality) {
        return new LocalityResponse(locality.getId(), locality.getName(), locality.getDistrict().getName());
    }
}
