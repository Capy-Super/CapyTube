//! The app's own HTTP to YouTube. One client for everything, so connections stay open from one
//! piece of video to the next, as in a browser. (tauri-plugin-http makes a new client, and so a
//! new connection with its handshakes, for every request: on a slow or lossy network video could
//! not keep up, and every jump stood still.)
//!
//! The page opens a call, reads its body piece by piece, and may close it at any time.
use std::{
    collections::HashMap,
    sync::{Arc, Mutex, RwLock},
    time::Duration,
};

use futures_util::FutureExt;
use reqwest::{
    header::{HeaderMap, HeaderName, HeaderValue},
    redirect::Policy,
    Client, Method, Response, Url,
};
use serde::Serialize;
use tauri::{ipc, State, Window};
use tokio::sync::{Mutex as AsyncMutex, Notify};

/// The only places the page may reach through the app; a redirect elsewhere is not followed.
const HOSTS: [&str; 6] = [
    "youtube.com",
    "googlevideo.com",
    "googleapis.com",
    "google.com",
    "sponsor.ajay.app",
    "returnyoutubedislikeapi.com",
];

/// How much one read hands to the page at most: fewer, larger trips across to the web view.
const PIECE: usize = 512 * 1024;

fn allowed(url: &Url) -> bool {
    url.scheme() == "https"
        && url.host_str().is_some_and(|host| {
            HOSTS.iter().any(|allowed| {
                host == *allowed || host.strip_suffix(allowed).is_some_and(|rest| rest.ends_with('.'))
            })
        })
}

fn client() -> Client {
    Client::builder()
        .connect_timeout(Duration::from_secs(8))
        // Silence, not slowness: starts over with every piece that arrives.
        .read_timeout(Duration::from_secs(10))
        // A connection that died quietly (sleep, a change of Wi-Fi) is found out and dropped.
        .http2_keep_alive_interval(Duration::from_secs(10))
        .http2_keep_alive_timeout(Duration::from_secs(5))
        .http2_keep_alive_while_idle(true)
        .pool_idle_timeout(Duration::from_secs(60))
        .redirect(Policy::custom(|attempt| {
            if attempt.previous().len() > 10 {
                attempt.error("too many redirects")
            } else if allowed(attempt.url()) {
                attempt.follow()
            } else {
                attempt.error("redirect to a place CapyTube does not use")
            }
        }))
        .build()
        .expect("HTTP client")
}

struct Call {
    closed: Notify,
    response: AsyncMutex<Option<Response>>,
}

pub struct Net {
    client: RwLock<Client>,
    calls: Mutex<HashMap<u32, Arc<Call>>>,
}

impl Net {
    pub fn new() -> Self {
        Self { client: RwLock::new(client()), calls: Mutex::default() }
    }

    fn call(&self, id: u32) -> Option<Arc<Call>> {
        self.calls.lock().unwrap().get(&id).cloned()
    }

    fn forget(&self, id: u32) {
        self.calls.lock().unwrap().remove(&id);
    }

