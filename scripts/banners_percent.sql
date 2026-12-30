-- Optional banner percent. Hibernate ddl-auto=update also adds the column.
-- Not run on boot. Null means mobile hides the badge.

ALTER TABLE banners ADD COLUMN IF NOT EXISTS percent INTEGER;
