use std::collections::{HashMap, HashSet};

use serde::{Deserialize, Serialize};
use serde_json::json;
use sqlx::{PgPool, types::Json};

use crate::llm::{Error, Llm};

const BATCH: usize = 25;
const MAX_ID: usize = 40;
const ACTIONS: [&str; 7] = ["replace", "repair", "clean", "tighten", "adjust", "update", "refill"];
const SYSTEMS: [&str; 13] =
    ["engine", "fuel", "ignition", "emissions", "cooling", "electrical", "transmission", "brakes", "body", "chassis", "network", "hvac", "restraints"];

const SYSTEM: &str = "You build the repair ontology of an OBD-II diagnostic app. For each fault code you get its title, components and likely causes, each with an index.
Map every cause that working on a part would fix to one component and one action. Skip causes that no repair fixes, such as driving conditions or a code set by another fault.
Components are snake_case ids for parts or software, generic across makes: ignition_coil, spark_plug, mass_air_flow_sensor, vacuum_hose, engine_control_module. Reuse a known id whenever it names the same part. Add a new one only when none fits, and list it in components.
Actions: replace, repair, clean, tighten, adjust, update, refill.
Systems: engine, fuel, ignition, emissions, cooling, electrical, transmission, brakes, body, chassis, network, hvac, restraints.
Answer in JSON: {\"codes\": {\"<code>\": [{\"cause\": <index>, \"component\": \"<id>\", \"action\": \"<action>\"}]}, \"components\": [{\"id\": \"<id>\", \"name\": \"<English name>\", \"system\": \"<system>\"}]}";

#[derive(Deserialize)]
struct Fault {
    code: String,
    title: String,
    #[serde(default)]
    components: Vec<String>,
    #[serde(default)]
    causes: Vec<CauseText>,
}

#[derive(Deserialize)]
struct CauseText {
    label: String,
    likelihood: Option<String>,
}

#[derive(Deserialize)]
struct Answer {
    codes: HashMap<String, Vec<Link>>,
    #[serde(default)]
    components: Vec<Component>,
}

#[derive(Deserialize)]
struct Link {
    cause: usize,
    component: String,
    action: String,
}

#[derive(Deserialize, Serialize)]
struct Component {
    id: String,
    name: String,
    system: String,
}

#[derive(Serialize, Debug, PartialEq)]
struct Repair {
    repair: String,
    cause: String,
    likelihood: Option<String>,
}

pub async fn build(db: &PgPool, llm: &Llm, catalog: &str) -> Result<(), Error> {
    let done: HashSet<String> = sqlx::query_scalar("SELECT subject FROM proposals WHERE kind = 'code'").fetch_all(db).await?.into_iter().collect();
    let pending: Vec<Fault> = std::fs::read_to_string(catalog)?
        .lines()
        .map(serde_json::from_str::<Fault>)
        .collect::<Result<Vec<_>, _>>()?
        .into_iter()
        .filter(|fault| !fault.causes.is_empty() && !done.contains(&fault.code))
        .collect();
    for (number, batch) in pending.chunks(BATCH).enumerate() {
        let known: HashSet<String> =
            sqlx::query_scalar("SELECT subject FROM proposals WHERE kind = 'component' AND state <> 'rejected'").fetch_all(db).await?.into_iter().collect();
        let answer = llm.ask(SYSTEM, &prompt(batch, &known), false).await?;
        save(db, &llm.model, accept(batch, answer, &known)).await?;
        eprintln!("ontology: {} of {}", (number * BATCH + batch.len()), pending.len());
    }
    Ok(())
}

fn prompt(batch: &[Fault], known: &HashSet<String>) -> String {
    let mut known: Vec<&String> = known.iter().collect();
    known.sort();
    let faults: Vec<_> = batch
        .iter()
        .map(|fault| {
            let causes: Vec<_> = fault.causes.iter().enumerate().map(|(index, cause)| json!({"index": index, "label": cause.label})).collect();
            json!({"code": fault.code, "title": fault.title, "components": fault.components, "causes": causes})
        })
        .collect();
    json!({"known_components": known, "faults": faults}).to_string()
}

type Accepted = (Vec<(String, Vec<Repair>)>, Vec<Component>);

fn accept(batch: &[Fault], answer: Answer, known: &HashSet<String>) -> Accepted {
    let added: Vec<Component> = answer
        .components
        .into_iter()
        .filter(|component| {
            is_id(&component.id) && !known.contains(&component.id) && SYSTEMS.contains(&component.system.as_str()) && !component.name.is_empty()
        })
        .collect();
    let allowed: HashSet<&str> = known.iter().map(String::as_str).chain(added.iter().map(|component| component.id.as_str())).collect();
    let mut links = answer.codes;
    let codes = batch
        .iter()
        .map(|fault| {
            let mut repairs: Vec<Repair> = Vec::new();
            for link in links.remove(&fault.code).unwrap_or_default() {
                let repair = format!("{}.{}", link.component, link.action);
                let valid = allowed.contains(link.component.as_str()) && ACTIONS.contains(&link.action.as_str());
                if let (true, Some(cause)) = (valid, fault.causes.get(link.cause))
                    && !repairs.iter().any(|known| known.repair == repair)
                {
                    repairs.push(Repair { repair, cause: cause.label.clone(), likelihood: cause.likelihood.clone() });
                }
            }
            (fault.code.clone(), repairs)
        })
        .collect();
    (codes, added)
}

pub fn is_repair(repair: &str) -> bool {
    repair.split_once('.').is_some_and(|(component, action)| is_id(component) && ACTIONS.contains(&action))
}

fn is_id(id: &str) -> bool {
    !id.is_empty() && id.len() <= MAX_ID && id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'_')
}

