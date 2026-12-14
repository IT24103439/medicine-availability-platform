package lk.medicineavailability.location.repository;

import lk.medicineavailability.location.domain.Locality;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LocalityRepository extends JpaRepository<Locality, Long> {

    // The district is fetched in the same query so listing a page does not load it row by row.
    @Query(
            value = "select l from Locality l join fetch l.district d where lower(d.name) = lower(:district) order by l.name",
            countQuery = "select count(l) from Locality l where lower(l.district.name) = lower(:district)")
    Page<Locality> findByDistrictName(@Param("district") String district, Pageable pageable);
}
