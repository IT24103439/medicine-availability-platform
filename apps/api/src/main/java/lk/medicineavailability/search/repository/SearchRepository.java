package lk.medicineavailability.search.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Read-only queries over the tables of other modules. Search owns no data, so it reads them
 * directly with SQL instead of going through their entities.
 */
@Repository
public class SearchRepository {

    // Only approved pharmacies and catalogued medicines are public. The search term is matched with
    // ILIKE so the trigram indexes on name and generic_name can be used.
    private static final String FROM_AND_FILTERS = """
            from availability a
            join pharmacy ph on ph.id = a.pharmacy_id and ph.status = 'APPROVED'
            join medicine m on m.id = a.medicine_id and m.active
            join locality l on l.id = ph.locality_id
            join district d on d.id = l.district_id
            where (m.name ilike :medicinePattern escape '\\' or m.generic_name ilike :medicinePattern escape '\\')
              and (l.name ilike :locationPattern escape '\\' or d.name ilike :locationPattern escape '\\')
            """;

    // Fresh available first, then fresh unavailable, then outdated. This must agree with the
    // freshness rule: a confirmation is outdated only when it is older than the cutoff.
    private static final String ORDER_BY = """
            order by case when a.last_confirmed_at < :cutoff then 2
                          when a.status = 'AVAILABLE' then 0
                          else 1 end,
                     a.last_confirmed_at desc, ph.name, ph.id, m.id
            """;

    private final JdbcClient jdbc;

    public SearchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<SearchRow> find(
            String medicinePattern, String locationPattern, Instant cutoff, int limit, long offset) {
        return jdbc.sql("""
                        select ph.id as pharmacy_id, ph.name as pharmacy_name, ph.address,
                               l.name as locality_name, d.name as district_name,
                               m.id as medicine_id, m.name as medicine_name, m.strength, m.dosage_form,
                               a.status, a.last_confirmed_at
                        """ + FROM_AND_FILTERS + ORDER_BY + "limit :limit offset :offset")
                .param("medicinePattern", medicinePattern)
                .param("locationPattern", locationPattern)
                .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNumber) -> new SearchRow(
                        rs.getObject("pharmacy_id", UUID.class),
                        rs.getString("pharmacy_name"),
                        rs.getString("address"),
                        rs.getString("locality_name"),
                        rs.getString("district_name"),
                        rs.getObject("medicine_id", UUID.class),
                        rs.getString("medicine_name"),
                        rs.getString("strength"),
                        rs.getString("dosage_form"),
                        rs.getString("status"),
                        rs.getObject("last_confirmed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    public long count(String medicinePattern, String locationPattern) {
        return jdbc.sql("select count(*) " + FROM_AND_FILTERS)
                .param("medicinePattern", medicinePattern)
                .param("locationPattern", locationPattern)
                .query(Long.class)
                .single();
    }
}
