CREATE TABLE ao_report (
 tenant varchar(96) NOT NULL, goal_id varchar(96) NOT NULL,
 body text NOT NULL CHECK(octet_length(body) BETWEEN 1 AND 4096),
 PRIMARY KEY(tenant,goal_id)
);
