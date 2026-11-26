use std::{borrow::Cow, collections::HashSet, io::Read, ops::RangeInclusive};

use axum::{
    body::Bytes,
    extract::State,
    http::{HeaderMap, StatusCode, header},
};
use flate2::read::GzDecoder;
use serde::Deserialize;
use serde_json::{Number, Value};
use sqlx::{PgPool, QueryBuilder, types::Json};
use uuid::Uuid;

use crate::ontology::is_repair;

pub const MAX_BODY: usize = 256 * 1024;
const MAX_UNPACKED: u64 = 4 * 1024 * 1024;
const SCHEMA: i32 = 1;
const MAX_REPORTS: usize = 50;
const MAX_NAME: usize = 40;
const MAX_TEXT: usize = 200;
const MAX_CODES: usize = 64;
const MAX_READINGS: usize = 256;
const MAX_SENSOR: usize = 32;
const PREFIX: usize = 8;
const DECIMALS: f64 = 100.0;
const YEARS: RangeInclusive<i64> = 1980..=2100;
const LITRES: RangeInclusive<f64> = 0.5..=10.0;
const VALUES: RangeInclusive<f64> = -1_000_000.0..=1_000_000.0;
const RPM: RangeInclusive<f64> = 0.0..=10_000.0;
const LOAD: RangeInclusive<f64> = 0.0..=100.0;
const OUTCOMES: [&str; 3] = ["fixed", "returned", "unknown"];
const FUELS: [&str; 10] = ["Petrol", "Methanol", "Ethanol", "Diesel", "Lpg", "Cng", "Propane", "Electric", "Hybrid", "Other"];

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Batch {
    schema: i32,
    reports: Vec<Report>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Report {
    id: Uuid,
    kind: Kind,
    vehicle: Vehicle,
    body: Value,
}

#[derive(Deserialize, Clone, Copy)]
#[serde(rename_all = "lowercase")]
enum Kind {
    Scan,
    Test,
    Case,
    Type,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Vehicle {
    make: Option<String>,
    model: Option<String>,
    year: Option<i64>,
    fuel: Option<String>,
    displacement: Option<f64>,
}

pub async fn receive(State(db): State<PgPool>, headers: HeaderMap, body: Bytes) -> StatusCode {
    let Some(batch) = unpack(&headers, &body).and_then(|json| serde_json::from_slice::<Batch>(&json).ok()) else {
        return StatusCode::BAD_REQUEST;
    };
    if batch.schema != SCHEMA || batch.reports.len() > MAX_REPORTS {
        return StatusCode::UNPROCESSABLE_ENTITY;
    }
    let reports: Vec<Report> = batch.reports.into_iter().filter_map(Report::clean).collect();
    match store(&db, &reports).await {
        Ok(()) => StatusCode::ACCEPTED,
        Err(error) => {
            eprintln!("reports: {error}");
            StatusCode::SERVICE_UNAVAILABLE
        }
    }
}

fn unpack<'a>(headers: &HeaderMap, body: &'a [u8]) -> Option<Cow<'a, [u8]>> {
    match headers.get(header::CONTENT_ENCODING).map(|encoding| encoding.as_bytes()) {
        None => Some(Cow::Borrowed(body)),
        Some(b"gzip") => {
            let mut json = Vec::new();
            GzDecoder::new(body).take(MAX_UNPACKED).read_to_end(&mut json).ok()?;
            Some(Cow::Owned(json))
        }
        Some(_) => None,
    }
}

async fn store(db: &PgPool, reports: &[Report]) -> sqlx::Result<()> {
    if reports.is_empty() {
        return Ok(());
    }
    let mut insert = QueryBuilder::new("INSERT INTO reports (id, kind, schema_version, make, model, year, fuel, displacement, body) ");
    insert.push_values(reports, |mut row, report| {
        let vehicle = &report.vehicle;
        row.push_bind(report.id)
            .push_bind(report.kind.name())
            .push_bind(SCHEMA)
            .push_bind(&vehicle.make)
            .push_bind(&vehicle.model)
            .push_bind(vehicle.year.map(|year| year as i16))
            .push_bind(&vehicle.fuel)
            .push_bind(vehicle.displacement.map(|litres| litres as f32))
            .push_bind(Json(&report.body));
    });
    insert.push(" ON CONFLICT (id) DO NOTHING").build().execute(db).await.map(drop)
}

impl Kind {
    fn name(self) -> &'static str {
        match self {
            Kind::Scan => "scan",
            Kind::Test => "test",
            Kind::Case => "case",
            Kind::Type => "type",
        }
    }
}

