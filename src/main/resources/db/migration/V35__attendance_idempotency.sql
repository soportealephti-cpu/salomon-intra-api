DO $$ BEGIN IF current_database()<>'salomon_intra' THEN RAISE EXCEPTION 'Wrong database'; END IF; END $$;
CREATE TABLE intra.attendance_idempotency (
 request_id uuid PRIMARY KEY,
 actor_id bigint NOT NULL,
 operation varchar(40) NOT NULL,
 content char(64) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT, INSERT ON intra.attendance_idempotency TO salomon_intra_app;
