-- The BFF's own tables. Idempotent: every replica runs it at start. Statements end with ^; because
-- the trigger function's body holds semicolons.

-- Login tokens, one row per (registration, principal): Spring Security's schema, values SEALED by
-- EncryptingAuthorizedClientService before they reach this table.
CREATE TABLE IF NOT EXISTS oauth2_authorized_client (
  client_registration_id varchar(100) NOT NULL,
  principal_name varchar(200) NOT NULL,
  access_token_type varchar(100) NOT NULL,
  access_token_value bytea NOT NULL,
  access_token_issued_at timestamp NOT NULL,
  access_token_expires_at timestamp NOT NULL,
  access_token_scopes varchar(1000) DEFAULT NULL,
  refresh_token_value bytea DEFAULT NULL,
  refresh_token_issued_at timestamp DEFAULT NULL,
  created_at timestamp DEFAULT CURRENT_TIMESTAMP NOT NULL,
  PRIMARY KEY (client_registration_id, principal_name)
)^;

-- Shell events for SSE: any replica replays from Last-Event-ID, so a reconnect may land anywhere.
CREATE TABLE IF NOT EXISTS portal_shell_event (
  id bigserial PRIMARY KEY,
  kind varchar(64) NOT NULL,
  body text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
)^;

-- Every insert announces its id on one channel; each replica LISTENs once, reads what is new, fans out.
CREATE OR REPLACE FUNCTION portal_shell_event_notify() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  PERFORM pg_notify('portal_shell_event', NEW.id::text);
  RETURN NEW;
END
$$^;

CREATE OR REPLACE TRIGGER portal_shell_event_notify AFTER INSERT ON portal_shell_event
  FOR EACH ROW EXECUTE FUNCTION portal_shell_event_notify()^;

-- Each person's recently opened apps ("Your apps"): per person on the server, so a phone and a desk agree.
-- Newest first, at most five kept per person (JdbcRecentApps); only an app the person may open is ever recorded.
CREATE TABLE IF NOT EXISTS portal_recent_app (
  person varchar(200) NOT NULL,
  href varchar(1000) NOT NULL,
  opened_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (person, href)
)^;
