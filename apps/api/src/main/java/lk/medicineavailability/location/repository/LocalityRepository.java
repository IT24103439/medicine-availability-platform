package lk.medicineavailability.location.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lk.medicineavailability.location.domain.District;
import lk.medicineavailability.location.domain.Locality;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LocalityRepository extends JpaRepository<Locality, Long> {

    @Query("select l from Locality l join fetch l.district where l.id in :ids")
    List<Locality> findAllWithDistrictByIdIn(@Param("ids") Collection<Long> ids);

    // The district is fetched in the same query so listing a page does not load it row by row.
    @Query(
            value = "select l from Locality l join fetch l.district d where lower(d.name) = lower(:district) order by l.name",
            countQuery = "select count(l) from Locality l where lower(l.district.name) = lower(:district)")
    Page<Locality> findByDistrictName(@Param("district") String district, Pageable pageable);

    @Query("select d from District d where lower(d.name) = lower(:name)")
    Optional<District> findDistrictByName(@Param("name") String name);

    @Query(
            value = "select l from Locality l join fetch l.district d order by d.name, l.name, l.id",
            countQuery = "select count(l) from Locality l")
    Page<Locality> findAllWithDistrict(Pageable pageable);

    @Query("select count(l) > 0 from Locality l where l.district.id = :districtId and lower(l.name) = lower(:name)"
            + " and (:excludedId is null or l.id <> :excludedId)")
    boolean nameTaken(
            @Param("districtId") Long districtId, @Param("name") String name, @Param("excludedId") Long excludedId);
}
