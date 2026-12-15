package lk.medicineavailability.catalog.repository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import lk.medicineavailability.catalog.domain.Medicine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicineRepository extends JpaRepository<Medicine, UUID> {

    boolean existsByIdAndActiveTrue(UUID id);

    /** {@code pattern} is a lower-case LIKE pattern in which {@code \} escapes wildcards. */
    @Query("""
            select m from Medicine m
            where m.active in :states
              and (lower(m.name) like :pattern escape '\\'
                   or lower(coalesce(m.genericName, '')) like :pattern escape '\\')
            """)
    Page<Medicine> search(
            @Param("pattern") String pattern, @Param("states") Collection<Boolean> states, Pageable pageable);

    /** Finds the entry with the same name, strength and form, ignoring case; the arguments are lower-case. */
    @Query("""
            select m.id from Medicine m
            where lower(m.name) = :name
              and lower(coalesce(m.strength, '')) = :strength
              and lower(coalesce(m.dosageForm, '')) = :dosageForm
            """)
    Optional<UUID> findIdByIdentity(
            @Param("name") String name, @Param("strength") String strength, @Param("dosageForm") String dosageForm);
}
