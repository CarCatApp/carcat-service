-- CDK-152. Null means show amounts (shares created before the flag).
-- Hibernate ddl-auto=update also adds this column. Not run on boot.
ALTER TABLE digital_history_reports ADD COLUMN IF NOT EXISTS include_amounts boolean;
