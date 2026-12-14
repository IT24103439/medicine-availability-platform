-- User reports of incorrect availability or pharmacy information. A report never changes data by
-- itself. No reporter identity is stored (ADR 0006): the table has no user, address or contact column.

CREATE TABLE report (
    id           uuid          NOT NULL DEFAULT gen_random_uuid(),
    pharmacy_id  uuid          NOT NULL,
    medicine_id  uuid,
    report_type  varchar(40)   NOT NULL,
    description  varchar(1000) NOT NULL,
    status       varchar(20)   NOT NULL DEFAULT 'OPEN',
    created_at   timestamptz   NOT NULL DEFAULT now(),
    resolved_by  bigint,
    resolved_at  timestamptz,
    CONSTRAINT report_pk PRIMARY KEY (id),
    CONSTRAINT report_pharmacy_fk FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id),
    CONSTRAINT report_medicine_fk FOREIGN KEY (medicine_id) REFERENCES medicine (id),
    CONSTRAINT report_resolved_by_fk FOREIGN KEY (resolved_by) REFERENCES app_user (id),
    CONSTRAINT report_type_ck CHECK (report_type IN ('INCORRECT_AVAILABILITY', 'INCORRECT_PHARMACY_INFORMATION')),
    CONSTRAINT report_status_ck CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    -- The column type caps the length; this keeps blank and very short text out.
    CONSTRAINT report_description_length_ck CHECK (char_length(btrim(description)) >= 10),
    -- A reviewer and a review time are recorded together, and every closed report has both.
    CONSTRAINT report_resolution_complete_ck CHECK ((resolved_by IS NULL) = (resolved_at IS NULL)),
    CONSTRAINT report_resolution_status_ck CHECK ((status = 'OPEN') = (resolved_at IS NULL))
);
