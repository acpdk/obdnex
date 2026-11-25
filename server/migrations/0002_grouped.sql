CREATE VIEW grouped AS
SELECT r.id, r.kind, r.body, g.level, g.key
FROM reports r
CROSS JOIN LATERAL (VALUES ('all', ''), ('fuel', r.fuel), ('make', r.make), ('model', r.make || '/' || r.model)) AS g (level, key)
WHERE g.key IS NOT NULL;
