CREATE TABLE ao_usage_event (
 tenant varchar(96) NOT NULL, operation_id uuid NOT NULL, event_id uuid NOT NULL,
 kind varchar(16) NOT NULL CHECK(kind IN ('CALL','REVIEW','ADVISOR')),
 input_tokens bigint CHECK(input_tokens>=0), output_tokens bigint CHECK(output_tokens>=0),
 PRIMARY KEY(tenant,operation_id,event_id),
 FOREIGN KEY(tenant,operation_id) REFERENCES ao_admission(tenant,operation_id)
);
