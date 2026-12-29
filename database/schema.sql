CREATE TABLE users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(100) NOT NULL,
    email varchar(254) NOT NULL UNIQUE,
    password varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE auth_sessions (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX auth_sessions_user_idx ON auth_sessions(user_id);
CREATE TABLE password_reset_tokens (
    digest varchar(64) PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX password_reset_user_idx ON password_reset_tokens(user_id);
CREATE TABLE projects (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    project_name varchar(120) NOT NULL,
    upload_type varchar(12) NOT NULL CHECK (upload_type IN ('PASTE', 'FILES', 'ZIP', 'GITHUB')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX projects_owner_idx ON projects(user_id, created_at DESC);
CREATE TABLE reviews (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id bigint NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    review_score integer CHECK (review_score BETWEEN 0 AND 100),
    summary text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX reviews_project_idx ON reviews(project_id);
CREATE TABLE review_findings (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    review_id bigint NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    severity varchar(12) NOT NULL CHECK (severity IN ('INFO', 'WARNING', 'ERROR')),
    issue text NOT NULL,
    explanation text NOT NULL,
    suggestion text NOT NULL,
    file_name text NOT NULL,
    line_number integer CHECK (line_number >= 1)
);
CREATE INDEX review_findings_review_idx ON review_findings(review_id);

ALTER TABLE reviews ADD COLUMN metrics jsonb, ADD COLUMN ai_summary text,
    ADD COLUMN documentation text, ADD COLUMN ai_status text,
    ADD COLUMN spotbugs_status text;
ALTER TABLE review_findings ADD COLUMN analyzer text NOT NULL DEFAULT 'Checkstyle';

ALTER TABLE users ADD COLUMN administrator boolean NOT NULL DEFAULT false;
ALTER TABLE projects ADD COLUMN repository_slug varchar(140);
ALTER TABLE reviews ADD COLUMN notification_sent_at timestamptz;

CREATE TABLE workspaces (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name varchar(100) NOT NULL
);
CREATE TABLE workspace_members (
    workspace_id bigint NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (workspace_id, user_id)
);
CREATE INDEX workspace_members_user_idx ON workspace_members (user_id);
CREATE TABLE workspace_invites (
    code uuid PRIMARY KEY,
    workspace_id bigint NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL
);
CREATE TABLE workspace_reviews (
    workspace_id bigint NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    review_id bigint NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    PRIMARY KEY (workspace_id, review_id)
);
