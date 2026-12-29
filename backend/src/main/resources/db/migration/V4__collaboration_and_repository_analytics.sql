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
