-- The current availability of a medicine at a pharmacy. Current state only, no history (ADR 0008).
-- The public status is derived at read time from status and last_confirmed_at, so stored status
-- is only ever AVAILABLE or UNAVAILABLE and no quantity is kept.

CREATE TABLE availability (
    pharmacy_id       uuid        NOT NULL,
    medicine_id       uuid        NOT NULL,
    status            varchar(20) NOT NULL,
    last_confirmed_at timestamptz NOT NULL,
    updated_by        bigint      NOT NULL,
    CONSTRAINT availability_pk PRIMARY KEY (pharmacy_id, medicine_id),
    CONSTRAINT availability_pharmacy_fk FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id),
    CONSTRAINT availability_medicine_fk FOREIGN KEY (medicine_id) REFERENCES medicine (id),
    CONSTRAINT availability_updated_by_fk FOREIGN KEY (updated_by) REFERENCES app_user (id),
    CONSTRAINT availability_status_ck CHECK (status IN ('AVAILABLE', 'UNAVAILABLE'))
);

-- Search looks up the pharmacies that list a given medicine. The primary key already serves
-- lookups by pharmacy.
CREATE INDEX availability_medicine_idx ON availability (medicine_id);
