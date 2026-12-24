ALTER TABLE ao_grant DROP CONSTRAINT ao_grant_tool_check;
ALTER TABLE ao_grant ADD CONSTRAINT ao_grant_tool_check CHECK(tool IN ('fixture.hash','github.pr','claude.ask'));
CREATE TABLE ao_claude (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL,
 body text NOT NULL CHECK(octet_length(body) BETWEEN 1 AND 4096),
 session_id varchar(64), answer text CHECK(octet_length(answer)<=262144), outcome varchar(32), usage varchar(200),
 PRIMARY KEY(tenant,goal_id)
);
