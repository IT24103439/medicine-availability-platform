package lk.medicineavailability.location;

import lk.medicineavailability.location.repository.LocalityRepository;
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
}
