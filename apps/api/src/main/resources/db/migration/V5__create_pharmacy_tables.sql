-- Pharmacies, their registration lifecycle, and the staff member who manages each one.

CREATE TABLE pharmacy (
    id               uuid         NOT NULL DEFAULT gen_random_uuid(),
    name             varchar(150) NOT NULL,
    locality_id      bigint       NOT NULL,
    address          varchar(255) NOT NULL,
    phone            varchar(20),
    status           varchar(20)  NOT NULL DEFAULT 'PENDING',
    registered_by    bigint       NOT NULL,
    reviewed_by      bigint,
    reviewed_at      timestamptz,
    rejection_reason varchar(500),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    version          bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pharmacy_pk PRIMARY KEY (id),
    CONSTRAINT pharmacy_locality_fk FOREIGN KEY (locality_id) REFERENCES locality (id),
    CONSTRAINT pharmacy_registered_by_fk FOREIGN KEY (registered_by) REFERENCES app_user (id),
    CONSTRAINT pharmacy_reviewed_by_fk FOREIGN KEY (reviewed_by) REFERENCES app_user (id),
    CONSTRAINT pharmacy_name_not_blank_ck CHECK (btrim(name) <> ''),
    CONSTRAINT pharmacy_address_not_blank_ck CHECK (btrim(address) <> ''),
    CONSTRAINT pharmacy_phone_format_ck CHECK (phone IS NULL OR phone ~ '^\+?[0-9 ]{9,19}$'),
    CONSTRAINT pharmacy_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    -- A reviewer and a review time are recorded together, and every decided pharmacy has both.
    CONSTRAINT pharmacy_review_complete_ck CHECK ((reviewed_by IS NULL) = (reviewed_at IS NULL)),
    CONSTRAINT pharmacy_review_required_ck CHECK (status = 'PENDING' OR reviewed_at IS NOT NULL),
    CONSTRAINT pharmacy_rejection_reason_ck CHECK (
        (status = 'REJECTED') = (rejection_reason IS NOT NULL AND btrim(rejection_reason) <> '')
    )
);

-- Search filters approved pharmacies by locality.
CREATE INDEX pharmacy_locality_status_idx ON pharmacy (locality_id, status);

-- A user belongs to at most one pharmacy. Version 1 allows only the registering user (ADR 0011).
CREATE TABLE pharmacy_staff (
    user_id     bigint NOT NULL,
    pharmacy_id uuid   NOT NULL,
    CONSTRAINT pharmacy_staff_pk PRIMARY KEY (user_id),
    CONSTRAINT pharmacy_staff_user_fk FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT pharmacy_staff_pharmacy_fk FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id)
);
