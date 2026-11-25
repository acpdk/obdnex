use axum::{
    extract::State,
    http::{HeaderMap, StatusCode, header},
    response::{IntoResponse, Response},
};
use sqlx::PgPool;

const CACHE: &str = "public, max-age=3600";
const LATEST: &str = "SELECT max(version) FROM knowledge WHERE state = 'published'";
const BUNDLE: &str = "SELECT bundle FROM knowledge WHERE version = $1";

pub async fn send(State(db): State<PgPool>, headers: HeaderMap) -> Response {
    match respond(&db, &headers).await {
        Ok(response) => response,
        Err(error) => {
            eprintln!("knowledge: {error}");
            StatusCode::SERVICE_UNAVAILABLE.into_response()
        }
    }
}

async fn respond(db: &PgPool, headers: &HeaderMap) -> sqlx::Result<Response> {
    let Some(version) = sqlx::query_scalar::<_, Option<i64>>(LATEST).fetch_one(db).await? else {
        return Ok(StatusCode::NO_CONTENT.into_response());
    };
    let etag = format!("\"{version}\"");
    if matches(headers, &etag) {
        return Ok((StatusCode::NOT_MODIFIED, [(header::ETAG, etag)], [(header::CACHE_CONTROL, CACHE)]).into_response());
    }
    let bundle: Vec<u8> = sqlx::query_scalar(BUNDLE).bind(version).fetch_one(db).await?;
    Ok((
        [(header::ETAG, etag)],
        [(header::CACHE_CONTROL, CACHE), (header::CONTENT_TYPE, "application/json"), (header::CONTENT_ENCODING, "gzip")],
        bundle,
    )
        .into_response())
}

fn matches(headers: &HeaderMap, etag: &str) -> bool {
    headers
        .get(header::IF_NONE_MATCH)
        .and_then(|tags| tags.to_str().ok())
        .is_some_and(|tags| tags.split(',').any(|tag| tag.trim().trim_start_matches("W/") == etag))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn asking(tags: &str) -> HeaderMap {
        HeaderMap::from_iter([(header::IF_NONE_MATCH, tags.parse().unwrap())])
    }

    #[test]
    fn matches_strong_weak_and_listed_tags() {
        assert!(matches(&asking("\"5\""), "\"5\""));
        assert!(matches(&asking("W/\"5\""), "\"5\""));
        assert!(matches(&asking("\"4\", W/\"5\""), "\"5\""));
        assert!(!matches(&asking("\"4\""), "\"5\""));
        assert!(!matches(&HeaderMap::new(), "\"5\""));
    }
}
