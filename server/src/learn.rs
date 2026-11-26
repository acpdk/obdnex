use std::{cmp::Reverse, time::Duration};

use flate2::{Compression, write::GzEncoder};
use serde::Serialize;
use serde_json::{Value, json};
use sqlx::{FromRow, PgPool, types::Json};

use crate::{
    causes::{self, Cause},
    llm::Llm,
    review,
};

pub const MIN_REPORTS: i64 = 10;
const SCHEMA: i32 = 1;
const EVERY: Duration = Duration::from_secs(24 * 3600);
const REVIEW_ROWS: usize = 300;

const COMPONENTS: &str = "
SELECT subject AS id, content ->> 'name' AS name, content ->> 'system' AS system
FROM proposals WHERE kind = 'component' AND state = 'approved'
ORDER BY subject";

const REPAIRS: &str = "
SELECT code.subject AS code, jsonb_agg(repair ORDER BY position) AS repairs
FROM proposals code
CROSS JOIN jsonb_array_elements(code.content) WITH ORDINALITY AS r (repair, position)
JOIN proposals component ON component.kind = 'component' AND component.state = 'approved' AND component.subject = split_part(repair ->> 'repair', '.', 1)
WHERE code.kind = 'code' AND code.state = 'approved'
GROUP BY code.subject
ORDER BY code.subject";

const RETENTION: &str = "DELETE FROM reports WHERE month < date_trunc('month', now()) - interval '24 months'";

const FAULTS: &str = "
WITH scans AS (SELECT level, key, id, body FROM grouped WHERE kind = 'scan'),
totals AS (SELECT level, key, count(*) AS total FROM scans GROUP BY level, key)
SELECT s.level, s.key, code, count(*) AS reports, round(count(*)::numeric / t.total, 4)::float8 AS share
FROM scans s
JOIN totals t USING (level, key)
CROSS JOIN jsonb_array_elements_text(s.body -> 'codes') AS code
GROUP BY s.level, s.key, code, t.total
HAVING count(*) >= $1
ORDER BY s.level, s.key, code";

const BASELINES: &str = "
WITH readings AS (
    SELECT level, key, id, r ->> 'sensor' AS sensor, (r ->> 'value')::float8 AS value,
           floor((r ->> 'rpm')::float8 / 1000)::int AS rpm, floor((r ->> 'load')::float8 / 25)::int AS load
    FROM grouped CROSS JOIN jsonb_array_elements(body -> 'readings') AS r
    WHERE kind = 'scan' AND coalesce(body -> 'codes', '[]') = '[]'
)
SELECT level, key, sensor, rpm, load, count(DISTINCT id) AS reports,
       round(percentile_cont(0.05) WITHIN GROUP (ORDER BY value)::numeric, 2)::float8 AS p05,
       round(percentile_cont(0.5) WITHIN GROUP (ORDER BY value)::numeric, 2)::float8 AS p50,
       round(percentile_cont(0.95) WITHIN GROUP (ORDER BY value)::numeric, 2)::float8 AS p95
FROM readings
GROUP BY level, key, sensor, rpm, load
HAVING count(DISTINCT id) >= $1
ORDER BY level, key, sensor, rpm, load";

const PAIRS: &str = "
WITH scans AS (
    SELECT level, key, ARRAY(SELECT jsonb_array_elements_text(body -> 'codes')) AS codes
    FROM grouped WHERE kind = 'scan'
),
totals AS (SELECT level, key, count(*) AS total FROM scans GROUP BY level, key),
singles AS (SELECT level, key, code, count(*) AS n FROM scans CROSS JOIN unnest(codes) AS code GROUP BY level, key, code),
pairs AS (
    SELECT level, key, a.code AS first, b.code AS second, count(*) AS n
    FROM scans CROSS JOIN unnest(codes) AS a(code) CROSS JOIN unnest(codes) AS b(code)
    WHERE a.code < b.code
    GROUP BY level, key, a.code, b.code
    HAVING count(*) >= $1
)
SELECT p.level, p.key, p.first, p.second, p.n AS reports, round((p.n::numeric * t.total) / (f.n * s.n), 2)::float8 AS lift
FROM pairs p
JOIN totals t USING (level, key)
JOIN singles f ON (f.level, f.key, f.code) = (p.level, p.key, p.first)
JOIN singles s ON (s.level, s.key, s.code) = (p.level, p.key, p.second)
WHERE p.n::numeric * t.total > f.n * s.n
ORDER BY p.level, p.key, p.first, p.second";

const CASES: &str = "
SELECT g.level, g.key, code, g.body ->> 'repair' AS repair,
       count(*) FILTER (WHERE g.body ->> 'outcome' = 'fixed') AS fixed,
       count(*) FILTER (WHERE g.body ->> 'outcome' = 'returned') AS returned
FROM grouped g
CROSS JOIN jsonb_array_elements_text(g.body -> 'codes') AS code
JOIN proposals component ON component.kind = 'component' AND component.state = 'approved' AND component.subject = split_part(g.body ->> 'repair', '.', 1)
WHERE g.kind = 'case' AND g.body ->> 'outcome' IN ('fixed', 'returned')
GROUP BY g.level, g.key, code, repair";

