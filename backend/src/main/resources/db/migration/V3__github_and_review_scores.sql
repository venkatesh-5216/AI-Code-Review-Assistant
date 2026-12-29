ALTER TABLE projects DROP CONSTRAINT projects_upload_type_check;
ALTER TABLE projects ADD CONSTRAINT projects_upload_type_check
    CHECK (upload_type IN ('PASTE', 'FILES', 'ZIP', 'GITHUB'));

UPDATE reviews r
SET review_score = GREATEST(0, 100 - (
    SELECT COALESCE(SUM(CASE f.severity WHEN 'ERROR' THEN 12 WHEN 'WARNING' THEN 5 WHEN 'INFO' THEN 1 ELSE 0 END), 0)
    FROM review_findings f WHERE f.review_id = r.id
))
WHERE r.review_score IS NULL;
