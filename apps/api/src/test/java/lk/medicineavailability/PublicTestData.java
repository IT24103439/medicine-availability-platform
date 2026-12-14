package lk.medicineavailability;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Inserts the rows that the public read tests need. Callers roll back through a test transaction. */
public class PublicTestData {

    private final JdbcTemplate jdbc;
    private final Instant now;
    private final Long userId;

    public PublicTestData(JdbcTemplate jdbc, Instant now) {
        this.jdbc = jdbc;
        this.now = now;
        this.userId = jdbc.queryForObject(
                "insert into app_user (subject, role) values ('staff-subject', 'PHARMACY_STAFF') returning id",
                Long.class);
    }

    public Long locality(String district, String name) {
        return jdbc.queryForObject(
                "insert into locality (district_id, name) select id, ? from district where name = ? returning id",
                Long.class, name, district);
    }

    public UUID pharmacy(String name, Long localityId, String status) {
        return pharmacy(name, localityId, status, null);
    }

    public UUID pharmacy(String name, Long localityId, String status, String phone) {
        boolean decided = !status.equals("PENDING");
        return jdbc.queryForObject(
                "insert into pharmacy (name, locality_id, address, phone, status, registered_by, reviewed_by,"
                        + " reviewed_at, rejection_reason) values (?, ?, '72 Peradeniya Road', ?, ?, ?, ?, ?, ?)"
                        + " returning id",
                UUID.class, name, localityId, phone, status, userId, decided ? userId : null,
                decided ? Timestamp.from(now) : null, status.equals("REJECTED") ? "Incomplete details" : null);
    }

    public UUID medicine(String name, String generic, String strength, String form, boolean active) {
        return jdbc.queryForObject(
                "insert into medicine (name, generic_name, strength, dosage_form, active) values (?, ?, ?, ?, ?)"
                        + " returning id",
                UUID.class, name, generic, strength, form, active);
    }

    public void listed(UUID pharmacy, UUID medicine, String status, Instant confirmedAt) {
        jdbc.update(
                "insert into availability (pharmacy_id, medicine_id, status, last_confirmed_at, updated_by)"
                        + " values (?, ?, ?, ?, ?)",
                pharmacy, medicine, status, Timestamp.from(confirmedAt), userId);
    }
}