const TYPES: &str = "
WITH typed AS (
    SELECT left(body ->> 'prefix', n) AS prefix, make, model, year
    FROM reports CROSS JOIN generate_series(5, 8) AS n
    WHERE kind = 'type'
),
totals AS (SELECT prefix, count(*) AS total FROM typed GROUP BY prefix),
named AS (SELECT prefix, make, model, count(*) AS reports, min(year) AS first, max(year) AS last FROM typed GROUP BY prefix, make, model)
SELECT prefix, make, model, reports, first, last
FROM named JOIN totals USING (prefix)
WHERE reports >= $1 AND reports * 5 >= total * 4
ORDER BY prefix";

const SAVE: &str = "
WITH saved AS (
    INSERT INTO knowledge (bundle)
    SELECT $1
    WHERE $1 IS DISTINCT FROM (SELECT bundle FROM knowledge ORDER BY version DESC LIMIT 1)
    RETURNING version
),
pruned AS (DELETE FROM knowledge WHERE state = 'candidate' AND EXISTS (SELECT 1 FROM saved))
SELECT version FROM saved";

#[derive(Serialize)]
pub struct Knowledge {
    schema: i32,
    min_reports: i64,
    faults: Vec<Fault>,
    baselines: Vec<Baseline>,
    pairs: Vec<Pair>,
    causes: Vec<Cause>,
    components: Vec<Component>,
    repairs: Vec<CodeRepairs>,
    types: Vec<VinType>,
}

#[derive(Serialize, FromRow)]
struct VinType {
    prefix: String,
    make: String,
    model: String,
    reports: i64,
    first: Option<i16>,
    last: Option<i16>,
}

#[derive(Serialize, FromRow)]
struct Component {
    id: String,
    name: String,
    system: String,
}

#[derive(Serialize, FromRow)]
struct CodeRepairs {
    code: String,
    repairs: Json<Value>,
}

#[derive(Serialize, FromRow)]
struct Fault {
    level: String,
    key: String,
    code: String,
    reports: i64,
    share: f64,
}

#[derive(Serialize, FromRow)]
struct Baseline {
    level: String,
    key: String,
    sensor: String,
    rpm: i32,
    load: i32,
    reports: i64,
    p05: f64,
    p50: f64,
    p95: f64,
}

#[derive(Serialize, FromRow)]
struct Pair {
    level: String,
    key: String,
    first: String,
    second: String,
    reports: i64,
    lift: f64,
}

pub async fn every_day(db: PgPool, llm: Option<Llm>) {
    let mut clock = tokio::time::interval(EVERY);
    loop {
        clock.tick().await;
        match run(&db).await {
            Ok(Some((version, summary))) => {
                if let Some(llm) = &llm
                    && let Err(error) = review::review(&db, llm, version, &summary).await
                {
                    eprintln!("review: {error}");
                }
            }
            Ok(None) => {}
            Err(error) => eprintln!("learn: {error}"),
        }
    }
}

async fn run(db: &PgPool) -> sqlx::Result<Option<(i64, Value)>> {
    sqlx::query(RETENTION).execute(db).await?;
    let mut transaction = db.begin().await?;
    let leader: bool = sqlx::query_scalar("SELECT pg_try_advisory_xact_lock(1)").fetch_one(&mut *transaction).await?;
    if !leader {
        return Ok(None);
    }
    let knowledge = Knowledge {
        schema: SCHEMA,
        min_reports: MIN_REPORTS,
        faults: sqlx::query_as(FAULTS).bind(MIN_REPORTS).fetch_all(&mut *transaction).await?,
        baselines: sqlx::query_as(BASELINES).bind(MIN_REPORTS).fetch_all(&mut *transaction).await?,
        pairs: sqlx::query_as(PAIRS).bind(MIN_REPORTS).fetch_all(&mut *transaction).await?,
        causes: causes::estimate(sqlx::query_as(CASES).fetch_all(&mut *transaction).await?),
        components: sqlx::query_as(COMPONENTS).fetch_all(&mut *transaction).await?,
        repairs: sqlx::query_as(REPAIRS).fetch_all(&mut *transaction).await?,
        types: sqlx::query_as(TYPES).bind(MIN_REPORTS).fetch_all(&mut *transaction).await?,
    };
    let version: Option<i64> = sqlx::query_scalar(SAVE).bind(pack(&knowledge)).fetch_optional(&mut *transaction).await?;
    transaction.commit().await?;
    Ok(version.map(|version| (version, knowledge.summary())))
}

impl Knowledge {
    fn summary(&self) -> Value {
        json!({
            "faults": top(&self.faults, |row| row.reports),
            "baselines": top(&self.baselines, |row| row.reports),
            "pairs": top(&self.pairs, |row| row.reports),
            "causes": top(&self.causes, |row| row.cases),
        })
    }
}

fn top<T>(rows: &[T], weight: impl Fn(&T) -> i64) -> Vec<&T> {
    let mut rows: Vec<&T> = rows.iter().collect();
    rows.sort_by_key(|row| Reverse(weight(row)));
    rows.truncate(REVIEW_ROWS);
    rows
}

fn pack(knowledge: &Knowledge) -> Vec<u8> {
    let mut gzip = GzEncoder::new(Vec::new(), Compression::best());
    serde_json::to_writer(&mut gzip, knowledge).expect("knowledge is serializable");
    gzip.finish().expect("writing to memory")
}
