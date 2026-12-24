ALTER TABLE ao_grant DROP CONSTRAINT ao_grant_tool_check;
ALTER TABLE ao_grant ADD CONSTRAINT ao_grant_tool_check CHECK(tool IN ('fixture.hash','github.pr'));
CREATE TABLE ao_pr (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL,
 body text NOT NULL CHECK(octet_length(body) BETWEEN 1 AND 4096),
 url varchar(300),
 PRIMARY KEY(tenant,goal_id)
);
