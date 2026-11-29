CREATE TABLE depotflow_users (
    username VARCHAR(64) PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('ADMIN', 'MANAGER', 'WORKER'))
);

CREATE TABLE refresh_sessions (
    token_hash VARCHAR(64) PRIMARY KEY,
    username VARCHAR(64) NOT NULL REFERENCES depotflow_users(username) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_refresh_sessions_expiry ON refresh_sessions(expires_at);
