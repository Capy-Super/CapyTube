mod net;

use tauri::{webview::{Cookie, PageLoadEvent}, AppHandle, Emitter, Manager, Url, WebviewUrl, WebviewWindow, WebviewWindowBuilder, WindowEvent};

/// Built from apps/desktop/minter by `pnpm minter`: makes proof-of-origin tokens with BotGuard.
const MINTER: &str = include_str!("../minter/minter.js");

/// Google's own sign-in page, coming back to YouTube when done, as youtube.com's "Sign in" does.
const SIGN_IN: &str = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26next%3Dhttps%253A%252F%252Fwww.youtube.com%252F";

/// The hidden window's page: any youtube.com page will do, this one is small.
const MINTER_URL: &str = "https://www.youtube.com/robots.txt";

/// WebView2 arguments, the same for every window (they share one browser, which refuses a window
/// asking for others): wry's own, and no slowing or freezing of hidden pages. Chromium slows the
/// hidden youtube.com window, more so on battery and short of memory, until it no longer answers;
/// without its tokens YouTube stops sending video after a minute. Also in tauri.conf.json (main).
const BROWSER_ARGS: &str = "--disable-features=msWebOOUI,msPdfOOUI,msSmartScreenProtection --disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows";

const SIGN_OUT: &str = "https://accounts.google.com/Logout?continue=https%3A%2F%2Fwww.youtube.com%2F";

const YOUTUBE: &str = "https://www.youtube.com/";

/// The signed-in account's YouTube cookies as the web views hold them now (they share one store, on
/// disk), or None for nobody. Always read anew: YouTube replaces some of them every ten minutes and
/// soon refuses the old ones, so a copy kept aside signs the account out.
/// Waits on the window's own thread: never call it from a synchronous command or a window's handler.
pub(crate) fn account_cookies(window: &WebviewWindow) -> Option<String> {
    let cookies = window.cookies_for_url(Url::parse(YOUTUBE).unwrap()).ok()?;
    if !cookies.iter().any(|c| c.name() == "SAPISID" || c.name() == "__Secure-3PAPISID") {
        return None;
    }
    Some(cookies.iter().map(|c| format!("{}={}", c.name(), c.value())).collect::<Vec<_>>().join("; "))
}

