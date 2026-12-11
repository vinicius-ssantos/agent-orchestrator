CREATE SEQUENCE ao_fence_seq AS bigint MINVALUE 1 NO CYCLE;
CREATE TABLE ao_goal (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, parent_goal_id varchar(96),
 goal_payload text NOT NULL, plan_payload text NOT NULL, plan_revision bigint NOT NULL CHECK(plan_revision=1),
 deadline timestamptz NOT NULL, state varchar(24) NOT NULL CHECK(state IN ('PLANNED','ACTIVE','PAUSED','CANCELLING','CANCELLED','COMPLETED','BLOCKED','FAILED')),
 version bigint NOT NULL DEFAULT 0 CHECK(version>=0), event_seq bigint NOT NULL DEFAULT 0 CHECK(event_seq>=0),
 PRIMARY KEY(tenant,goal_id), FOREIGN KEY(tenant,parent_goal_id) REFERENCES ao_goal(tenant,goal_id),
 CHECK(parent_goal_id IS NULL OR parent_goal_id<>goal_id)
);
CREATE TABLE ao_task (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL,
 repository varchar(201) NOT NULL, commit_sha char(40) NOT NULL, resource_key varchar(300) NOT NULL,
 priority integer NOT NULL CHECK(priority BETWEEN 0 AND 100), max_attempts integer NOT NULL CHECK(max_attempts BETWEEN 1 AND 5),
 attempts integer NOT NULL DEFAULT 0 CHECK(attempts>=0 AND attempts<=max_attempts),
 state varchar(24) NOT NULL CHECK(state IN ('PLANNED','READY','ADMITTED','RUNNING','RECONCILING','VERIFYING','QUALIFIED','COMPLETED','BLOCKED','CANCELLING','CANCELLED','FAILED')),
 version bigint NOT NULL DEFAULT 0 CHECK(version>=0), available_at timestamptz NOT NULL DEFAULT clock_timestamp(), attempt_id uuid,
 failure_code varchar(32), CHECK(state<>'FAILED' OR (failure_code IS NOT NULL AND failure_code IN ('ATTEMPTS_EXHAUSTED','DEADLINE_EXPIRED'))),
 PRIMARY KEY(tenant,goal_id,task_id), FOREIGN KEY(tenant,goal_id) REFERENCES ao_goal(tenant,goal_id)
);
CREATE TABLE ao_dependency (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL, predecessor varchar(96) NOT NULL,
 PRIMARY KEY(tenant,goal_id,task_id,predecessor), CHECK(task_id<>predecessor),
 FOREIGN KEY(tenant,goal_id,task_id) REFERENCES ao_task(tenant,goal_id,task_id),
 FOREIGN KEY(tenant,goal_id,predecessor) REFERENCES ao_task(tenant,goal_id,task_id)
);
CREATE TABLE ao_attempt (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL, attempt_id uuid NOT NULL,
 worker_id varchar(96) NOT NULL, fence bigint NOT NULL UNIQUE CHECK(fence>0), lease_until timestamptz NOT NULL,
 state varchar(24) NOT NULL CHECK(state IN ('RUNNING','RECONCILING','VERIFYING','CANCELLED','FAILED','SETTLED')),
 PRIMARY KEY(tenant,goal_id,task_id,attempt_id), FOREIGN KEY(tenant,goal_id,task_id) REFERENCES ao_task(tenant,goal_id,task_id)
);
ALTER TABLE ao_task ADD CONSTRAINT ao_current_attempt FOREIGN KEY(tenant,goal_id,task_id,attempt_id)
 REFERENCES ao_attempt(tenant,goal_id,task_id,attempt_id);
CREATE TABLE ao_resource (
 tenant varchar(96) NOT NULL, resource_key varchar(300) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL, attempt_id uuid NOT NULL,
 PRIMARY KEY(tenant,resource_key), UNIQUE(tenant,goal_id,task_id),
 FOREIGN KEY(tenant,goal_id,task_id,attempt_id) REFERENCES ao_attempt(tenant,goal_id,task_id,attempt_id) DEFERRABLE INITIALLY DEFERRED
);
CREATE TABLE ao_local_result (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL, attempt_id uuid NOT NULL,
 digest char(64) NOT NULL, created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
 PRIMARY KEY(tenant,goal_id,task_id),
 FOREIGN KEY(tenant,goal_id,task_id,attempt_id) REFERENCES ao_attempt(tenant,goal_id,task_id,attempt_id)
);
CREATE TABLE ao_evidence (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL,
 attempt_id uuid NOT NULL, digest char(64) NOT NULL, verifier varchar(64) NOT NULL CHECK(verifier='deterministic-fixture-v1'),
 PRIMARY KEY(tenant,goal_id,task_id), FOREIGN KEY(tenant,goal_id,task_id,attempt_id) REFERENCES ao_attempt(tenant,goal_id,task_id,attempt_id)
);
CREATE TABLE ao_journal (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, seq bigint NOT NULL CHECK(seq>0),
 event_id uuid NOT NULL, kind varchar(48) NOT NULL, task_id varchar(96), created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
 PRIMARY KEY(tenant,goal_id,seq), UNIQUE(tenant,goal_id,event_id), FOREIGN KEY(tenant,goal_id) REFERENCES ao_goal(tenant,goal_id)
);
CREATE TABLE ao_outbox (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, event_id uuid NOT NULL, delivered boolean NOT NULL DEFAULT false,
 PRIMARY KEY(tenant,goal_id,event_id), FOREIGN KEY(tenant,goal_id,event_id) REFERENCES ao_journal(tenant,goal_id,event_id)
);
CREATE TABLE ao_inbox (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, consumer varchar(96) NOT NULL, event_id uuid NOT NULL, seq bigint NOT NULL,
 PRIMARY KEY(tenant,goal_id,consumer,event_id), UNIQUE(tenant,goal_id,consumer,seq),
 FOREIGN KEY(tenant,goal_id,event_id) REFERENCES ao_journal(tenant,goal_id,event_id)
);
CREATE INDEX ao_task_pick ON ao_task(tenant,goal_id,state,priority DESC,available_at,task_id);
