-- Districts and the towns and cities inside them, used to filter search results.
-- Districts are fixed reference data. Localities are maintained by administrators.

CREATE TABLE district (
    id   bigint      GENERATED ALWAYS AS IDENTITY,
    name varchar(50) NOT NULL,
    CONSTRAINT district_pk PRIMARY KEY (id),
    CONSTRAINT district_name_uk UNIQUE (name)
);

CREATE TABLE locality (
    id          bigint       GENERATED ALWAYS AS IDENTITY,
    district_id bigint       NOT NULL,
    name        varchar(100) NOT NULL,
    CONSTRAINT locality_pk PRIMARY KEY (id),
    CONSTRAINT locality_district_fk FOREIGN KEY (district_id) REFERENCES district (id),
    CONSTRAINT locality_name_not_blank_ck CHECK (btrim(name) <> '')
);

-- One name per district regardless of letter case, so "Kandy" and "kandy" cannot both exist.
-- The leading district_id column also serves lookups of a district's localities.
CREATE UNIQUE INDEX locality_district_name_uk ON locality (district_id, lower(name));

INSERT INTO district (name) VALUES
    ('Ampara'),
    ('Anuradhapura'),
    ('Badulla'),
    ('Batticaloa'),
    ('Colombo'),
    ('Galle'),
    ('Gampaha'),
    ('Hambantota'),
    ('Jaffna'),
    ('Kalutara'),
    ('Kandy'),
    ('Kegalle'),
    ('Kilinochchi'),
    ('Kurunegala'),
    ('Mannar'),
    ('Matale'),
    ('Matara'),
    ('Monaragala'),
    ('Mullaitivu'),
    ('Nuwara Eliya'),
    ('Polonnaruwa'),
    ('Puttalam'),
    ('Ratnapura'),
    ('Trincomalee'),
    ('Vavuniya');
