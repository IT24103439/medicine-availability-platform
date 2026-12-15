package lk.medicineavailability.location;

import java.util.Collection;
import java.util.List;
import lk.medicineavailability.location.repository.LocalityRepository;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask the location module. */
@Service
public class LocationService {

    private final LocalityRepository localities;

    public LocationService(LocalityRepository localities) {
        this.localities = localities;
    }

    @Transactional(readOnly = true)
    public boolean localityExists(Long localityId) {
        return localities.existsById(localityId);
    }

    /** The named towns for a set of ids, in one query. Ids that do not exist are left out. */
    @Transactional(readOnly = true)
    public List<LocalityResponse> findLocalities(Collection<Long> localityIds) {
        if (localityIds.isEmpty()) {
            return List.of();
        }
        return localities.findAllWithDistrictByIdIn(localityIds).stream()
                .map(locality -> new LocalityResponse(
                        locality.getId(), locality.getName(), locality.getDistrict().getName()))
                .toList();
    }

    /** The towns of one district, in alphabetical order. An unknown district has none. */
    @Transactional(readOnly = true)
    public PageResponse<LocalityResponse> listLocalities(String districtName, int page, int size) {
        Page<LocalityResponse> result = localities
                .findByDistrictName(districtName.trim(), PageRequest.of(page, size))
                .map(locality -> new LocalityResponse(
                        locality.getId(), locality.getName(), locality.getDistrict().getName()));
        return PageResponse.of(result.getContent(), page, size, result.getTotalElements());
    }
}
