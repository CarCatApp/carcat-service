-- Admin push screen templates. Hibernate ddl-auto=update also creates the table
-- and the campaign copy columns. Not run on boot.
CREATE TABLE IF NOT EXISTS push_payload_templates (
    id bigserial PRIMARY KEY,
    name varchar(80) NOT NULL,
    version varchar(8) NOT NULL,
    screen varchar(64) NOT NULL,
    payload_type varchar(64) NOT NULL,
    link varchar(500)
);

ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS payload_v varchar(8);
ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS payload_screen varchar(64);
ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS payload_type varchar(64);
ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS payload_link varchar(500);
ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS promo_code varchar(64);
ALTER TABLE push_campaigns ADD COLUMN IF NOT EXISTS promo_id bigint;