async fn save(db: &PgPool, source: &str, (codes, components): Accepted) -> sqlx::Result<()> {
    let mut transaction = db.begin().await?;
    for component in components {
        let content = json!({"name": component.name, "system": component.system});
        insert(&mut transaction, "component", &component.id, Json(content), source).await?;
    }
    for (code, repairs) in codes {
        insert(&mut transaction, "code", &code, Json(json!(repairs)), source).await?;
    }
    transaction.commit().await
}

async fn insert(transaction: &mut sqlx::PgTransaction<'_>, kind: &str, subject: &str, content: Json<serde_json::Value>, source: &str) -> sqlx::Result<()> {
    sqlx::query("INSERT INTO proposals (kind, subject, content, source) VALUES ($1, $2, $3, $4) ON CONFLICT DO NOTHING")
        .bind(kind)
        .bind(subject)
        .bind(content)
        .bind(source)
        .execute(&mut **transaction)
        .await
        .map(drop)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn fault() -> Fault {
        serde_json::from_value(json!({
            "code": "P0301",
            "title": "Cylinder 1 Misfire Detected",
            "causes": [{"label": "Worn spark plug", "likelihood": "high"}, {"label": "Failed ignition coil", "likelihood": "medium"}, {"label": "Cold start"}],
        }))
        .unwrap()
    }

    #[test]
    fn keeps_only_valid_links() {
        let answer: Answer = serde_json::from_value(json!({
            "codes": {"P0301": [
                {"cause": 0, "component": "spark_plug", "action": "replace"},
                {"cause": 1, "component": "ignition_coil", "action": "replace"},
                {"cause": 1, "component": "ignition_coil", "action": "replace"},
                {"cause": 2, "component": "weather", "action": "wait"},
                {"cause": 9, "component": "spark_plug", "action": "clean"},
            ], "P9999": [{"cause": 0, "component": "spark_plug", "action": "replace"}]},
            "components": [{"id": "ignition_coil", "name": "Ignition coil", "system": "ignition"}, {"id": "Bad Id", "name": "x", "system": "ignition"}],
        }))
        .unwrap();
        let known = HashSet::from(["spark_plug".to_string()]);
        let (codes, added) = accept(&[fault()], answer, &known);
        assert_eq!(added.iter().map(|component| component.id.as_str()).collect::<Vec<_>>(), ["ignition_coil"]);
        assert_eq!(codes.len(), 1);
        let repairs: Vec<&str> = codes[0].1.iter().map(|repair| repair.repair.as_str()).collect();
        assert_eq!(repairs, ["spark_plug.replace", "ignition_coil.replace"]);
        assert_eq!(codes[0].1[0].likelihood.as_deref(), Some("high"));
    }

    #[test]
    fn codes_without_an_answer_are_still_done() {
        let answer: Answer = serde_json::from_value(json!({"codes": {}})).unwrap();
        let (codes, _) = accept(&[fault()], answer, &HashSet::new());
        assert_eq!(codes, [("P0301".to_string(), vec![])]);
    }
}
