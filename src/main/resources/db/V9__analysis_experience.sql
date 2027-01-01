CREATE TABLE ao_analysis_request (
 tenant varchar(96) NOT NULL, request_id uuid NOT NULL, repository varchar(201) NOT NULL, commit_sha char(40) NOT NULL,
 units bigint NOT NULL CHECK(units>0), created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
 PRIMARY KEY(tenant,request_id)
);
CREATE TABLE ao_experience (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL, task_id varchar(96) NOT NULL,
 repository varchar(201) NOT NULL, commit_sha char(40) NOT NULL, digest char(64) NOT NULL, verifier varchar(64) NOT NULL,
 invalidated boolean NOT NULL DEFAULT false,
 PRIMARY KEY(tenant,goal_id,task_id), FOREIGN KEY(tenant,goal_id,task_id) REFERENCES ao_task(tenant,goal_id,task_id)
);
