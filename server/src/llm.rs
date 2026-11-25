use std::{env, time::Duration};

use serde::{Deserialize, de::DeserializeOwned};
use serde_json::{Value, json};

const ATTEMPTS: u64 = 3;
const MAX_TOKENS: u32 = 65_536;
const TIMEOUT: Duration = Duration::from_secs(600);

pub type Error = Box<dyn std::error::Error + Send + Sync>;

#[derive(Clone)]
pub struct Llm {
    http: reqwest::Client,
    url: String,
    key: String,
    pub model: String,
}

#[derive(Deserialize)]
struct Reply {
    choices: Vec<Choice>,
}

#[derive(Deserialize)]
struct Choice {
    message: Message,
}

#[derive(Deserialize)]
struct Message {
    content: String,
}

impl Llm {
    pub fn from_env() -> Option<Self> {
        let key = env::var("DEEPSEEK_API_KEY").ok().filter(|key| !key.is_empty())?;
        let base = env::var("LLM_URL").unwrap_or_else(|_| "https://api.deepseek.com".into());
        let _ = rustls::crypto::ring::default_provider().install_default();
        Some(Self {
            http: reqwest::Client::builder().timeout(TIMEOUT).build().expect("http client"),
            url: format!("{base}/chat/completions"),
            key,
            model: env::var("LLM_MODEL").unwrap_or_else(|_| "deepseek-flash".into()),
        })
    }

    pub async fn ask<T: DeserializeOwned>(&self, system: &str, user: &str, think: bool) -> Result<T, Error> {
        let body = json!({
            "model": self.model,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
            "response_format": {"type": "json_object"},
            "max_tokens": MAX_TOKENS,
            "thinking": {"type": if think { "enabled" } else { "disabled" }},
        });
        for attempt in 1.. {
            match self.send(&body).await.and_then(|content| Ok(serde_json::from_str(&content)?)) {
                Ok(answer) => return Ok(answer),
                Err(error) if attempt < ATTEMPTS && retryable(&error) => {
                    eprintln!("llm: {error}, retrying");
                    tokio::time::sleep(Duration::from_secs(5 * attempt)).await;
                }
                Err(error) => return Err(error),
            }
        }
        unreachable!()
    }

    async fn send(&self, body: &Value) -> Result<String, Error> {
        let reply: Reply = self.http.post(&self.url).bearer_auth(&self.key).json(body).send().await?.error_for_status()?.json().await?;
        reply.choices.into_iter().next().map(|choice| choice.message.content).ok_or_else(|| "empty reply".into())
    }
}

fn retryable(error: &Error) -> bool {
    let status = error.downcast_ref::<reqwest::Error>().and_then(reqwest::Error::status);
    status.is_none_or(|status| status.is_server_error() || status == reqwest::StatusCode::TOO_MANY_REQUESTS)
}
