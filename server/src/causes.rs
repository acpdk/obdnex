use std::collections::BTreeMap;

use serde::Serialize;
use sqlx::FromRow;

use crate::learn::MIN_REPORTS;

const STRENGTH: f64 = 10.0;

#[derive(FromRow)]
pub struct Count {
    level: String,
    key: String,
    code: String,
    repair: String,
    fixed: i64,
    returned: i64,
}

#[derive(Serialize, Debug)]
pub struct Cause {
    level: String,
    key: String,
    code: String,
    repair: String,
    pub cases: i64,
    probability: f64,
    success: f64,
}

type Node = (String, String, String);
type Tally = BTreeMap<String, (i64, i64)>;

struct Estimate {
    probability: f64,
    success: f64,
}

pub fn estimate(counts: Vec<Count>) -> Vec<Cause> {
    let mut tallies: BTreeMap<Node, Tally> = BTreeMap::new();
    for count in counts {
        tallies.entry((count.level, count.key, count.code)).or_default().insert(count.repair, (count.fixed, count.returned));
    }
    tallies
        .iter()
        .filter(|(_, tally)| cases(tally) >= MIN_REPORTS)
        .flat_map(|(node, tally)| {
            posterior(&tallies, node).into_iter().map(move |(repair, estimate)| Cause {
                level: node.0.clone(),
                key: node.1.clone(),
                code: node.2.clone(),
                cases: tally.get(&repair).map_or(0, |(fixed, returned)| fixed + returned),
                repair,
                probability: round(estimate.probability),
                success: round(estimate.success),
            })
        })
        .collect()
}

fn posterior(tallies: &BTreeMap<Node, Tally>, node: &Node) -> BTreeMap<String, Estimate> {
    let empty = Tally::new();
    let tally = tallies.get(node).unwrap_or(&empty);
    let prior = match parent(node) {
        Some(parent) => posterior(tallies, &parent),
        None => tally.keys().map(|repair| (repair.clone(), Estimate { probability: 1.0 / tally.len() as f64, success: 0.5 })).collect(),
    };
    let all_fixed: i64 = tally.values().map(|(fixed, _)| fixed).sum();
    prior
        .into_iter()
        .map(|(repair, prior)| {
            let (fixed, returned) = tally.get(&repair).copied().unwrap_or_default();
            let estimate = Estimate {
                probability: (fixed as f64 + STRENGTH * prior.probability) / (all_fixed as f64 + STRENGTH),
                success: (fixed as f64 + STRENGTH * prior.success) / ((fixed + returned) as f64 + STRENGTH),
            };
            (repair, estimate)
        })
        .collect()
}

fn parent((level, key, code): &Node) -> Option<Node> {
    let (level, key) = match level.as_str() {
        "model" => ("make", key.split_once('/')?.0),
        "make" | "fuel" => ("all", ""),
        _ => return None,
    };
    Some((level.into(), key.into(), code.clone()))
}

fn cases(tally: &Tally) -> i64 {
    tally.values().map(|(fixed, returned)| fixed + returned).sum()
}

fn round(value: f64) -> f64 {
    (value * 10_000.0).round() / 10_000.0
}

#[cfg(test)]
mod tests {
    use super::*;

    fn count(level: &str, key: &str, repair: &str, fixed: i64, returned: i64) -> Count {
        Count { level: level.into(), key: key.into(), code: "P0301".into(), repair: repair.into(), fixed, returned }
    }

    fn find<'a>(causes: &'a [Cause], level: &str, repair: &str) -> &'a Cause {
        causes.iter().find(|cause| cause.level == level && cause.repair == repair).unwrap()
    }

    fn probability(causes: &[Cause], level: &str, repair: &str) -> f64 {
        find(causes, level, repair).probability
    }

    #[test]
    fn probabilities_add_up_and_follow_the_evidence() {
        let causes = estimate(vec![count("all", "", "coil", 60, 5), count("all", "", "plug", 30, 10), count("all", "", "injector", 10, 0)]);
        let total: f64 = causes.iter().map(|cause| cause.probability).sum();
        assert!((total - 1.0).abs() < 0.001);
        assert!(find(&causes, "all", "coil").probability > find(&causes, "all", "plug").probability);
        assert!(find(&causes, "all", "plug").success < find(&causes, "all", "coil").success);
    }

    #[test]
    fn small_groups_lean_on_their_parent() {
        let causes = estimate(vec![
            count("all", "", "coil", 80, 0),
            count("all", "", "plug", 20, 0),
            count("make", "Seat", "coil", 8, 0),
            count("make", "Seat", "plug", 4, 0),
            count("model", "Seat/Leon", "plug", 10, 0),
        ]);
        assert!(probability(&causes, "make", "coil") > 0.7);
        assert!(probability(&causes, "model", "plug") > 0.6 && probability(&causes, "model", "plug") < 0.7);
        assert!(probability(&causes, "model", "coil") > 0.3);
        assert_eq!(find(&causes, "model", "coil").cases, 0);
    }

    #[test]
    fn groups_below_the_minimum_are_not_published() {
        let causes = estimate(vec![count("all", "", "coil", 50, 0), count("model", "Seat/Leon", "coil", 3, 0)]);
        assert!(causes.iter().all(|cause| cause.level == "all"));
    }
}
