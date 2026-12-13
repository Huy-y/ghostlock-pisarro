use dioxus::prelude::*;
use serde::Deserialize;
use serde_json::Value;
use wasm_bindgen::prelude::*;

#[derive(Clone, Deserialize)]
struct ResultData { code: i32, stdout: String, timed_out: bool, truncated: bool }

#[derive(Clone, Deserialize, PartialEq)]
struct Package { name: String, label: String, icon: String, locked: bool, missing: bool }

#[wasm_bindgen]
extern "C" {
    #[wasm_bindgen(js_namespace = GhostLock)]
    fn start(script: &str) -> String;
    #[wasm_bindgen(js_namespace = GhostLock)]
    fn poll(job: &str) -> String;
    #[wasm_bindgen(js_namespace = GhostLock)]
    fn list_packages() -> String;
    #[wasm_bindgen(js_namespace = GhostLock)]
    fn removed(pkg: &str);
    #[wasm_bindgen(js_namespace = GhostLock)]
    fn restored(pkg: &str);
}

async fn root(script: &str) -> ResultData {
    let job: Value = serde_json::from_str(&start(script)).unwrap_or(Value::Null);
    let id = job.get("id").and_then(Value::as_str).unwrap_or("").to_string();
    if id.is_empty() {
        return ResultData { code: -1, stdout: "bridge unavailable".into(), timed_out: false, truncated: false };
    }
    let response = async move {
        loop {
            let value: Value = serde_json::from_str(&poll(&id)).unwrap_or(Value::Null);
            if value.get("done").and_then(Value::as_bool).unwrap_or(false) { break value; }
            gloo_timers::future::sleep(std::time::Duration::from_millis(100)).await;
        }
    }.await;
    serde_json::from_value(response).unwrap_or(ResultData {
        code: -1, stdout: "invalid bridge response".into(), timed_out: false, truncated: false,
    })
}

#[component]
fn Icon(kind: String) -> Element {
    let paths = match kind.as_str() {
        "terminal" => rsx! {
            rect { x: "3", y: "4", width: "18", height: "16", rx: "3" }
            path { d: "m7 9 3 3-3 3M13 15h4" }
        },
        "apps" => rsx! {
            rect { x: "3", y: "3", width: "7", height: "7", rx: "2" }
            rect { x: "14", y: "3", width: "7", height: "7", rx: "2" }
            rect { x: "3", y: "14", width: "7", height: "7", rx: "2" }
            rect { x: "14", y: "14", width: "7", height: "7", rx: "2" }
        },
        "play" => rsx! { path { d: "m9 5 11 7-11 7z" } },
        "check" => rsx! {
            path { d: "M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6z" }
            path { d: "m8.5 12 2.3 2.3 4.7-5" }
        },
        _ => rsx! {},
    };
    rsx! {
        svg { view_box: "0 0 24 24", width: "22", height: "22", fill: "none", stroke: "currentColor", stroke_width: "1.8", stroke_linecap: "round", stroke_linejoin: "round", "aria-hidden": "true", {paths} }
    }
}

#[component]
fn PackageRow(pkg: Package, state: String, mut dialog: Signal<Option<Package>>) -> Element {
    let selected = pkg.clone();
    rsx! {
        button { class: "package-row", onclick: move |_| dialog.set(Some(selected.clone())),
            if pkg.icon.is_empty() {
                span { class: "package-mark", if pkg.missing { "↺" } else { "PKG" } }
            } else {
                img { class: "package-icon", src: "{pkg.icon}", alt: "" }
            }
            span { class: "package-copy",
                strong { "{pkg.label}" }
                small { "{pkg.name} · {state}" }
            }
            if pkg.missing {
                span { class: "removed-badge", "ĐÃ GỠ" }
            } else {
                span { class: "row-action",
                    if pkg.locked {
                        svg { view_box: "0 0 24 24", width: "20", height: "20", fill: "none", stroke: "currentColor", stroke_width: "1.8", stroke_linecap: "round", stroke_linejoin: "round", "aria-label": "Khoá", role: "img",
                            rect { x: "5", y: "10", width: "14", height: "11", rx: "2" }
                            path { d: "M8 10V7a4 4 0 0 1 8 0v3" }
                        }
                    } else {
                        svg { view_box: "0 0 24 24", width: "20", height: "20", fill: "none", stroke: "currentColor", stroke_width: "1.8", stroke_linecap: "round", stroke_linejoin: "round", "aria-label": "Mở khoá", role: "img",
                            rect { x: "5", y: "10", width: "14", height: "11", rx: "2" }
                            path { d: "M8 10V7a4 4 0 0 1 7.5-2" }
                        }
                    }
                }
            }
        }
    }
}