/// The cookie for the whole of [domain], not one host. The cookie crate takes one leading dot off
/// before wry hands the domain to WebView2, which needs it: hence two.
pub(crate) fn whole_domain(mut cookie: Cookie<'static>) -> Cookie<'static> {
    if let Some(domain) = cookie.domain().map(|domain| format!("..{domain}")) {
        cookie.set_domain(domain);
    }
    cookie
}

/// The cookies YouTube needs for the signed-in account, for the main window only.
#[tauri::command]
async fn account_cookie(window: WebviewWindow) -> Option<String> {
    if window.label() != "main" {
        return None;
    }
    account_cookies(&window)
}

/// Loads the hidden youtube.com window again when it did not answer: its page may have failed to
/// load (no network yet when the app started) or its renderer may be gone.
#[tauri::command]
async fn reload_minter(app: AppHandle) -> Result<(), String> {
    let minter = app.get_webview_window("minter").ok_or("No youtube.com window")?;
    minter.navigate(MINTER_URL.parse::<Url>().map_err(|e| e.to_string())?).map_err(|e| e.to_string())
}

/// Opens Google's sign-in in a window of its own. Back on youtube.com with the account's cookies,
/// the window tells the main window and closes.
// async: on Windows a window made inside a synchronous command never loads (it waits on the same thread).
#[tauri::command]
async fn sign_in(app: AppHandle) -> Result<(), String> {
    if let Some(open) = app.get_webview_window("signin") {
        return open.set_focus().map_err(|e| e.to_string());
    }
    let done = app.clone();
    WebviewWindowBuilder::new(&app, "signin", WebviewUrl::External(SIGN_IN.parse::<Url>().map_err(|e| e.to_string())?))
        .title("Sign in – CapyTube")
        .additional_browser_args(BROWSER_ARGS)
        .inner_size(480.0, 680.0)
        .center()
        .on_page_load(move |webview, payload| {
            if payload.event() != PageLoadEvent::Finished || payload.url().host_str() != Some("www.youtube.com") {
                return;
            }
            let app = done.clone();
            // Reading cookies waits on the window's own thread, so not from this handler (it would hang on Windows).
            std::thread::spawn(move || {
                if account_cookies(&webview).is_none() {
                    return; // Not signed in yet (Google may still be asking).
                }
                let _ = app.emit_to("main", "account", true);
                let _ = webview.close();
            });
        })
        .build()
        .map_err(|e| e.to_string())?;
    Ok(())
}

/// Signs in to YouTube again without the viewer, when YouTube no longer takes its cookies: Google's
/// sign-in in a hidden window goes straight through while Google itself still knows the account.
/// False when it does not (it would ask for a password), or nothing came of it in time.
#[tauri::command]
async fn renew_account(app: AppHandle, window: WebviewWindow) -> Result<bool, String> {
    if window.label() != "main" || app.get_webview_window("renew").is_some() {
        return Ok(false);
    }
    let (done, over) = std::sync::mpsc::channel();
    let hidden = WebviewWindowBuilder::new(&app, "renew", WebviewUrl::External(SIGN_IN.parse::<Url>().map_err(|e| e.to_string())?))
        .visible(false)
        .skip_taskbar(true)
        .additional_browser_args(BROWSER_ARGS)
        .on_page_load(move |_, payload| {
            if payload.event() != PageLoadEvent::Finished {
                return;
            }
            let url = payload.url();
            if url.host_str() == Some("www.youtube.com") {
                let _ = done.send(true);
            } else if url.path().contains("/identifier") || url.path().contains("/challenge") {
                let _ = done.send(false);
            }
        })
        .build()
        .map_err(|e| e.to_string())?;
    let back = tauri::async_runtime::spawn_blocking(move || over.recv_timeout(std::time::Duration::from_secs(20)).unwrap_or(false)).await.unwrap_or(false);
    let renewed = back && account_cookies(&hidden).is_some();
    let _ = hidden.close();
    Ok(renewed)
}

/// Forgets the account: YouTube's cookies, and Google's own sign-in in the web views (a hidden
/// window opens Google's sign-out page). Clearing all browsing data instead would also wipe the
/// page's own storage: the local subscriptions, history and settings.
#[tauri::command]
async fn sign_out(app: AppHandle, window: WebviewWindow) -> Result<(), String> {
    for cookie in window.cookies_for_url(Url::parse(YOUTUBE).unwrap()).map_err(|e| e.to_string())? {
        window.delete_cookie(whole_domain(cookie)).map_err(|e| e.to_string())?;
    }
    let _ = app.emit_to("main", "account", false);
    if app.get_webview_window("signout").is_none() {
        WebviewWindowBuilder::new(&app, "signout", WebviewUrl::External(SIGN_OUT.parse::<Url>().map_err(|e| e.to_string())?))
            .visible(false)
            .skip_taskbar(true)
            .additional_browser_args(BROWSER_ARGS)
            .on_page_load(|webview, payload| {
                if payload.event() == PageLoadEvent::Finished && payload.url().host_str() == Some("www.youtube.com") {
                    let _ = webview.close();
                }
            })
            .build()
            .map_err(|e| e.to_string())?;
    }
    Ok(())
}

/// CapyTube Desktop: the CapyTube site in a window of its own. The app's HTTP reaches YouTube
/// directly, so no extension and no server are needed. A hidden window on youtube.com makes the
/// proof-of-origin tokens YouTube asks for, as YouTube's own player does.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .manage(net::Net::new())
        // Updates: latest.json on the "desktop-latest" release, signed with CapyTube's updater key.
        .plugin(tauri_plugin_updater::Builder::new().build())
        .plugin(tauri_plugin_process::init())
        .invoke_handler(tauri::generate_handler![account_cookie, sign_in, renew_account, sign_out, reload_minter, net::net_open, net::net_read, net::net_close])
        .setup(|app| {
            // Up to 0.2.2 a copy of the account's cookies was kept here; it is not to lie around.
            if let Ok(dir) = app.path().app_data_dir() {
                let _ = std::fs::remove_file(dir.join("account"));
            }
            WebviewWindowBuilder::new(app, "minter", WebviewUrl::External(MINTER_URL.parse()?))
                .visible(false)
                .skip_taskbar(true)
                .additional_browser_args(BROWSER_ARGS)
                .initialization_script(MINTER)
                .build()?;
            Ok(())
        })
        // The hidden window would keep the app running: closing the main window ends it.
        .on_window_event(|window, event| {
            if window.label() == "main" && matches!(event, WindowEvent::Destroyed) {
                window.app_handle().exit(0);
            }
        })
        .run(tauri::generate_context!())
        .expect("CapyTube Desktop could not start");
}
