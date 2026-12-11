-- Local users, keyed by the token subject. No name, email or phone is stored (ADR 0005).

CREATE TABLE app_user (
    id         bigint       GENERATED ALWAYS AS IDENTITY,
    subject    varchar(255) NOT NULL,
    role       varchar(20)  NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT app_user_pk PRIMARY KEY (id),
    CONSTRAINT app_user_subject_uk UNIQUE (subject),
    CONSTRAINT app_user_subject_not_blank_ck CHECK (btrim(subject) <> ''),
    CONSTRAINT app_user_role_ck CHECK (role IN ('ADMIN', 'PHARMACY_STAFF'))
);
