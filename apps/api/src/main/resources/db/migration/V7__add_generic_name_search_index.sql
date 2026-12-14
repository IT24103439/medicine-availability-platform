-- Search matches a typed term against the medicine name and the generic name, so the generic
-- name needs the same trigram index that the name already has.
CREATE INDEX medicine_generic_name_trgm_idx ON medicine USING gin (generic_name gin_trgm_ops);