fn main() { dioxus::launch(app); }

#[component]
fn app() -> Element {
    let mut tab = use_signal(|| 0);
    let mut output = use_signal(|| "GhostLock terminal · Magisk su\n".to_string());
    let mut command = use_signal(String::new);
    let mut status = use_signal(|| "Đang kiểm tra root…".to_string());
    let mut packages = use_signal(Vec::<Package>::new);
    let mut query = use_signal(String::new);
    let mut dialog = use_signal(|| Option::<Package>::None);
    let mut notice = use_signal(String::new);
    let mut busy = use_signal(|| false);

    use_effect(move || {
        if !notice.read().is_empty() {
            spawn(async move {
                gloo_timers::future::sleep(std::time::Duration::from_secs(3)).await;
                notice.set(String::new());
            });
        }
    });

    use_effect(move || {
        spawn(async move {
            let r = root("id; magisk -v").await;
            status.set(if r.code == 0 && r.stdout.contains("uid=0") {
                "ROOT SẴN SÀNG · ".to_string() + r.stdout.lines().last().unwrap_or("")
            } else {
                "Chưa có quyền root · mở Magisk và cho phép GhostLock".into()
            });
        });
    });

    let mut execute = move |script: String| {
        if *busy.read() { return; }
        busy.set(true);
        output.set(format!("$ {script}\n"));
        spawn(async move {
            let r = root(&script).await;
            output.set(format!("$ {script}\n[{}]\n{}{}", r.code, r.stdout,
                if r.timed_out { "\nĐã dừng lệnh sau 30 giây." }
                else if r.truncated { "\nĐầu ra đã bị giới hạn." } else { "" }));
            busy.set(false);
        });
    };

    let mut switch = move |next: i32| {
        tab.set(next);
        if next == 1 {
            spawn(async move {
                let mut list: Vec<Package> = serde_json::from_str(&list_packages()).unwrap_or_default();
                list.sort_by(|a, b| a.label.to_lowercase().cmp(&b.label.to_lowercase()));
                packages.set(list);
            });
        }
    };

    let filtered: Vec<Package> = packages.read().iter().filter(|p| {
        let q = query.read().to_lowercase();
        q.is_empty() || p.name.to_lowercase().contains(&q) || p.label.to_lowercase().contains(&q)
    }).cloned().collect();
    let rows: Vec<_> = filtered.iter().map(|pkg| {
        let state = if pkg.missing { "đã gỡ" } else if pkg.locked { "khoá" } else { "hệ thống" }.to_string();
        (pkg.clone(), state)
    }).collect();

    let selected_dialog = dialog.read().clone();
    let uninstall_pkg = selected_dialog.clone().unwrap_or_else(|| Package {
        name: String::new(), label: String::new(), icon: String::new(), locked: true, missing: false,
    });
    let restore_pkg = selected_dialog.clone().unwrap_or_else(|| Package {
        name: String::new(), label: String::new(), icon: String::new(), locked: true, missing: false,
    });

    rsx! {
        style { { include_str!("../style.css") } }
        div { class: "app-shell",
            header { class: "topbar",
                div { class: "brand-block",
                    span { class: "eyebrow", "DEVICE ROOT TOOLKIT" }
                    h1 { "GHOSTLOCK" }
                }
                span { class: "root-badge", "MT6877 / SU" }
            }
            div { class: "status-strip", class: if status.read().contains("SẴN SÀNG") { "ready" } else { "" },
                span { class: "status-dot" }
                span { {status.read().clone()} }
            }
            nav { class: "tabs", "aria-label": "Main sections",
                button { class: if *tab.read() == 0 { "tab active" } else { "tab" }, onclick: move |_| switch(0), "aria-label": "Terminal", title: "Terminal", Icon { kind: "terminal" } }
                button { class: if *tab.read() == 1 { "tab active" } else { "tab" }, onclick: move |_| switch(1), "aria-label": "Ứng dụng", title: "Ứng dụng", Icon { kind: "apps" } }
            }
            main { class: "content",
                if *tab.read() == 0 {
                    section { class: "terminal-section",
                        div { class: "section-heading",
                            div { h2 { "Terminal" } p { "Lệnh chạy trực tiếp qua Magisk su." } }
                        }
                        pre { class: "console", {output.read().clone()} }
                        form { class: "command-form", onsubmit: move |e| {
                            e.prevent_default();
                            let value = command.read().clone();
                            execute(value);
                        },
                            input { value: "{command}", oninput: move |e| command.set(e.value()), placeholder: "Nhập lệnh…", "aria-label": "Root command" }
                            button { class: "primary run-button", disabled: *busy.read(), "aria-label": "Chạy lệnh", title: "Chạy lệnh", Icon { kind: "play" } }
                        }
                        button { class: "secondary full icon-button", onclick: move |_| execute("id; magisk -v; magisk -V".into()), "aria-label": "Kiểm tra root", Icon { kind: "check" } span { "Kiểm tra root" } }
                    }
                } else {
                    section { class: "apps-section",
                        div { class: "section-heading",
                            div { h2 { "Ứng dụng hệ thống" } p { "Gỡ cho user 0. Không xoá partition hệ thống." } }
                            span { class: "count", "{packages.read().len()}" }
                        }
                        input { class: "search", value: "{query}", oninput: move |e| query.set(e.value()), placeholder: "Tìm tên hoặc package…", "aria-label": "Search packages" }
                        div { class: "package-list",
                            for (pkg, state) in rows {
                                PackageRow { pkg: pkg, state: state, dialog: dialog }
                            }
                        }
                    }
                }
            }
        }
        if !notice.read().is_empty() {
            div { class: "toast", role: "status", "aria-live": "polite", "{notice}" }
        }
        if let Some(pkg) = selected_dialog {
            div { class: "modal-backdrop", onclick: move |_| dialog.set(None),
                section { class: "dialog", onclick: move |e| e.stop_propagation(),
                    span { class: "eyebrow", "SYSTEM PACKAGE" }
                    div { class: "dialog-title",
                        if pkg.icon.is_empty() {
                            span { class: "package-mark", "↺" }
                        } else {
                            img { class: "dialog-icon", src: "{pkg.icon}", alt: "" }
                        }
                        h2 { "{pkg.label}" }
                    }
                    p { class: "dialog-copy", "{pkg.name}\n\nChỉ gỡ cho người dùng hiện tại. Package có thể cài lại bằng install-existing; dữ liệu app không được khôi phục." }
                    div { class: "dialog-actions",
                        if !pkg.missing {
                            button { class: "danger", disabled: pkg.locked, onclick: move |_| {
                            if uninstall_pkg.locked || uninstall_pkg.missing { return; }
                            let p = uninstall_pkg.name.clone();
                            notice.set("Đang xử lý…".into());
                            spawn(async move {
                                let r = root(&format!("pm uninstall --user 0 '{p}'")).await;
                                if r.code == 0 { removed(&p); } else { restored(&p); }
                                notice.set(r.stdout.trim().to_string()); dialog.set(None); switch(1);
                            });
                            }, "Gỡ khỏi user 0" } }
                        if pkg.missing {
                            button { class: "primary", onclick: move |_| {
                            let p = restore_pkg.name.clone();
                            spawn(async move {
                                let r = root(&format!("pm install-existing --user 0 '{p}'")).await;
                                if r.code == 0 { restored(&p); } else { removed(&p); }
                                notice.set(r.stdout.trim().to_string()); dialog.set(None); switch(1);
                            });
                        }, "Khôi phục" } }
                        button { class: "secondary dialog-close", onclick: move |_| dialog.set(None), "Đóng" }
                    }
                }
            }
        }
    }
}
