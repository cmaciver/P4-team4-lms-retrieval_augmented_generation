-- User ids are identity-service UUIDs (docs/ADR/M2-M5-decisions.md), stored as CHAR(36) like the other services.
-- Old numeric ids become 00000000-0000-0000-0000-<hex>, the same rule catalog and review use.
ALTER TABLE enrollments MODIFY COLUMN user_id CHAR(36) NOT NULL;
UPDATE enrollments
SET user_id = CONCAT('00000000-0000-0000-0000-', LPAD(LOWER(HEX(CAST(user_id AS UNSIGNED))), 12, '0'))
WHERE user_id NOT LIKE '%-%';

ALTER TABLE attempts MODIFY COLUMN user_id CHAR(36) NOT NULL;
UPDATE attempts
SET user_id = CONCAT('00000000-0000-0000-0000-', LPAD(LOWER(HEX(CAST(user_id AS UNSIGNED))), 12, '0'))
WHERE user_id NOT LIKE '%-%';
