CREATE TABLE ao_tool (
 tenant varchar(96) NOT NULL, name varchar(96) NOT NULL,
 schema_digest char(64) CHECK(schema_digest ~ '^[0-9a-f]{64}$'),
 revoked boolean NOT NULL DEFAULT false,
 PRIMARY KEY(tenant,name), CHECK(revoked OR schema_digest IS NOT NULL)
);
