package lk.medicineavailability.pharmacy;

import java.util.UUID;
import lk.medicineavailability.pharmacy.domain.PharmacyStatus;
import lk.medicineavailability.pharmacy.repository.PharmacyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask the pharmacy module. */
@Service
public class PharmacyService {

    private final PharmacyRepository repository;

    public PharmacyService(PharmacyRepository repository) {
        this.repository = repository;
    }

    /** True only for a pharmacy that exists and is approved, the only kind the public can see. */
    @Transactional(readOnly = true)
    public boolean isApproved(UUID pharmacyId) {
        return repository.existsByIdAndStatus(pharmacyId, PharmacyStatus.APPROVED);
    }
}
