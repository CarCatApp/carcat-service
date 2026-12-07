-- Deep-link contract v1 (CDK-143 / CDK-140 / CDK-148).
-- Elle çalıştır. Boot'ta bağlanmaz (no-deploy-sql).
-- ddl-auto=update kolonları da ekleyebilir; prod'da bu script tercih edilir.

-- 1) notifications: list deep-link field'leri
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS contract_version varchar(8);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS screen varchar(64);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS car_id varchar(32);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS item_code varchar(64);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS branch_id varchar(32);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS booking_id varchar(32);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS service_id varchar(32);

-- 2) Feature flags (default HIDDEN). Idempotent: name unique.
INSERT INTO feature_flag (name, description, default_state, min_available_version, created_at, updated_at)
SELECT 'DEEP_LINK_ROUTER',
       'Owner App deep-link router (push + carcat:// + https). FE: only ENABLED uses new router.',
       'HIDDEN',
       '0.0.0',
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM feature_flag WHERE name = 'DEEP_LINK_ROUTER' AND deleted_at IS NULL);

INSERT INTO feature_flag (name, description, default_state, min_available_version, created_at, updated_at)
SELECT 'PUSH_MAINTENANCE_REMINDERS',
       'BE send gate for maintenance threshold reminders (CDK-139).',
       'HIDDEN',
       '0.0.0',
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM feature_flag WHERE name = 'PUSH_MAINTENANCE_REMINDERS' AND deleted_at IS NULL);

INSERT INTO feature_flag (name, description, default_state, min_available_version, created_at, updated_at)
SELECT 'PUSH_MILEAGE_REMINDERS',
       'BE send gate for mileage-update reminders (CDK-139).',
       'HIDDEN',
       '0.0.0',
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM feature_flag WHERE name = 'PUSH_MILEAGE_REMINDERS' AND deleted_at IS NULL);

-- 3) Role states USER + BOSS = HIDDEN (FE missing/HIDDEN = eski davranış)
INSERT INTO feature_flag_role_state (flag_id, role, state)
SELECT f.id, r.role, 'HIDDEN'
FROM feature_flag f
CROSS JOIN (VALUES ('USER'), ('BOSS')) AS r(role)
WHERE f.name IN ('DEEP_LINK_ROUTER', 'PUSH_MAINTENANCE_REMINDERS', 'PUSH_MILEAGE_REMINDERS')
  AND f.deleted_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM feature_flag_role_state s
      WHERE s.flag_id = f.id AND s.role = r.role
  );
