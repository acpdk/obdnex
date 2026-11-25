use serde_json::Value;
use sqlx::{PgPool, types::Json};

use crate::llm::{Error, Llm};

const SYSTEM: &str = "You review what an OBD-II diagnostic server learned from anonymous reports, before a person decides whether to publish it.
Rows are grouped by level (all, fuel, make, model) and key. faults: share of scans with each code. baselines: 5th, 50th and 95th percentile of a sensor in healthy scans, by thousand rpm and quarter of load. pairs: codes seen together more than by chance, with lift. causes: for each code, the probability that a repair is the fix and how often it holds.
Flag what is mechanically implausible or points to bad data: a repair unrelated to the code's system, an impossible sensor range, codes paired for no physical reason. Then give mechanical explanations for the strongest findings, for the person to check. Use only the data given.
Answer in JSON: {\"flags\": [{\"section\": \"...\", \"item\": \"...\", \"reason\": \"...\"}], \"hypotheses\": [{\"finding\": \"...\", \"explanation\": \"...\"}]}";

pub async fn review(db: &PgPool, llm: &Llm, version: i64, summary: &Value) -> Result<(), Error> {
    let review: Value = llm.ask(SYSTEM, &summary.to_string(), true).await?;
    sqlx::query("UPDATE knowledge SET metrics = metrics || jsonb_build_object('review', $2::jsonb, 'reviewer', $3::text) WHERE version = $1")
        .bind(version)
        .bind(Json(review))
        .bind(&llm.model)
        .execute(db)
        .await?;
    Ok(())
}