impl Report {
    fn clean(mut self) -> Option<Self> {
        let typed = !matches!(self.kind, Kind::Type) || (self.body.get("prefix").is_some() && self.vehicle.make.is_some() && self.vehicle.model.is_some());
        let valid = typed && self.vehicle.clean() && self.body.is_object() && fits_contract(&self.body) && scrub(&mut self.body);
        valid.then_some(self)
    }
}

impl Vehicle {
    fn clean(&mut self) -> bool {
        for name in [&mut self.make, &mut self.model].into_iter().flatten() {
            *name = name.trim().to_string();
        }
        self.displacement = self.displacement.map(|litres| (litres * 10.0).round() / 10.0);
        [&self.make, &self.model].into_iter().flatten().all(|name| is_name(name) && name.chars().all(|c| c.is_alphanumeric() || " .-&+'".contains(c)))
            && self.year.is_none_or(|year| YEARS.contains(&year))
            && self.fuel.as_deref().is_none_or(|fuel| FUELS.contains(&fuel))
            && self.displacement.is_none_or(|litres| LITRES.contains(&litres))
    }
}

fn fits_contract(body: &Value) -> bool {
    let field = |name, fits: fn(&Value) -> bool| body.get(name).is_none_or(fits);
    field("codes", codes_fit)
        && field("readings", readings_fit)
        && field("repair", |repair| repair.as_str().is_some_and(is_repair))
        && field("prefix", |prefix| prefix.as_str().is_some_and(is_prefix))
        && field("outcome", |outcome| outcome.as_str().is_some_and(|outcome| OUTCOMES.contains(&outcome)))
}

fn codes_fit(codes: &Value) -> bool {
    let mut seen = HashSet::new();
    codes
        .as_array()
        .is_some_and(|codes| codes.len() <= MAX_CODES && codes.iter().all(|code| code.as_str().is_some_and(|code| is_code(code) && seen.insert(code))))
}

fn readings_fit(readings: &Value) -> bool {
    let within = |value: &Value, range: &RangeInclusive<f64>| value.as_f64().is_some_and(|value| range.contains(&value));
    readings.as_array().is_some_and(|readings| {
        readings.len() <= MAX_READINGS
            && readings.iter().all(|reading| {
                reading["sensor"].as_str().is_some_and(is_sensor)
                    && within(&reading["value"], &VALUES)
                    && within(&reading["rpm"], &RPM)
                    && within(&reading["load"], &LOAD)
            })
    })
}

fn is_code(code: &str) -> bool {
    let bytes = code.as_bytes();
    bytes.len() == 5 && b"PCBU".contains(&bytes[0]) && bytes[1..].iter().all(|b| b.is_ascii_digit() || (b'A'..=b'F').contains(b))
}

fn is_sensor(sensor: &str) -> bool {
    !sensor.is_empty() && sensor.len() <= MAX_SENSOR && sensor.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')
}

fn is_name(name: &str) -> bool {
    !name.trim().is_empty() && name.chars().count() <= MAX_NAME && !has_vin(name)
}

fn scrub(value: &mut Value) -> bool {
    match value {
        Value::String(text) => text.chars().count() <= MAX_TEXT && !has_vin(text),
        Value::Number(number) => {
            if let Some(rounded) = number.as_f64().filter(|_| number.is_f64()).and_then(|x| Number::from_f64((x * DECIMALS).round() / DECIMALS)) {
                *number = rounded;
            }
            true
        }
        Value::Array(items) => items.iter_mut().all(scrub),
        Value::Object(fields) => fields.iter_mut().all(|(key, item)| is_name(key) && scrub(item)),
        Value::Bool(_) | Value::Null => true,
    }
}

fn is_prefix(prefix: &str) -> bool {
    prefix.len() == PREFIX && prefix.bytes().all(|b| b.is_ascii_digit() || (b.is_ascii_uppercase() && !b"IOQ".contains(&b)))
}

fn has_vin(text: &str) -> bool {
    text.split(|c: char| !c.is_ascii_alphanumeric()).any(is_vin)
}

