-- The medicine catalogue, maintained by administrators. Pharmacies pick from it and never add to it.

CREATE TABLE medicine (
    id           uuid         NOT NULL DEFAULT gen_random_uuid(),
    name         varchar(150) NOT NULL,
    generic_name varchar(150),
    strength     varchar(50),
    dosage_form  varchar(50),
    active       boolean      NOT NULL DEFAULT true,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT medicine_pk PRIMARY KEY (id),
    CONSTRAINT medicine_name_not_blank_ck CHECK (btrim(name) <> ''),
    CONSTRAINT medicine_generic_name_not_blank_ck CHECK (generic_name IS NULL OR btrim(generic_name) <> ''),
    CONSTRAINT medicine_strength_not_blank_ck CHECK (strength IS NULL OR btrim(strength) <> ''),
    CONSTRAINT medicine_dosage_form_not_blank_ck CHECK (dosage_form IS NULL OR btrim(dosage_form) <> '')
);

-- One catalogue entry per name, strength and form, ignoring letter case.
CREATE UNIQUE INDEX medicine_identity_uk
    ON medicine (lower(name), coalesce(lower(strength), ''), coalesce(lower(dosage_form), ''));

-- Public search matches medicine names with trigram similarity (ADR 0003).
CREATE INDEX medicine_name_trgm_idx ON medicine USING gin (name gin_trgm_ops);
