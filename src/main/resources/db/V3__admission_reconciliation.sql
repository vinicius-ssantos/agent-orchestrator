ALTER TABLE ao_goal ADD COLUMN execution_mode varchar(24) NOT NULL DEFAULT 'LEGACY_FIXTURE' CHECK(execution_mode IN ('LEGACY_FIXTURE','ADMISSION_FIXTURE'));
ALTER TABLE ao_task ADD COLUMN expected_fixture_digest char(64) CHECK(expected_fixture_digest ~ '^[0-9a-f]{64}$');
UPDATE ao_goal g SET execution_mode='ADMISSION_FIXTURE' WHERE EXISTS (SELECT 1 FROM ao_admission a WHERE a.tenant=g.tenant AND a.goal_id=g.goal_id);
ALTER TABLE ao_evidence DROP CONSTRAINT ao_evidence_verifier_check;
ALTER TABLE ao_evidence ADD CONSTRAINT ao_evidence_verifier_check CHECK(verifier IN ('deterministic-fixture-v1','admission-fixture-v1'));
