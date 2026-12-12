CREATE TABLE ao_budget (
 tenant varchar(96) NOT NULL, budget_id varchar(96) NOT NULL,
 limit_units bigint NOT NULL CHECK(limit_units BETWEEN 1 AND 1000000000),
 reserved_units bigint NOT NULL DEFAULT 0 CHECK(reserved_units>=0),
 spent_units bigint NOT NULL DEFAULT 0 CHECK(spent_units>=0),
 CHECK(spent_units<=limit_units AND reserved_units<=limit_units-spent_units),
 PRIMARY KEY(tenant,budget_id)
);
CREATE TABLE ao_grant (
 tenant varchar(96) NOT NULL, grant_id uuid NOT NULL, token_hash char(64) NOT NULL UNIQUE,
 principal varchar(96) NOT NULL, repository varchar(201) NOT NULL, commit_sha char(40) NOT NULL,
 workspace_ref varchar(96) NOT NULL, policy_ref varchar(96) NOT NULL, budget_id varchar(96) NOT NULL,
 tool varchar(32) NOT NULL CHECK(tool='fixture.hash'), expires timestamptz NOT NULL, revoked boolean NOT NULL DEFAULT false,
 PRIMARY KEY(tenant,grant_id), FOREIGN KEY(tenant,budget_id) REFERENCES ao_budget(tenant,budget_id)
);
CREATE TABLE ao_admission (
 tenant varchar(96) NOT NULL, operation_id uuid NOT NULL, grant_id uuid NOT NULL, budget_id varchar(96) NOT NULL,
 goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL, attempt_id uuid NOT NULL,
 request_digest char(64) NOT NULL, deadline timestamptz NOT NULL,
 state varchar(16) NOT NULL CHECK(state IN ('RESERVED','STARTED','COMPLETED','CANCELLED','UNKNOWN')),
 observed_units bigint CHECK(observed_units IN (0,1)), result_digest char(64), event_seq bigint NOT NULL DEFAULT 0 CHECK(event_seq>=0),
 CHECK((state='COMPLETED' AND observed_units IS NOT NULL AND observed_units=1 AND result_digest IS NOT NULL)
    OR (state='CANCELLED' AND observed_units IS NOT NULL AND observed_units=0 AND result_digest IS NULL)
    OR (state IN ('RESERVED','STARTED','UNKNOWN') AND observed_units IS NULL AND result_digest IS NULL)),
 PRIMARY KEY(tenant,operation_id), UNIQUE(tenant,goal_id,task_id,attempt_id),
 FOREIGN KEY(tenant,grant_id) REFERENCES ao_grant(tenant,grant_id),
 FOREIGN KEY(tenant,budget_id) REFERENCES ao_budget(tenant,budget_id),
 FOREIGN KEY(tenant,goal_id,task_id,attempt_id) REFERENCES ao_attempt(tenant,goal_id,task_id,attempt_id)
);
CREATE TABLE ao_execution_event (
 tenant varchar(96) NOT NULL, operation_id uuid NOT NULL, seq bigint NOT NULL CHECK(seq>0), kind varchar(48) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
 PRIMARY KEY(tenant,operation_id,seq), FOREIGN KEY(tenant,operation_id) REFERENCES ao_admission(tenant,operation_id)
);
