use block2::RcBlock;
use objc2::MainThreadMarker;
use objc2_foundation::{NSError, NSString};
use objc2_web_kit::{WKContentRuleList, WKContentRuleListStore, WKWebView};
use tauri::{Manager, Url, WebviewWindow};

use crate::{FILTER_ERROR, HOME};

const BUILTIN_RULES: &str = include_str!("gowo-blocklist.json");

pub fn load(window: &WebviewWindow) -> tauri::Result<()> {
    let resources = window.path().resource_dir().ok();
    let window = window.clone();
    window.clone().with_webview(move |platform| {
        let marker = MainThreadMarker::new().expect("WebKit callback runs on the main thread");
        // Tauri provides a live WKWebView on the main thread.
        let native = unsafe { &*platform.inner().cast::<WKWebView>() };
        let config = unsafe { native.configuration() };
        let preferences = unsafe { config.preferences() };
        // The bundled player script expands fullscreen video to the webview bounds.
        unsafe { preferences.setElementFullscreenEnabled(false) };
        let controller = unsafe { config.userContentController() };

        let Some(store) = (unsafe { WKContentRuleListStore::defaultStore(marker) }) else {
            eprintln!("WebKit content blocking is unavailable");
            navigate(&window, FILTER_ERROR);
            return;
        };
        let imported = resources
            .and_then(|folder| std::fs::read_to_string(folder.join("AdBlock-WebKit.json")).ok());
        let rules = NSString::from_str(imported.as_deref().unwrap_or(BUILTIN_RULES));
        let identifier = NSString::from_str("gowo-desktop.ads");
        let completion = RcBlock::new(move |list: *mut WKContentRuleList, error: *mut NSError| {
            if let Some(list) = unsafe { list.as_ref() } {
                unsafe { controller.addContentRuleList(list) };
                navigate(&window, HOME);
                return;
            }
            if let Some(error) = unsafe { error.as_ref() } {
                eprintln!("Gowo ad filter: {}", error.localizedDescription());
            }
            navigate(&window, FILTER_ERROR);
        });
        unsafe {
            store.compileContentRuleListForIdentifier_encodedContentRuleList_completionHandler(
                Some(&identifier),
                Some(&rules),
                Some(&completion),
            );
        }
    })
}

fn navigate(window: &WebviewWindow, url: &str) {
    if let Err(error) = window.navigate(Url::parse(url).expect("valid built-in URL")) {
        eprintln!("Gowo navigation: {error}");
    }
}