    /// After a failed connection: a fresh client, with no stuck connection left in it and the
    /// proxy settings Windows has now (a VPN may have come or gone).
    fn failed(&self, error: reqwest::Error) -> String {
        if error.is_connect() || error.is_timeout() {
            *self.client.write().unwrap() = client();
        }
        // Without the address: it holds the video's signed link.
        let error = error.without_url();
        let cause = std::error::Error::source(&error).map(|s| format!(" ({s})")).unwrap_or_default();
        format!("{error}{cause}")
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Head {
    status: u16,
    status_text: String,
    url: String,
    headers: Vec<(String, String)>,
}

const CLOSED: &str = "Request cancelled";

/// Sends a request and answers with its status and headers; the body waits for [net_read].
#[tauri::command]
pub async fn net_open(
    window: Window,
    net: State<'_, Net>,
    id: u32,
    url: String,
    method: String,
    headers: Vec<(String, String)>,
    body: Option<Vec<u8>>,
) -> Result<Head, String> {
    if window.label() != "main" {
        return Err("Not from this window".into());
    }
    let url = Url::parse(&url).map_err(|e| e.to_string())?;
    if !allowed(&url) {
        return Err(format!("CapyTube does not use {}", url.host_str().unwrap_or("this address")));
    }
    let method = Method::from_bytes(method.as_bytes()).map_err(|e| e.to_string())?;
    let mut map = HeaderMap::new();
    for (name, value) in headers {
        let name = HeaderName::from_bytes(name.as_bytes()).map_err(|e| e.to_string())?;
        map.append(name, HeaderValue::from_str(&value).map_err(|e| e.to_string())?);
    }

    let call = Arc::new(Call { closed: Notify::new(), response: AsyncMutex::new(None) });
    net.calls.lock().unwrap().insert(id, call.clone());
    let client = net.client.read().unwrap().clone();
    let mut request = client.request(method, url).headers(map);
    if let Some(body) = body {
        request = request.body(body);
    }
    let sent = tokio::select! {
        _ = call.closed.notified() => Err(CLOSED.to_string()),
        sent = request.send() => sent.map_err(|e| net.failed(e)),
    };
    let response = match sent {
        Ok(response) => response,
        Err(error) => {
            net.forget(id);
            return Err(error);
        }
    };
    let head = Head {
        status: response.status().as_u16(),
        status_text: response.status().canonical_reason().unwrap_or_default().into(),
        url: response.url().to_string(),
        headers: response
            .headers()
            .iter()
            .map(|(name, value)| (name.to_string(), value.as_bytes().iter().map(|&b| b as char).collect()))
            .collect(),
    };
    *call.response.lock().await = Some(response);
    Ok(head)
}

/// The next piece of the body, as much as has arrived; empty at its end.
#[tauri::command]
pub async fn net_read(window: Window, net: State<'_, Net>, id: u32) -> Result<ipc::Response, String> {
    if window.label() != "main" {
        return Err("Not from this window".into());
    }
    let call = net.call(id).ok_or(CLOSED)?;
    let mut held = call.response.lock().await;
    let response = held.as_mut().ok_or(CLOSED)?;
    let first = tokio::select! {
        _ = call.closed.notified() => Err(CLOSED.to_string()),
        first = response.chunk() => first.map_err(|e| net.failed(e)),
    };
    let mut piece = match first {
        Ok(Some(first)) => first.to_vec(),
        end => {
            net.forget(id);
            return end.map(|_| ipc::Response::new(Vec::new()));
        }
    };
    while piece.len() < PIECE {
        match response.chunk().now_or_never() {
            Some(Ok(Some(more))) => piece.extend_from_slice(&more),
            Some(Err(error)) => {
                net.forget(id);
                return Err(net.failed(error));
            }
            // Nothing more yet, or the end: the next read finds out which.
            _ => break,
        }
    }
    Ok(ipc::Response::new(piece))
}

/// Stops a call, sent or not; closing one that is already over does nothing.
#[tauri::command]
pub fn net_close(net: State<'_, Net>, id: u32) {
    if let Some(call) = net.calls.lock().unwrap().remove(&id) {
        call.closed.notify_one();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_youtubes_places() {
        let ok = |url: &str| allowed(&Url::parse(url).unwrap());
        assert!(ok("https://www.youtube.com/youtubei/v1/player"));
        assert!(ok("https://rr3---sn-abc.googlevideo.com/videoplayback"));
        assert!(ok("https://youtube.com/"));
        assert!(!ok("http://www.youtube.com/"));
        assert!(!ok("https://notyoutube.com/"));
        assert!(!ok("https://youtube.com.example.org/"));
        assert!(!ok("https://user@example.org/youtube.com"));
        assert!(!ok("https://127.0.0.1/"));
    }
}
