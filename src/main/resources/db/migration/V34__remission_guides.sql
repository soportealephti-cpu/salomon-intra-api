DO $$ BEGIN IF current_database()<>'salomon_intra' THEN RAISE EXCEPTION 'Wrong database'; END IF; END $$;
CREATE TABLE intra.remission_guides (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 actor_id bigint NOT NULL,
 actor_username varchar(100) NOT NULL,
 request_id uuid NOT NULL,
 data jsonb NOT NULL CHECK (jsonb_typeof(data)='object'),
 created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(actor_id,request_id)
);
GRANT SELECT, INSERT ON intra.remission_guides TO salomon_intra_app;
GRANT USAGE, SELECT ON SEQUENCE intra.remission_guides_id_seq TO salomon_intra_app;
