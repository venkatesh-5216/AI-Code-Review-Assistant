ALTER TABLE reviews ADD COLUMN metrics jsonb, ADD COLUMN ai_summary text,
    ADD COLUMN documentation text, ADD COLUMN ai_status text,
    ADD COLUMN spotbugs_status text;
ALTER TABLE review_findings ADD COLUMN analyzer text NOT NULL DEFAULT 'Checkstyle';
