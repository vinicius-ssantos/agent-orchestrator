ALTER TABLE ao_goal DROP CONSTRAINT ao_goal_plan_revision_check;
ALTER TABLE ao_goal ADD CONSTRAINT ao_goal_plan_revision_check CHECK (plan_revision BETWEEN 1 AND 4);

CREATE TABLE ao_plan_revision (
    tenant varchar(96) NOT NULL,
    goal_id varchar(96) NOT NULL,
    revision bigint NOT NULL CHECK (revision BETWEEN 1 AND 4),
    plan_payload text NOT NULL,
    journal_seq bigint NOT NULL,
    request_id uuid,
    cause varchar(24),
    target_task varchar(96),
    PRIMARY KEY (tenant, goal_id, revision),
    UNIQUE (tenant, goal_id, request_id),
    UNIQUE (tenant, goal_id, journal_seq),
    FOREIGN KEY (tenant, goal_id, journal_seq) REFERENCES ao_journal(tenant, goal_id, seq),
    FOREIGN KEY (tenant, goal_id, target_task) REFERENCES ao_task(tenant, goal_id, task_id),
    CHECK ((revision = 1 AND journal_seq = 1 AND request_id IS NULL AND cause IS NULL AND target_task IS NULL)
        OR (revision > 1 AND request_id IS NOT NULL AND target_task IS NOT NULL AND cause IS NOT NULL
            AND cause IN ('CONTRACT_CHANGED','EVIDENCE_REJECTED','NO_PROGRESS')))
);

INSERT INTO ao_plan_revision (tenant, goal_id, revision, plan_payload, journal_seq)
SELECT tenant, goal_id, plan_revision, plan_payload, 1 FROM ao_goal;

ALTER TABLE ao_goal ADD CONSTRAINT ao_goal_active_plan
    FOREIGN KEY (tenant, goal_id, plan_revision) REFERENCES ao_plan_revision(tenant, goal_id, revision)
    DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE ao_attempt ADD COLUMN plan_revision bigint NOT NULL DEFAULT 1;
ALTER TABLE ao_attempt ALTER COLUMN plan_revision DROP DEFAULT;
ALTER TABLE ao_attempt ADD CONSTRAINT ao_attempt_plan
    FOREIGN KEY (tenant, goal_id, plan_revision) REFERENCES ao_plan_revision(tenant, goal_id, revision);
