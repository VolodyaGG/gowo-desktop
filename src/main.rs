mod webkit;

use objc2_app_kit::{NSBeep, NSPasteboard, NSPasteboardTypeString};
use tauri::{
    menu::{Menu, MenuItem, Submenu},
    webview::NewWindowResponse,
    Url, WebviewUrl, WebviewWindow, WebviewWindowBuilder,
};

const HOME: &str = "https://gowo.io/";
const START: &str = "tauri://localhost/start.html";
const FILTER_ERROR: &str = "tauri://localhost/filter-error.html";

fn invite_url(input: &str) -> Option<Url> {
    let input = input.trim();
    if input.len() > 2048 {
        return None;
    }
    let url = Url::parse(input).ok()?;
    (url.scheme() == "https"
        && matches!(
            url.host_str(),
            Some("gowo.io" | "www.gowo.io" | "gowo.tv" | "www.gowo.tv")
        )
        && url.port().is_none()
        && url.username().is_empty()
        && url.password().is_none()
        && url.path() != "/")
        .then_some(url)
}

fn install_menu(app: &tauri::App, window: WebviewWindow) -> tauri::Result<()> {
    let menu = Menu::default(app.handle())?;
    let home = MenuItem::with_id(app, "gowo-home", "Каталог Gowo", true, Some("Cmd+1"))?;
    let reload = MenuItem::with_id(app, "gowo-reload", "Обновить", true, Some("Cmd+R"))?;
    let invite = MenuItem::with_id(
        app,
        "gowo-invite",
        "Открыть приглашение из буфера",
        true,
        Some("Cmd+Shift+V"),
    )?;
    menu.append(&Submenu::with_items(
        app,
        "Gowo",
        true,
        &[&home, &reload, &invite],
    )?)?;
    app.set_menu(menu)?;

    app.on_menu_event(move |_, event| {
        // The native menu must not load a remote page before WebKit installs the filter.
        if !window.url().is_ok_and(|url| url.scheme() == "https") {
            return;
        }
        let result = match event.id().as_ref() {
            "gowo-home" => window.navigate(Url::parse(HOME).expect("valid Gowo home URL")),
            "gowo-reload" => window.reload(),
            "gowo-invite" => {
                let url = NSPasteboard::generalPasteboard()
                    .stringForType(unsafe { NSPasteboardTypeString })
                    .and_then(|text| invite_url(&text.to_string()));
                let Some(url) = url else {
                    NSBeep();
                    return;
                };
                window.navigate(url)
            }
            _ => return,
        };
        if let Err(error) = result {
            eprintln!("Gowo navigation: {error}");
            NSBeep();
        }
    });
    Ok(())
}

fn main() {
    tauri::Builder::default()
        .setup(|app| {
            let window =
                WebviewWindowBuilder::new(app, "gowo", WebviewUrl::App("start.html".into()))
                    .title("Gowo Desktop")
                    .inner_size(1150.0, 760.0)
                    .min_inner_size(640.0, 420.0)
                    .on_navigation(|url| {
                        matches!(url.as_str(), START | FILTER_ERROR)
                            || (url.scheme() == "https"
                                && url.host_str() != Some("accounts.google.com"))
                    })
                    .on_new_window(|_, _| NewWindowResponse::Deny)
                    .initialization_script_for_all_frames(include_str!("gowo-fullscreen.js"))
                    .build()?;
            webkit::load(&window)?;
            install_menu(app, window)?;
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("Gowo Desktop could not start");
}

#[cfg(test)]
mod tests {
    use super::invite_url;

    #[test]
    fn keeps_room_invite_parameters() {
        let invite = "https://gowo.io/orooms/fixture?platform=vibix#invite";
        assert_eq!(invite_url(invite).unwrap().as_str(), invite);
    }

    #[test]
    fn rejects_urls_outside_gowo_rooms() {
        for input in [
            "https://gowo.io.example/room",
            "https://elsewhere.test@gowo.io/room",
            "https://gowo.io:444/room",
            "http://gowo.io/room",
            "https://gowo.io/",
        ] {
            assert!(invite_url(input).is_none(), "{input}");
        }
    }
}
