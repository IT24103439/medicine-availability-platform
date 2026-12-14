package lk.medicineavailability.search.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.medicineavailability.search.PharmacyDetailsResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Read-only queries behind the public pharmacy page. Only approved pharmacies are visible. */
@Repository
public class PharmacyViewRepository {

    private static final String LISTED_MEDICINES = """
            from availability a
            join medicine m on m.id = a.medicine_id and m.active
            where a.pharmacy_id = :pharmacyId
            """;

    private final JdbcClient jdbc;

    public PharmacyViewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<PharmacyDetailsResponse> findApproved(UUID pharmacyId) {
        return jdbc.sql("""
                        select ph.id, ph.name, ph.address, ph.phone, l.name as locality_name, d.name as district_name
                        from pharmacy ph
                        join locality l on l.id = ph.locality_id
                        join district d on d.id = l.district_id
                        where ph.id = :pharmacyId and ph.status = 'APPROVED'
                        """)
                .param("pharmacyId", pharmacyId)
                .query((rs, rowNumber) -> new PharmacyDetailsResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getString("address"),
                        rs.getString("phone"),
                        rs.getString("locality_name"),
                        rs.getString("district_name")))
                .optional();
    }

    public boolean isApproved(UUID pharmacyId) {
        return jdbc.sql("select exists (select 1 from pharmacy where id = :pharmacyId and status = 'APPROVED')")
                .param("pharmacyId", pharmacyId)
                .query(Boolean.class)
                .single();
    }

    public List<PharmacyAvailabilityRow> findListedMedicines(UUID pharmacyId, int limit, long offset) {
        return jdbc.sql("""
                        select m.id as medicine_id, m.name as medicine_name, m.strength, m.dosage_form,
                               a.status, a.last_confirmed_at
                        """ + LISTED_MEDICINES + """
                        order by m.name, m.strength, m.dosage_form, m.id
                        limit :limit offset :offset
                        """)
                .param("pharmacyId", pharmacyId)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNumber) -> new PharmacyAvailabilityRow(
                        rs.getObject("medicine_id", UUID.class),
                        rs.getString("medicine_name"),
                        rs.getString("strength"),
                        rs.getString("dosage_form"),
                        rs.getString("status"),
                        rs.getObject("last_confirmed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    public long countListedMedicines(UUID pharmacyId) {
        return jdbc.sql("select count(*) " + LISTED_MEDICINES)
                .param("pharmacyId", pharmacyId)
                .query(Long.class)
                .single();
    }
}
