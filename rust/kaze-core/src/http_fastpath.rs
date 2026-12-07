use futures_util::StreamExt;
use once_cell::sync::Lazy;
use reqwest::header::{HeaderMap, HeaderName, HeaderValue};
use std::path::Path;
use std::time::Duration;
use tokio::io::AsyncWriteExt;
use tokio::runtime::Runtime;

static RUNTIME: Lazy<Runtime> = Lazy::new(|| {
    tokio::runtime::Builder::new_multi_thread()
        .worker_threads(2)
        .thread_name("kaze-rust-io")
        .enable_all()
        .build()
        .expect("Failed to initialize KazeCore Tokio runtime")
});

static HTTP_CLIENT: Lazy<reqwest::Client> = Lazy::new(|| {
    reqwest::Client::builder()
        .pool_max_idle_per_host(16)
        .pool_idle_timeout(Duration::from_secs(120))
        .tcp_nodelay(true)
        .tcp_keepalive(Duration::from_secs(30))
        .connect_timeout(Duration::from_secs(12))
        .http2_adaptive_window(true)
        .http2_keep_alive_interval(Duration::from_secs(20))
        .http2_keep_alive_timeout(Duration::from_secs(10))
        .redirect(reqwest::redirect::Policy::limited(8))
        .build()
        .expect("Failed to initialize KazeCore Reqwest HTTP/2 client")
});

/// Zero-GC native Rust HTTP/2 + Rustls streaming image download directly to disk.
/// Returns `Some(content_type)` on HTTP 2xx non-empty success; returns `None` on any error or
/// non-2xx status (e.g. Cloudflare 403/503) so the Kotlin caller cleanly falls back to OkHttp.
pub fn fetch_url_to_file(
    url: &str,
    headers: &[(String, String)],
    dest_path: &Path,
    timeout_ms: u64,
) -> Option<String> {
    let mut header_map = HeaderMap::with_capacity(headers.len());
    for (k, v) in headers {
        if let (Ok(name), Ok(val)) = (
            HeaderName::from_bytes(k.as_bytes()),
            HeaderValue::from_str(v),
        ) {
            header_map.insert(name, val);
        }
    }

    let url_owned = url.to_string();
    let dest_owned = dest_path.to_path_buf();
    let timeout = Duration::from_millis(timeout_ms.clamp(2_000, 60_000));

    RUNTIME.block_on(async move {
        let response = HTTP_CLIENT
            .get(&url_owned)
            .headers(header_map)
            .timeout(timeout)
            .send()
            .await
            .ok()?;

        if !response.status().is_success() {
            return None;
        }

        let content_type = response
            .headers()
            .get(reqwest::header::CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .unwrap_or("")
            .to_string();

        // Reject HTML responses (e.g. silent Cloudflare / error pages) so OkHttp fallback handles them.
        if content_type.to_ascii_lowercase().starts_with("text/html") {
            return None;
        }

        let mut file = tokio::fs::File::create(&dest_owned).await.ok()?;
        let mut stream = response.bytes_stream();
        let mut written: usize = 0;

        while let Some(chunk_res) = stream.next().await {
            let chunk = match chunk_res {
                Ok(c) => c,
                Err(_) => {
                    let _ = tokio::fs::remove_file(&dest_owned).await;
                    return None;
                }
            };
            if file.write_all(&chunk).await.is_err() {
                let _ = tokio::fs::remove_file(&dest_owned).await;
                return None;
            }
            written += chunk.len();
        }

        if written == 0 || file.flush().await.is_err() {
            let _ = tokio::fs::remove_file(&dest_owned).await;
            return None;
        }

        Some(content_type)
    })
}
