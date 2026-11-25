use std::{
    collections::HashMap,
    net::{IpAddr, SocketAddr},
    sync::{Arc, Mutex},
    time::Instant,
};

use axum::{
    extract::{ConnectInfo, Request, State},
    http::{HeaderName, StatusCode, header},
    middleware::Next,
    response::{IntoResponse, Response},
};

const WINDOW_SECONDS: u64 = 60;
const MAX_ADDRESSES: usize = 100_000;

pub struct Limiter {
    caller: Option<HeaderName>,
    per_window: u32,
    start: Instant,
    counts: Mutex<(u64, HashMap<u128, u32>)>,
}

impl Limiter {
    pub fn new(caller: Option<HeaderName>, per_window: u32) -> Self {
        Self { caller, per_window, start: Instant::now(), counts: Mutex::default() }
    }

    fn allows(&self, address: IpAddr) -> bool {
        let window = self.start.elapsed().as_secs() / WINDOW_SECONDS;
        let key = network(address);
        let mut counts = self.counts.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        if counts.0 != window {
            *counts = (window, HashMap::new());
        }
        if counts.1.len() >= MAX_ADDRESSES && !counts.1.contains_key(&key) {
            return true;
        }
        let count = counts.1.entry(key).or_default();
        *count += 1;
        *count <= self.per_window
    }
}

fn network(address: IpAddr) -> u128 {
    match address.to_canonical() {
        IpAddr::V4(address) => address.to_bits().into(),
        IpAddr::V6(address) => address.to_bits() & (!0 << 64),
    }
}

pub async fn limit(State(limiter): State<Arc<Limiter>>, ConnectInfo(peer): ConnectInfo<SocketAddr>, request: Request, next: Next) -> Response {
    let address = limiter
        .caller
        .as_ref()
        .and_then(|name| request.headers().get(name)?.to_str().ok()?.trim().parse().ok())
        .unwrap_or(peer.ip());
    if limiter.allows(address) {
        next.run(request).await
    } else {
        (StatusCode::TOO_MANY_REQUESTS, [(header::RETRY_AFTER, WINDOW_SECONDS.to_string())]).into_response()
    }
}
