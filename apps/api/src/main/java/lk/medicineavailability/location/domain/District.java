package lk.medicineavailability.location.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One of the 25 districts of Sri Lanka. Seeded by migration and never changed by the application. */
@Entity
@Table(name = "district")
public class District {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    protected District() {
        // Required by JPA.
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
