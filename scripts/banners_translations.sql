-- One banner stores az, en and ru. Existing title, description and context stay the
-- legacy language named by lang (a blank lang is az). The new columns are the other languages.
-- Not run on boot. Hibernate ddl-auto=update also adds these columns.

ALTER TABLE banners ADD COLUMN IF NOT EXISTS title_en VARCHAR(255);
ALTER TABLE banners ADD COLUMN IF NOT EXISTS title_ru VARCHAR(255);
ALTER TABLE banners ADD COLUMN IF NOT EXISTS description_en VARCHAR(4000);
ALTER TABLE banners ADD COLUMN IF NOT EXISTS description_ru VARCHAR(4000);
ALTER TABLE banners ADD COLUMN IF NOT EXISTS context_en VARCHAR(4000);
ALTER TABLE banners ADD COLUMN IF NOT EXISTS context_ru VARCHAR(4000);
