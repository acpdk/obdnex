mod causes;
mod knowledge;
mod learn;
mod limit;
mod llm;
mod ontology;
mod reports;
mod review;

use std::{env, net::SocketAddr, sync::Arc};

use axum::{
    Router,
    extract::DefaultBodyLimit,
    http::HeaderName,
    middleware,
    routing::{get, post},
};
use sqlx::{PgPool, postgres::PgPoolOptions};
use tokio::{
    net::TcpListener,
    signal::unix::{SignalKind, signal},
};

const USAGE: &str = "usage: obdmain-server [ontology <faults.jsonl>]";

#[tokio::main]
async fn main() {
    let database = env::var("DATABASE_URL").expect("DATABASE_URL");
    let db = PgPoolOptions::new().max_connections(16).connect(&database).await.expect("database");
    sqlx::migrate!().run(&db).await.expect("migrations");
    let llm = llm::Llm::from_env();

    match env::args().nth(1).as_deref() {
        None => serve(db, llm).await,
        Some("ontology") => {
            let catalog = env::args().nth(2).expect(USAGE);
            let llm = llm.expect("DEEPSEEK_API_KEY");
            ontology::build(&db, &llm, &catalog).await.expect("ontology");
        }
        Some(_) => panic!("{USAGE}"),
    }
}

async fn serve(db: PgPool, llm: Option<llm::Llm>) {
    let address = env::var("ADDR").unwrap_or_else(|_| "0.0.0.0:8080".into());
    let caller = env::var("CALLER_HEADER").ok().map(|name| HeaderName::try_from(name).expect("CALLER_HEADER"));
    let per_minute = env::var("REQUESTS_PER_MINUTE").map_or(60, |value| value.parse().expect("REQUESTS_PER_MINUTE"));

    tokio::spawn(learn::every_day(db.clone(), llm));
    let listener = TcpListener::bind(&address).await.expect("address");
    axum::serve(listener, app(db, limit::Limiter::new(caller, per_minute)).into_make_service_with_connect_info::<SocketAddr>())
        .with_graceful_shutdown(shutdown())
        .await
        .expect("server");
}

fn app(db: PgPool, limiter: limit::Limiter) -> Router {
    Router::new()
        .route("/v1/reports", post(reports::receive).layer(DefaultBodyLimit::max(reports::MAX_BODY)))
        .route("/v1/knowledge", get(knowledge::send))
        .layer(middleware::from_fn_with_state(Arc::new(limiter), limit::limit))
        .route("/health", get(|| async { "ok" }))
        .with_state(db)
}

async fn shutdown() {
    let mut terminate = signal(SignalKind::terminate()).expect("signal");
    tokio::select! {
        _ = tokio::signal::ctrl_c() => {}
        _ = terminate.recv() => {}
    }
}