fn is_vin(word: &str) -> bool {
    word.len() == 17
        && word.bytes().all(|b| b.is_ascii_digit() || (b.is_ascii_alphabetic() && !b"IOQ".contains(&b.to_ascii_uppercase())))
        && word.bytes().any(|b| b.is_ascii_digit())
        && word.bytes().any(|b| b.is_ascii_alphabetic())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn report(vehicle: Value, body: Value) -> Option<Report> {
        let report: Report = serde_json::from_value(json!({
            "id": "6f1c2a52-8a0e-4f3e-9d61-2b7a1f0c9e11",
            "kind": "scan",
            "vehicle": vehicle,
            "body": body,
        }))
        .unwrap();
        report.clean()
    }

    #[test]
    fn keeps_only_named_type_prefixes() {
        let typed = |vehicle: Value, body: Value| {
            let report: Report =
                serde_json::from_value(json!({"id": "6f1c2a52-8a0e-4f3e-9d61-2b7a1f0c9e11", "kind": "type", "vehicle": vehicle, "body": body})).unwrap();
            report.clean().is_some()
        };
        assert!(typed(json!({"make": "Renault", "model": "Clio"}), json!({"prefix": "VF1RJA00"})));
        assert!(!typed(json!({"make": "Renault"}), json!({"prefix": "VF1RJA00"})));
        assert!(!typed(json!({"make": "Renault", "model": "Clio"}), json!({"prefix": "VF1RJA00X1234567"})));
        assert!(!typed(json!({"make": "Renault", "model": "Clio"}), json!({"prefix": "vf1rja00"})));
    }

    #[test]
    fn finds_vins() {
        assert!(has_vin("vin WVWZZZ1JZXW000001 read"));
        assert!(has_vin("wvwzzz1jzxw000001"));
        assert!(!has_vin("P0301 P0171"));
        assert!(!has_vin("ABCDEFGHIJKLMNOPQ"));
    }

    #[test]
    fn rounds_numbers() {
        let mut body = json!({"coolant": 91.23456, "rpm": 850, "trims": [1.005, -3.333]});
        assert!(scrub(&mut body));
        assert_eq!(body, json!({"coolant": 91.23, "rpm": 850, "trims": [1.0, -3.33]}));
    }

    #[test]
    fn keeps_valid_reports() {
        let vehicle = json!({"make": "Seat", "model": "Leon", "year": 2016, "fuel": "Diesel", "displacement": 1.968});
        let cleaned = report(vehicle, json!({"codes": ["P0401"]})).unwrap();
        assert_eq!(cleaned.vehicle.displacement, Some(2.0));
    }

    #[test]
    fn drops_identifying_or_impossible_reports() {
        let vehicle = json!({"make": "Seat"});
        assert!(report(vehicle.clone(), json!({"note": "WVWZZZ1JZXW000001"})).is_none());
        assert!(report(vehicle.clone(), json!(["not", "an", "object"])).is_none());
        assert!(report(json!({"year": 1850}), json!({})).is_none());
        assert!(report(json!({"fuel": "Coal"}), json!({})).is_none());
    }

    #[test]
    fn checks_the_fields_the_server_learns_from() {
        let reading = |rpm: f64| json!({"sensor": "LONGFT1", "value": 2.5, "rpm": rpm, "load": 20});
        assert!(report(json!({}), json!({"codes": ["P0171", "U0100"], "readings": [reading(800.0)]})).is_some());
        assert!(report(json!({}), json!({"codes": ["P0171", "P0171"]})).is_none());
        assert!(report(json!({}), json!({"codes": ["hello"]})).is_none());
        assert!(report(json!({}), json!({"codes": "P0171"})).is_none());
        let sensor = |sensor: &str| json!({"readings": [{"sensor": sensor, "value": 1, "rpm": 800, "load": 20}]});
        assert!(report(json!({}), sensor("HVESS_Temp")).is_some());
        assert!(report(json!({}), sensor("HEV_BATT_MIN_CELL_T")).is_some());
        assert!(report(json!({}), sensor("ECT; DROP")).is_none());
        assert!(report(json!({}), json!({"readings": [reading(1e12)]})).is_none());
        assert!(report(json!({}), json!({"readings": [{"sensor": "ECT", "value": "hot", "rpm": 800, "load": 20}]})).is_none());
        assert!(report(json!({}), json!({"repair": "ignition_coil.replace", "outcome": "fixed"})).is_some());
        assert!(report(json!({}), json!({"repair": "buy a new car", "outcome": "fixed"})).is_none());
        assert!(report(json!({}), json!({"repair": "ignition_coil.replace", "outcome": "maybe"})).is_none());
    }

    #[test]
    fn trims_vehicle_names() {
        assert_eq!(report(json!({"make": " Seat "}), json!({})).unwrap().vehicle.make.as_deref(), Some("Seat"));
    }
}
