#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod minecraft;
mod mods;

use eframe::egui::{
    self, Align2, Color32, ColorImage, CornerRadius, FontData, FontDefinitions, FontFamily, FontId,
    IconData, Pos2, Rect, ScrollArea, Sense, Stroke, StrokeKind, TextureHandle, TextureOptions,
    Vec2, ViewportCommand,
};
use minecraft::{
    catalyst_dir, fetch_latest_github_release, is_game_files_ready, mods_dir, parse_github_repo,
    prepare_and_launch,
};
use mods::{
    delete_mod, find_local_dev_mod_jar, import_local_jar, install_curseforge_mod,
    install_mod_from_url, install_modrinth_project, is_catalyst_mod_installed,
    pick_jar_files_native, scan_installed_mods, search_curseforge, search_modrinth, toggle_mod,
    CatalogMod, GameVersion, InstalledMod, ModSource,
};
use serde::{Deserialize, Serialize};
use std::collections::HashSet;
use std::fs;
use std::path::PathBuf;
use std::process::Command;
use std::sync::{Arc, Mutex};
use std::thread;

const GITHUB_REPO: &str = "Githb12341321/Catalyst";
const DEFAULT_DOWNLOAD_URL: &str = "";
const ICON_RGBA: &[u8] = include_bytes!("../assets/icon-64.rgba");

fn main() -> eframe::Result {
    let icon = Arc::new(IconData {
        rgba: ICON_RGBA.to_vec(),
        width: 64,
        height: 64,
    });
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([880.0, 650.0])
            .with_decorations(false)
            .with_transparent(true)
            .with_resizable(false)
            .with_icon(icon),
        ..Default::default()
    };

    eframe::run_native(
        "Offline Loader",
        options,
        Box::new(|cc| Ok(Box::new(CatalystLoaderApp::new(cc)))),
    )
}

#[derive(Clone, Copy)]
struct LoaderTheme {
    name: &'static str,
    window_bg: Color32,
    card_bg: Color32,
    inner_bg: Color32,
    elevated_bg: Color32,
    border: Color32,
    primary: Color32,
    secondary: Color32,
    text: Color32,
    muted: Color32,
    positive: Color32,
}

const THEMES: &[LoaderTheme] = &[
    LoaderTheme {
        name: "Offline",
        window_bg: Color32::from_rgb(13, 13, 13),
        card_bg: Color32::from_rgb(21, 21, 21),
        inner_bg: Color32::from_rgb(15, 15, 15),
        elevated_bg: Color32::from_rgb(28, 28, 28),
        border: Color32::from_rgb(53, 53, 53),
        primary: Color32::from_rgb(127, 127, 127),
        secondary: Color32::from_rgb(126, 126, 126),
        text: Color32::from_rgb(245, 245, 245),
        muted: Color32::from_rgb(157, 157, 157),
        positive: Color32::from_rgb(183, 183, 183),
    },
    LoaderTheme {
        name: "Obsidian",
        window_bg: Color32::from_rgb(13, 13, 13),
        card_bg: Color32::from_rgb(24, 24, 24),
        inner_bg: Color32::from_rgb(17, 17, 17),
        elevated_bg: Color32::from_rgb(37, 37, 37),
        border: Color32::from_rgb(63, 63, 63),
        primary: Color32::from_rgb(228, 228, 228),
        secondary: Color32::from_rgb(144, 144, 144),
        text: Color32::from_rgb(251, 251, 251),
        muted: Color32::from_rgb(162, 162, 162),
        positive: Color32::from_rgb(183, 183, 183),
    },
    LoaderTheme {
        name: "Phonk Neon",
        window_bg: Color32::from_rgb(14, 14, 14),
        card_bg: Color32::from_rgb(19, 19, 19),
        inner_bg: Color32::from_rgb(13, 13, 13),
        elevated_bg: Color32::from_rgb(27, 27, 27),
        border: Color32::from_rgb(52, 52, 52),
        primary: Color32::from_rgb(113, 113, 113),
        secondary: Color32::from_rgb(101, 101, 101),
        text: Color32::from_rgb(246, 246, 246),
        muted: Color32::from_rgb(155, 155, 155),
        positive: Color32::from_rgb(183, 183, 183),
    },
    LoaderTheme {
        name: "Crimson",
        window_bg: Color32::from_rgb(10, 10, 10),
        card_bg: Color32::from_rgb(18, 18, 18),
        inner_bg: Color32::from_rgb(12, 12, 12),
        elevated_bg: Color32::from_rgb(30, 30, 30),
        border: Color32::from_rgb(49, 49, 49),
        primary: Color32::from_rgb(129, 129, 129),
        secondary: Color32::from_rgb(74, 74, 74),
        text: Color32::from_rgb(235, 235, 235),
        muted: Color32::from_rgb(165, 165, 165),
        positive: Color32::from_rgb(183, 183, 183),
    },
    LoaderTheme {
        name: "Lavender",
        window_bg: Color32::from_rgb(19, 19, 19),
        card_bg: Color32::from_rgb(34, 34, 34),
        inner_bg: Color32::from_rgb(26, 26, 26),
        elevated_bg: Color32::from_rgb(51, 51, 51),
        border: Color32::from_rgb(76, 76, 76),
        primary: Color32::from_rgb(184, 184, 184),
        secondary: Color32::from_rgb(143, 143, 143),
        text: Color32::from_rgb(255, 255, 255),
        muted: Color32::from_rgb(189, 189, 189),
        positive: Color32::from_rgb(183, 183, 183),
    },
];

#[derive(Serialize, Deserialize, Clone, Default)]
struct LoaderConfig {
    language: String,
    theme: String,
    download_url: String,
    github_repo: String,
    installed_tag: String,
    #[serde(default)]
    selected_version: String,
    #[serde(default)]
    installed_tag_1_21_11: String,
    #[serde(default)]
    installed_tag_26_3: String,
    username: String,
    ram_mb: u32,
    curseforge_api_key: String,
}

impl LoaderConfig {
    fn version(&self) -> GameVersion {
        GameVersion::from_str_or_default(&self.selected_version)
    }

    fn tag_for(&self, ver: GameVersion) -> &str {
        match ver {
            GameVersion::V1_21_11 => &self.installed_tag_1_21_11,
            GameVersion::V26_3 => {
                if !self.installed_tag_26_3.is_empty() {
                    &self.installed_tag_26_3
                } else {
                    &self.installed_tag
                }
            }
        }
    }

    fn set_tag_for(&mut self, ver: GameVersion, tag: String) {
        match ver {
            GameVersion::V1_21_11 => self.installed_tag_1_21_11 = tag,
            GameVersion::V26_3 => {
                self.installed_tag_26_3 = tag.clone();
                self.installed_tag = tag;
            }
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum MainTab {
    Launch,
    Mods,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum ModsSubTab {
    Installed,
    Modrinth,
    CurseForge,
}

struct WorkerState {
    busy: bool,
    progress: f32,
    status: String,
    detail: String,
    mod_installed: bool,
    game_ready: bool,
    update_available: Option<String>,
    installed_tag: Option<(GameVersion, String)>,
    active_version: GameVersion,
}

#[derive(Default)]
struct CatalogState {
    loading: bool,
    installing_id: Option<String>,
    results: Vec<CatalogMod>,
    error: Option<String>,
    notice: Option<String>,
    loaded_once: bool,
}

struct CatalystLoaderApp {
    config: LoaderConfig,
    active_tab: MainTab,
    mods_subtab: ModsSubTab,
    source_input: String,
    show_source_editor: bool,
    mod_url_input: String,
    modrinth_query: String,
    curseforge_query: String,
    installed_mods: Vec<InstalledMod>,
    local_dev_jar: Option<PathBuf>,
    logo_texture: TextureHandle,
    state: Arc<Mutex<WorkerState>>,
    modrinth_state: Arc<Mutex<CatalogState>>,
    curseforge_state: Arc<Mutex<CatalogState>>,
}

impl CatalystLoaderApp {
    fn new(cc: &eframe::CreationContext<'_>) -> Self {
        setup_cyrillic_fonts(&cc.egui_ctx);
        cc.egui_ctx.set_zoom_factor(1.35);
        let mut config = load_config();
        if config.language.is_empty() {
            config.language = "RU".to_string();
        }
        if config.theme.is_empty() {
            config.theme = "Offline".to_string();
        }
        if config.username.trim().is_empty() {
            config.username = "OfflineUser".to_string();
        }
        if config.ram_mb == 0 {
            config.ram_mb = 4096;
        }

        let source_input = if !config.github_repo.trim().is_empty() {
            config.github_repo.clone()
        } else if !config.download_url.trim().is_empty() {
            config.download_url.clone()
        } else if !GITHUB_REPO.trim().is_empty() {
            GITHUB_REPO.to_string()
        } else {
            DEFAULT_DOWNLOAD_URL.to_string()
        };

        let is_ru = !config.language.eq_ignore_ascii_case("EN");
        let selected_ver = config.version();
        let active_tag = config.tag_for(selected_ver).to_string();
        let m_dir = mods_dir(selected_ver);
        let _ = fs::create_dir_all(&m_dir);
        let mod_installed = is_catalyst_mod_installed(&m_dir);
        let game_ready = is_game_files_ready(selected_ver);
        let local_dev_jar = find_local_dev_mod_jar(selected_ver.mc_version());
        let installed_mods = scan_installed_mods(&m_dir);

        let status = Self::compute_idle_status(
            is_ru,
            selected_ver.mc_version(),
            mod_installed,
            game_ready,
            &active_tag,
            None,
        );
        let progress = if mod_installed && game_ready { 1.0 } else { 0.0 };
        let detail = if mod_installed && game_ready {
            "100%".to_string()
        } else {
            String::new()
        };

        let logo_texture = cc.egui_ctx.load_texture(
            "catalyst_logo",
            ColorImage::from_rgba_unmultiplied([64, 64], ICON_RGBA),
            TextureOptions::LINEAR,
        );

        let app = Self {
            config: config.clone(),
            active_tab: MainTab::Launch,
            mods_subtab: ModsSubTab::Installed,
            source_input: source_input.clone(),
            show_source_editor: false,
            mod_url_input: String::new(),
            modrinth_query: String::new(),
            curseforge_query: String::new(),
            installed_mods,
            local_dev_jar,
            logo_texture,
            state: Arc::new(Mutex::new(WorkerState {
                busy: false,
                progress,
                status,
                detail,
                mod_installed,
                game_ready,
                update_available: None,
                installed_tag: None,
                active_version: selected_ver,
            })),
            modrinth_state: Arc::new(Mutex::new(CatalogState::default())),
            curseforge_state: Arc::new(Mutex::new(CatalogState::default())),
        };
        apply_egui_visuals(&cc.egui_ctx, app.current_theme());

        // Check GitHub Releases automatically on startup
        app.spawn_release_check(&cc.egui_ctx);

        app
    }

    fn spawn_release_check(&self, ctx: &egui::Context) {
        if let Some(repo) = parse_github_repo(&self.source_input) {
            let state_ref = Arc::clone(&self.state);
            let ctx_clone = ctx.clone();
            let ver = self.config.version();
            let current_tag = self.config.tag_for(ver).to_string();
            let is_ru = self.is_ru();
            thread::spawn(move || {
                if let Ok(rel) = fetch_latest_github_release(&repo, ver) {
                    if let Ok(mut st) = state_ref.lock() {
                        if st.active_version != ver || st.busy {
                            return;
                        }
                        let needs_update = !st.mod_installed || current_tag != rel.tag_name;
                        if needs_update && st.mod_installed {
                            st.update_available = Some(rel.tag_name.clone());
                            st.status = format!(
                                "{} {}",
                                tr(is_ru, "Доступно обновление:", "Update available:"),
                                rel.tag_name
                            );
                        } else if st.mod_installed && !rel.tag_name.is_empty() {
                            st.status = format!(
                                "{} ({})",
                                tr(is_ru, "Актуальная версия", "Up to date"),
                                rel.tag_name
                            );
                        }
                    }
                    ctx_clone.request_repaint();
                }
            });
        }
    }

    fn compute_idle_status(
        is_ru: bool,
        mc_ver: &str,
        mod_installed: bool,
        game_ready: bool,
        tag: &str,
        update_tag: Option<&str>,
    ) -> String {
        if let Some(upd) = update_tag {
            return format!("{} {}", tr(is_ru, "Доступно обновление:", "Update available:"), upd);
        }
        if mod_installed && game_ready {
            if !tag.is_empty() {
                return format!("{} ({tag})", tr(is_ru, "Готов к запуску", "Ready to launch"));
            }
            return format!(
                "{} {mc_ver}",
                tr(is_ru, "Готов к запуску • Minecraft + Fabric", "Ready to launch • Minecraft + Fabric")
            );
        }
        if mod_installed {
            return if is_ru {
                format!("Нажмите для загрузки файлов Minecraft {mc_ver} и запуска")
            } else {
                format!("Click below to download Minecraft {mc_ver} and launch")
            };
        }
        if is_ru {
            format!("Лоадер сам скачает Minecraft {mc_ver}, Fabric API и запустит игру")
        } else {
            format!("Auto-downloads Minecraft {mc_ver}, Fabric API and launches directly")
        }
    }

    fn current_theme(&self) -> LoaderTheme {
        THEMES
            .iter()
            .copied()
            .find(|t| t.name.eq_ignore_ascii_case(&self.config.theme))
            .unwrap_or(THEMES[0])
    }

    fn is_ru(&self) -> bool {
        !self.config.language.eq_ignore_ascii_case("EN")
    }

    fn save_source(&mut self) {
        let trimmed = self.source_input.trim().to_string();
        if let Some(repo) = parse_github_repo(&trimmed) {
            self.config.github_repo = repo;
            self.config.download_url.clear();
        } else {
            self.config.download_url = trimmed;
            self.config.github_repo.clear();
        }
        save_config(&self.config);
    }

    fn switch_game_version(&mut self, ver: GameVersion, ctx: &egui::Context) {
        if self.config.version() == ver {
            return;
        }
        {
            let mut st = self.state.lock().unwrap();
            if st.busy {
                return;
            }
            st.active_version = ver;
            st.update_available = None;
        }
        self.config.selected_version = ver.mc_version().to_string();
        save_config(&self.config);
        for cat in [&self.modrinth_state, &self.curseforge_state] {
            if let Ok(mut cs) = cat.lock() {
                cs.loaded_once = false;
                cs.results.clear();
                cs.error = None;
                cs.notice = None;
            }
        }
        self.refresh_mods_and_status();
        self.spawn_release_check(ctx);
    }

    fn refresh_mods_and_status(&mut self) {
        let ver = self.config.version();
        let m_dir = mods_dir(ver);
        let _ = fs::create_dir_all(&m_dir);
        self.installed_mods = scan_installed_mods(&m_dir);
        self.local_dev_jar = find_local_dev_mod_jar(ver.mc_version());
        let mod_installed = is_catalyst_mod_installed(&m_dir);
        let game_ready = is_game_files_ready(ver);
        let is_ru = self.is_ru();
        let tag = self.config.tag_for(ver).to_string();

        if let Ok(mut st) = self.state.lock() {
            st.active_version = ver;
            st.mod_installed = mod_installed;
            st.game_ready = game_ready;
            if !st.busy {
                st.progress = if mod_installed && game_ready { 1.0 } else { 0.0 };
                st.detail = if mod_installed && game_ready {
                    "100%".to_string()
                } else {
                    String::new()
                };
                st.status = Self::compute_idle_status(
                    is_ru,
                    ver.mc_version(),
                    mod_installed,
                    game_ready,
                    &tag,
                    st.update_available.as_deref(),
                );
            }
        }
    }

    fn start_launch_worker(&mut self, ctx: egui::Context) {
        self.save_source();
        let ver = self.config.version();
        let source = self.source_input.trim().to_string();
        let is_ru = self.is_ru();
        let installed_tag = self.config.tag_for(ver).to_string();
        let username = self.config.username.clone();
        let ram_mb = self.config.ram_mb;

        {
            let mut st = self.state.lock().unwrap();
            if st.busy {
                return;
            }
            st.active_version = ver;
            st.busy = true;
            st.progress = 0.02;
            st.detail = "2%".to_string();
            st.status = tr(is_ru, "Подготовка файлов...", "Preparing files...").to_string();
        }

        let state_ref = Arc::clone(&self.state);
        thread::spawn(move || {
            let progress_ref = Arc::clone(&state_ref);
            let ctx_prog = ctx.clone();
            let res = prepare_and_launch(
                ver,
                &source,
                &installed_tag,
                &username,
                ram_mb,
                is_ru,
                move |msg, prog| {
                    if let Ok(mut st) = progress_ref.lock() {
                        st.status = msg;
                        st.progress = prog;
                        st.detail = format!("{}%", (prog * 100.0).round() as i32);
                    }
                    ctx_prog.request_repaint();
                },
            );

            if let Ok(mut st) = state_ref.lock() {
                st.busy = false;
                st.mod_installed = is_catalyst_mod_installed(&mods_dir(ver));
                st.game_ready = is_game_files_ready(ver);
                match res {
                    Ok(new_tag) => {
                        st.update_available = None;
                        if let Some(tag) = new_tag {
                            st.installed_tag = Some((ver, tag));
                        }
                        st.progress = 1.0;
                        st.detail = "100%".to_string();
                        st.status = tr(
                            is_ru,
                            "Игра запущена с Offline!",
                            "Minecraft launched with Offline!",
                        )
                        .to_string();
                    }
                    Err(err) => {
                        st.progress = 0.0;
                        st.detail.clear();
                        st.status = format!("{}{}", tr(is_ru, "Ошибка: ", "Error: "), err);
                    }
                }
            }
            ctx.request_repaint();
        });
    }

    fn trigger_catalog_search(&self, source: ModSource, ctx: egui::Context) {
        let query = match source {
            ModSource::Modrinth => self.modrinth_query.clone(),
            ModSource::CurseForge => self.curseforge_query.clone(),
        };
        let target_state = match source {
            ModSource::Modrinth => Arc::clone(&self.modrinth_state),
            ModSource::CurseForge => Arc::clone(&self.curseforge_state),
        };
        let cf_key = self.config.curseforge_api_key.clone();
        let mc_ver = self.config.version().mc_version();

        {
            let mut cs = target_state.lock().unwrap();
            if cs.loading {
                return;
            }
            cs.loading = true;
            cs.error = None;
            cs.notice = None;
            cs.loaded_once = true;
        }

        thread::spawn(move || {
            let res = match source {
                ModSource::Modrinth => search_modrinth(&query, mc_ver, 24),
                ModSource::CurseForge => search_curseforge(&query, mc_ver, &cf_key, 24),
            };
            if let Ok(mut cs) = target_state.lock() {
                cs.loading = false;
                match res {
                    Ok(list) => cs.results = list,
                    Err(err) => {
                        cs.results.clear();
                        cs.error = Some(err);
                    }
                }
            }
            ctx.request_repaint();
        });
    }

    fn trigger_catalog_install(&self, item: CatalogMod, ctx: egui::Context) {
        let target_state = match item.source {
            ModSource::Modrinth => Arc::clone(&self.modrinth_state),
            ModSource::CurseForge => Arc::clone(&self.curseforge_state),
        };
        let cf_key = self.config.curseforge_api_key.clone();
        let is_ru = self.is_ru();
        {
            let mut cs = target_state.lock().unwrap();
            if cs.installing_id.is_some() {
                return;
            }
            cs.installing_id = Some(item.id.clone());
            cs.error = None;
            cs.notice = None;
        }

        let main_state = Arc::clone(&self.state);
        let ver = self.config.version();
        thread::spawn(move || {
            let dest_dir = mods_dir(ver);
            let res = match item.source {
                ModSource::Modrinth => {
                    let mut visited = HashSet::new();
                    install_modrinth_project(&item.id, ver.mc_version(), &dest_dir, &mut visited)
                }
                ModSource::CurseForge => install_curseforge_mod(&item.id, ver.mc_version(), &cf_key, &dest_dir),
            };
            if let Ok(mut cs) = target_state.lock() {
                cs.installing_id = None;
                match res {
                    Ok(fname) => {
                        cs.notice = Some(format!(
                            "{}: {}",
                            tr(is_ru, "Установлен", "Installed"),
                            fname
                        ));
                    }
                    Err(e) => {
                        cs.error = Some(e);
                    }
                }
            }
            if let Ok(mut ms) = main_state.lock() {
                ms.mod_installed = is_catalyst_mod_installed(&dest_dir);
            }
            ctx.request_repaint();
        });
    }

    fn trigger_url_mod_install(&mut self, ctx: egui::Context) {
        let raw = self.mod_url_input.trim().to_string();
        if raw.is_empty() {
            return;
        }
        self.mod_url_input.clear();
        let is_ru = self.is_ru();
        let state_ref = Arc::clone(&self.state);
        if let Ok(mut st) = state_ref.lock() {
            st.status = tr(is_ru, "Скачивание мода по ссылке...", "Downloading mod URL...").to_string();
        }
        let ver = self.config.version();
        thread::spawn(move || {
            let res = install_mod_from_url(&raw, &mods_dir(ver));
            if let Ok(mut st) = state_ref.lock() {
                match res {
                    Ok(name) => {
                        st.status = format!("{} {name}", tr(is_ru, "Мод добавлен:", "Added mod:"));
                    }
                    Err(e) => {
                        st.status = format!("{}{e}", tr(is_ru, "Ошибка: ", "Error: "));
                    }
                }
            }
            ctx.request_repaint();
        });
    }

    fn import_jars_batch(&mut self, paths: &[PathBuf]) {
        let dest = mods_dir(self.config.version());
        let is_ru = self.is_ru();
        let mut added = Vec::new();
        let mut last_err = None;
        for p in paths {
            match import_local_jar(p, &dest) {
                Ok(name) => added.push(name),
                Err(e) => last_err = Some(e),
            }
        }
        self.refresh_mods_and_status();
        if let Ok(mut st) = self.state.lock() {
            if !added.is_empty() {
                st.status = format!(
                    "{} {}",
                    tr(is_ru, "Добавлено в моды:", "Added to mods:"),
                    added.join(", ")
                );
            } else if let Some(err) = last_err {
                st.status = format!("{}{err}", tr(is_ru, "Ошибка: ", "Error: "));
            }
        }
    }
}

impl eframe::App for CatalystLoaderApp {
    fn clear_color(&self, _visuals: &egui::Visuals) -> [f32; 4] {
        [0.0, 0.0, 0.0, 0.0]
    }

    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        let theme = self.current_theme();
        let is_ru = self.is_ru();

        let dropped: Vec<PathBuf> = ctx.input(|i| {
            i.raw
                .dropped_files
                .iter()
                .filter_map(|f| f.path.clone())
                .collect()
        });
        let hovering_files = ctx.input(|i| !i.raw.hovered_files.is_empty());
        if !dropped.is_empty() {
            self.import_jars_batch(&dropped);
        }

        let active_ver = self.config.version();
        if let Ok(mut st) = self.state.lock() {
            if let Some((ver, tag)) = st.installed_tag.take() {
                if !tag.is_empty() && self.config.tag_for(ver) != tag {
                    self.config.set_tag_for(ver, tag);
                    save_config(&self.config);
                }
            }
        }

        // Refresh installed list automatically after background catalog/url install completes
        let need_refresh = {
            let m_done = self.modrinth_state.lock().unwrap().notice.is_some();
            let c_done = self.curseforge_state.lock().unwrap().notice.is_some();
            m_done || c_done
        };
        if need_refresh {
            self.installed_mods = scan_installed_mods(&mods_dir(active_ver));
        }

        let mut trigger_launch = false;
        let mut import_dev_jar_clicked = false;
        let mut open_file_picker = false;

        let panel_frame = egui::Frame::NONE
            .fill(theme.window_bg)
            .corner_radius(CornerRadius::same(16))
            .stroke(Stroke::new(
                1.1_f32,
                if hovering_files {
                    theme.primary
                } else {
                    Color32::from_rgba_unmultiplied(theme.border.r(), theme.border.g(), theme.border.b(), 150)
                },
            ));

        egui::CentralPanel::default().frame(panel_frame).show(ctx, |ui| {
            let full_rect = ui.max_rect();
            let painter = ui.painter().clone();

            // Top accent line
            let accent_bar = Rect::from_min_size(
                Pos2::new(full_rect.center().x - 160.0, full_rect.top()),
                Vec2::new(320.0, 3.0),
            );
            paint_horizontal_gradient(&painter, accent_bar, 2, theme.primary, theme.secondary);

            // Drag handle for header
            let header_rect = Rect::from_min_size(full_rect.min, Vec2::new((full_rect.width() - 172.0).max(80.0), 46.0));
            let drag_resp = ui.interact(header_rect, ui.id().with("drag_header"), Sense::drag());
            if drag_resp.drag_started() {
                ctx.send_viewport_cmd(ViewportCommand::StartDrag);
            }

            // Brand logo + wordmark + version badge
            let logo_rect = Rect::from_min_size(
                Pos2::new(full_rect.left() + 18.0, full_rect.top() + 13.0),
                Vec2::new(22.0, 22.0),
            );
            painter.image(
                self.logo_texture.id(),
                logo_rect,
                Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)),
                Color32::WHITE,
            );
            painter.text(
                Pos2::new(full_rect.left() + 45.0, full_rect.top() + 24.0),
                Align2::LEFT_CENTER,
                "OFFLINE",
                FontId::proportional(17.5),
                theme.primary,
            );
            let ver_rect = Rect::from_min_size(
                Pos2::new(full_rect.left() + 135.0, full_rect.top() + 15.0),
                Vec2::new(56.0, 18.0),
            );
            painter.rect_filled(ver_rect, 5, theme.elevated_bg);
            painter.rect_stroke(ver_rect, 5, Stroke::new(1.0_f32, theme.primary), StrokeKind::Inside);
            painter.text(
                ver_rect.center(),
                Align2::CENTER_CENTER,
                active_ver.mc_version(),
                FontId::proportional(10.0),
                theme.primary,
            );

            // Top Navigation Tabs: Launch | Mods (count)
            let nav_shell = Rect::from_min_size(
                Pos2::new(full_rect.left() + 198.0, full_rect.top() + 12.0),
                Vec2::new(178.0, 24.0),
            );
            painter.rect_filled(nav_shell, 6, theme.inner_bg);
            painter.rect_stroke(nav_shell, 6, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);

            let tab_launch_rect = Rect::from_min_size(
                Pos2::new(nav_shell.left() + 2.0, nav_shell.top() + 2.0),
                Vec2::new(80.0, 20.0),
            );
            let tab_mods_rect = Rect::from_min_size(
                Pos2::new(tab_launch_rect.right() + 2.0, nav_shell.top() + 2.0),
                Vec2::new(92.0, 20.0),
            );
            if draw_mini_pill(
                ui,
                tab_launch_rect,
                tr(is_ru, "Лаунчер", "Launcher"),
                self.active_tab == MainTab::Launch,
                theme,
                "nav_launch",
            ) {
                self.active_tab = MainTab::Launch;
            }
            let mods_label = format!(
                "{} ({})",
                tr(is_ru, "Моды", "Mods"),
                self.installed_mods.iter().filter(|m| m.enabled).count()
            );
            if draw_mini_pill(
                ui,
                tab_mods_rect,
                &mods_label,
                self.active_tab == MainTab::Mods,
                theme,
                "nav_mods",
            ) {
                self.active_tab = MainTab::Mods;
                self.installed_mods = scan_installed_mods(&mods_dir(active_ver));
            }

            // Header right controls: RU | EN | REPO | _ | X
            let close_rect = Rect::from_min_size(Pos2::new(full_rect.right() - 32.0, full_rect.top() + 14.0), Vec2::new(20.0, 20.0));
            let min_rect = Rect::from_min_size(Pos2::new(full_rect.right() - 56.0, full_rect.top() + 14.0), Vec2::new(20.0, 20.0));
            let url_rect = Rect::from_min_size(Pos2::new(full_rect.right() - 96.0, full_rect.top() + 14.0), Vec2::new(34.0, 20.0));
            let en_rect = Rect::from_min_size(Pos2::new(full_rect.right() - 130.0, full_rect.top() + 14.0), Vec2::new(26.0, 20.0));
            let ru_rect = Rect::from_min_size(Pos2::new(full_rect.right() - 157.0, full_rect.top() + 14.0), Vec2::new(26.0, 20.0));

            let lang_shell = Rect::from_min_max(
                Pos2::new(ru_rect.left() - 2.0, ru_rect.top() - 2.0),
                Pos2::new(en_rect.right() + 2.0, en_rect.bottom() + 2.0),
            );
            painter.rect_filled(lang_shell, 6, theme.inner_bg);
            painter.rect_stroke(lang_shell, 6, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);

            if draw_mini_pill(ui, ru_rect, "RU", is_ru, theme, "lang_ru") {
                self.config.language = "RU".to_string();
                save_config(&self.config);
                self.refresh_mods_and_status();
            }
            if draw_mini_pill(ui, en_rect, "EN", !is_ru, theme, "lang_en") {
                self.config.language = "EN".to_string();
                save_config(&self.config);
                self.refresh_mods_and_status();
            }
            if draw_header_btn(ui, url_rect, "REPO", self.show_source_editor, theme) {
                self.active_tab = MainTab::Launch;
                self.show_source_editor = !self.show_source_editor;
            }
            if draw_header_btn(ui, min_rect, "–", false, theme) {
                ctx.send_viewport_cmd(ViewportCommand::Minimized(true));
            }
            if draw_header_btn(ui, close_rect, "×", false, theme) {
                ctx.send_viewport_cmd(ViewportCommand::Close);
            }

            if hovering_files {
                let drop_banner = Rect::from_min_size(
                    Pos2::new(full_rect.left() + 20.0, full_rect.top() + 48.0),
                    Vec2::new(full_rect.width() - 40.0, 20.0),
                );
                painter.rect_filled(
                    drop_banner,
                    6,
                    Color32::from_rgba_unmultiplied(theme.primary.r(), theme.primary.g(), theme.primary.b(), 40),
                );
                painter.text(
                    drop_banner.center(),
                    Align2::CENTER_CENTER,
                    tr(is_ru, "Отпустите .jar файл, чтобы установить мод в Offline", "Drop .jar file to install into Offline mods"),
                    FontId::proportional(11.0),
                    theme.primary,
                );
            }

            match self.active_tab {
                MainTab::Launch => {
                    let card_h = if self.show_source_editor { 294.0 } else { 250.0 };
                    let card_rect = Rect::from_min_size(
                        Pos2::new(full_rect.left() + 20.0, full_rect.top() + 56.0),
                        Vec2::new(full_rect.width() - 40.0, card_h),
                    );
                    painter.rect_filled(card_rect, 12, theme.card_bg);
                    painter.rect_stroke(card_rect, 12, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);

                    let snapshot = self.state.lock().unwrap().clone_snapshot();

                    painter.text(
                        Pos2::new(card_rect.left() + 18.0, card_rect.top() + 22.0),
                        Align2::LEFT_CENTER,
                        tr(is_ru, "Offline Client • Автономный запуск", "Offline Client • Standalone Launch"),
                        FontId::proportional(15.5),
                        theme.text,
                    );
                    painter.text(
                        Pos2::new(card_rect.left() + 18.0, card_rect.top() + 42.0),
                        Align2::LEFT_CENTER,
                        format!(
                            "Fabric {} • Java {} • Minecraft {}",
                            active_ver.fabric_loader_version(),
                            active_ver.min_java_major(),
                            active_ver.mc_version()
                        ),
                        FontId::proportional(11.5),
                        theme.muted,
                    );

                    // Status badge
                    let badge_rect = Rect::from_min_size(
                        Pos2::new(card_rect.right() - 122.0, card_rect.top() + 16.0),
                        Vec2::new(104.0, 22.0),
                    );
                    let ver_shell = Rect::from_min_size(
                        Pos2::new(badge_rect.left() - 134.0, card_rect.top() + 14.0),
                        Vec2::new(124.0, 26.0),
                    );
                    painter.rect_filled(ver_shell, 6, theme.inner_bg);
                    painter.rect_stroke(ver_shell, 6, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);
                    let ver_121_rect = Rect::from_min_size(
                        Pos2::new(ver_shell.left() + 2.0, ver_shell.top() + 2.0),
                        Vec2::new(66.0, 22.0),
                    );
                    let ver_263_rect = Rect::from_min_size(
                        Pos2::new(ver_121_rect.right() + 2.0, ver_shell.top() + 2.0),
                        Vec2::new(52.0, 22.0),
                    );
                    if !snapshot.busy {
                        if draw_mini_pill(ui, ver_121_rect, "1.21.11", active_ver == GameVersion::V1_21_11, theme, "ver_1_21_11") {
                            self.switch_game_version(GameVersion::V1_21_11, ctx);
                        }
                        if draw_mini_pill(ui, ver_263_rect, "26.3", active_ver == GameVersion::V26_3, theme, "ver_26_3") {
                            self.switch_game_version(GameVersion::V26_3, ctx);
                        }
                    } else {
                        let _ = draw_mini_pill(ui, ver_121_rect, "1.21.11", active_ver == GameVersion::V1_21_11, theme, "ver_1_21_11_dis");
                        let _ = draw_mini_pill(ui, ver_263_rect, "26.3", active_ver == GameVersion::V26_3, theme, "ver_26_3_dis");
                    }
                    let badge_col = if snapshot.update_available.is_some() {
                        theme.secondary
                    } else if snapshot.mod_installed && snapshot.game_ready {
                        theme.positive
                    } else {
                        theme.primary
                    };
                    painter.rect_filled(
                        badge_rect,
                        6,
                        Color32::from_rgba_unmultiplied(badge_col.r(), badge_col.g(), badge_col.b(), 28),
                    );
                    painter.rect_stroke(badge_rect, 6, Stroke::new(1.0_f32, badge_col), StrokeKind::Inside);
                    let badge_label = if snapshot.update_available.is_some() {
                        tr(is_ru, "Обновление", "Update")
                    } else if snapshot.mod_installed && snapshot.game_ready {
                        tr(is_ru, "Готов", "Ready")
                    } else if snapshot.mod_installed {
                        tr(is_ru, "Нужна игра", "Needs Game")
                    } else {
                        tr(is_ru, "Автоустановка", "Auto Setup")
                    };
                    painter.text(badge_rect.center(), Align2::CENTER_CENTER, badge_label, FontId::proportional(11.0), badge_col);

                    // Nickname + RAM pills row
                    let nick_label_y = card_rect.top() + 68.0;
                    let lx = card_rect.left() + 18.0;
                    painter.text(Pos2::new(lx, nick_label_y), Align2::LEFT_CENTER, tr(is_ru, "Никнейм", "Username"), FontId::proportional(11.0), theme.muted);
                    painter.text(Pos2::new(lx + 236.0, nick_label_y), Align2::LEFT_CENTER, tr(is_ru, "Память (RAM)", "Memory (RAM)"), FontId::proportional(11.0), theme.muted);

                    let nick_box = Rect::from_min_size(Pos2::new(lx, nick_label_y + 11.0), Vec2::new(220.0, 26.0));
                    painter.rect_filled(nick_box, 6, theme.inner_bg);
                    painter.rect_stroke(nick_box, 6, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);
                    let nick_resp = ui.put(
                        nick_box.shrink2(Vec2::new(8.0, 4.0)),
                        egui::TextEdit::singleline(&mut self.config.username)
                            .frame(false)
                            .hint_text("Nickname")
                            .text_color(theme.text),
                    );
                    if nick_resp.changed() {
                        save_config(&self.config);
                    }

                    let ram_options: &[(u32, &str)] = &[(2048, "2 GB"), (4096, "4 GB"), (6144, "6 GB"), (8192, "8 GB")];
                    let mut rx = lx + 236.0;
                    for &(mb, label) in ram_options {
                        let r_rect = Rect::from_min_size(Pos2::new(rx, nick_label_y + 11.0), Vec2::new(72.0, 26.0));
                        let active = self.config.ram_mb == mb;
                        if draw_mini_pill(ui, r_rect, label, active, theme, &format!("ram_{mb}")) {
                            self.config.ram_mb = mb;
                            save_config(&self.config);
                        }
                        rx += 78.0;
                    }

                    // Progress bar & live download/launch status
                    let bar_x = lx;
                    let bar_y = card_rect.top() + 144.0;
                    let bar_w = card_rect.width() - 36.0;
                    painter.text(Pos2::new(bar_x, bar_y - 16.0), Align2::LEFT_CENTER, &snapshot.status, FontId::proportional(12.0), theme.text);
                    if !snapshot.detail.is_empty() {
                        painter.text(Pos2::new(bar_x + bar_w, bar_y - 16.0), Align2::RIGHT_CENTER, &snapshot.detail, FontId::proportional(12.0), theme.muted);
                    }
                    let track_rect = Rect::from_min_size(Pos2::new(bar_x, bar_y), Vec2::new(bar_w, 10.0));
                    painter.rect_filled(track_rect, 5, theme.inner_bg);
                    painter.rect_stroke(track_rect, 5, Stroke::new(0.8_f32, theme.border), StrokeKind::Inside);
                    let clamped = snapshot.progress.clamp(0.0, 1.0);
                    if clamped > 0.01 {
                        let fill_rect = Rect::from_min_size(track_rect.min, Vec2::new((bar_w * clamped).max(10.0), 10.0));
                        paint_horizontal_gradient(&painter, fill_rect, 5, theme.primary, theme.secondary);
                    }

                    // Local Catalyst JAR / Build detection row
                    let action_y = bar_y + 22.0;
                    if let Some(ref dev_jar) = self.local_dev_jar {
                        let fname = dev_jar.file_name().and_then(|n| n.to_str()).unwrap_or("catalyst.jar");
                        let btn_rect = Rect::from_min_size(Pos2::new(bar_x, action_y), Vec2::new(290.0, 24.0));
                        let resp = ui.interact(btn_rect, ui.id().with("btn_import_dev"), Sense::click());
                        painter.rect_filled(btn_rect, 6, if resp.hovered() { theme.elevated_bg } else { theme.inner_bg });
                        painter.rect_stroke(btn_rect, 6, Stroke::new(1.0_f32, theme.primary), StrokeKind::Inside);
                        let label = if snapshot.mod_installed {
                            format!("{}: {fname}", tr(is_ru, "Обновить из", "Update from"))
                        } else {
                            format!("{}: {fname}", tr(is_ru, "Подключить мод", "Install local mod"))
                        };
                        painter.text(btn_rect.center(), Align2::CENTER_CENTER, label, FontId::proportional(11.0), theme.text);
                        if resp.clicked() {
                            import_dev_jar_clicked = true;
                        }
                    } else {
                        let msg = if snapshot.mod_installed {
                            tr(is_ru, "Мод Offline активен • можно добавлять свои моды во вкладке «Моды»", "Offline mod active • add custom mods in the Mods tab")
                        } else {
                            tr(is_ru, "Укажите REPO сверху, перетащите .jar сюда или выберите файл", "Set REPO above, drop a .jar here, or pick a file")
                        };
                        painter.text(Pos2::new(bar_x, action_y + 12.0), Align2::LEFT_CENTER, msg, FontId::proportional(11.0), theme.muted);
                    }

                    let pick_rect = Rect::from_min_size(Pos2::new(bar_x + bar_w - 130.0, action_y), Vec2::new(130.0, 24.0));
                    let pick_resp = ui.interact(pick_rect, ui.id().with("btn_pick_launch"), Sense::click());
                    painter.rect_filled(pick_rect, 6, if pick_resp.hovered() { theme.elevated_bg } else { theme.inner_bg });
                    painter.rect_stroke(pick_rect, 6, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);
                    painter.text(pick_rect.center(), Align2::CENTER_CENTER, tr(is_ru, "+ Выбрать .jar", "+ Pick .jar"), FontId::proportional(11.0), theme.text);
                    if pick_resp.clicked() {
                        open_file_picker = true;
                    }

                    // Collapsible GitHub REPO / URL editor
                    if self.show_source_editor {
                        painter.text(
                            Pos2::new(bar_x, bar_y + 62.0),
                            Align2::LEFT_CENTER,
                            tr(is_ru, "GitHub репозиторий (owner/repo) или прямая ссылка (.jar/.zip):", "GitHub repo (owner/repo) or direct URL (.jar/.zip):"),
                            FontId::proportional(11.0),
                            theme.muted,
                        );
                        let input_rect = Rect::from_min_size(Pos2::new(bar_x, bar_y + 74.0), Vec2::new(bar_w, 26.0));
                        painter.rect_filled(input_rect, 6, theme.inner_bg);
                        painter.rect_stroke(input_rect, 6, Stroke::new(1.0_f32, theme.primary), StrokeKind::Inside);
                        let edit_resp = ui.put(
                            input_rect.shrink2(Vec2::new(8.0, 4.0)),
                            egui::TextEdit::singleline(&mut self.source_input)
                                .frame(false)
                                .hint_text("owner/repo or https://github.com/owner/repo")
                                .text_color(theme.text),
                        );
                        if edit_resp.changed() {
                            self.save_source();
                        }
                    }

                    // Theme switcher
                    let theme_y = card_rect.bottom() + 22.0;
                    painter.text(Pos2::new(full_rect.left() + 22.0, theme_y + 10.0), Align2::LEFT_CENTER, tr(is_ru, "Тема оформления:", "Theme:"), FontId::proportional(12.0), theme.muted);
                    let mut dot_x = full_rect.left() + 148.0;
                    for t in THEMES {
                        let dot_rect = Rect::from_min_size(Pos2::new(dot_x, theme_y), Vec2::new(20.0, 20.0));
                        let resp = ui.interact(dot_rect, ui.id().with(("theme_dot", t.name)), Sense::click());
                        if t.name.eq_ignore_ascii_case(&self.config.theme) || resp.hovered() {
                            let ring_col = if t.name.eq_ignore_ascii_case(&self.config.theme) { Color32::WHITE } else { theme.muted };
                            painter.circle_stroke(dot_rect.center(), 12.0, Stroke::new(1.4_f32, ring_col));
                        }
                        painter.circle_filled(dot_rect.center(), 9.0, t.primary);
                        painter.circle_filled(Pos2::new(dot_rect.center().x + 2.5, dot_rect.center().y + 2.5), 4.5, t.secondary);
                        if resp.clicked() {
                            self.config.theme = t.name.to_string();
                            save_config(&self.config);
                            apply_egui_visuals(ctx, *t);
                        }
                        dot_x += 30.0;
                    }
                    painter.text(Pos2::new(dot_x + 8.0, theme_y + 10.0), Align2::LEFT_CENTER, theme.name, FontId::proportional(12.0), theme.text);

                    // Bottom CTA Row
                    let btn_y = full_rect.bottom() - 56.0;
                    let game_btn_rect = Rect::from_min_size(Pos2::new(full_rect.left() + 20.0, btn_y), Vec2::new(112.0, 38.0));
                    let mods_btn_rect = Rect::from_min_size(Pos2::new(game_btn_rect.right() + 8.0, btn_y), Vec2::new(112.0, 38.0));
                    let launch_rect = Rect::from_min_size(
                        Pos2::new(mods_btn_rect.right() + 10.0, btn_y),
                        Vec2::new(full_rect.right() - 20.0 - (mods_btn_rect.right() + 10.0), 38.0),
                    );

                    if draw_secondary_btn(ui, game_btn_rect, tr(is_ru, "Папка игры", "Game Dir"), theme, "btn_game_dir") {
                        let d = catalyst_dir(active_ver);
                        let _ = fs::create_dir_all(&d);
                        let _ = Command::new("explorer.exe").arg(&d).spawn();
                    }
                    if draw_secondary_btn(ui, mods_btn_rect, tr(is_ru, "Папка модов", "Mods Dir"), theme, "btn_mods_dir") {
                        let d = mods_dir(active_ver);
                        let _ = fs::create_dir_all(&d);
                        let _ = Command::new("explorer.exe").arg(&d).spawn();
                    }

                    let launch_resp = ui.interact(launch_rect, ui.id().with("launch_btn"), Sense::click());
                    let (c1, c2) = if snapshot.busy {
                        (theme.elevated_bg, theme.card_bg)
                    } else {
                        (theme.primary, theme.secondary)
                    };
                    paint_horizontal_gradient(&painter, launch_rect, 9, c1, c2);
                    if launch_resp.hovered() && !snapshot.busy {
                        painter.rect_stroke(launch_rect, 9, Stroke::new(1.2_f32, Color32::from_rgba_unmultiplied(255, 255, 255, 140)), StrokeKind::Inside);
                    }
                    let cta_label = if snapshot.busy {
                        tr(is_ru, "ЗАГРУЗКА / ЗАПУСК...", "WORKING...")
                    } else if snapshot.update_available.is_some() {
                        tr(is_ru, "ОБНОВИТЬ И ЗАПУСТИТЬ", "UPDATE & LAUNCH")
                    } else if snapshot.game_ready {
                        tr(is_ru, "ЗАПУСТИТЬ MINECRAFT", "LAUNCH MINECRAFT")
                    } else {
                        tr(is_ru, "СКАЧАТЬ И ЗАПУСТИТЬ", "DOWNLOAD & LAUNCH")
                    };
                    painter.text(launch_rect.center(), Align2::CENTER_CENTER, cta_label, FontId::proportional(13.5), Color32::WHITE);
                    if launch_resp.clicked() && !snapshot.busy {
                        trigger_launch = true;
                    }
                }
                MainTab::Mods => {
                    self.render_mods_tab(ui, ctx, full_rect, theme, is_ru, &mut open_file_picker);
                }
            }
        });

        if import_dev_jar_clicked {
            if let Some(p) = self.local_dev_jar.clone() {
                self.import_jars_batch(&[p]);
            }
        }
        if open_file_picker {
            let picked = pick_jar_files_native();
            if !picked.is_empty() {
                self.import_jars_batch(&picked);
            }
        }
        if trigger_launch {
            self.start_launch_worker(ctx.clone());
        }
    }
}

impl CatalystLoaderApp {
    fn render_mods_tab(
        &mut self,
        ui: &mut egui::Ui,
        ctx: &egui::Context,
        full_rect: Rect,
        theme: LoaderTheme,
        is_ru: bool,
        open_file_picker: &mut bool,
    ) {
        let card_rect = Rect::from_min_max(
            Pos2::new(full_rect.left() + 20.0, full_rect.top() + 56.0),
            Pos2::new(full_rect.right() - 20.0, full_rect.bottom() - 18.0),
        );
        let painter = ui.painter().clone();
        painter.rect_filled(card_rect, 12, theme.card_bg);
        painter.rect_stroke(card_rect, 12, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);

        // Sub-tabs row: Installed | Modrinth | CurseForge  +  [+ .jar] [Folder]
        let sub_y = card_rect.top() + 12.0;
        let sub_x = card_rect.left() + 14.0;
        let st_installed = Rect::from_min_size(Pos2::new(sub_x, sub_y), Vec2::new(124.0, 24.0));
        let st_modrinth = Rect::from_min_size(Pos2::new(st_installed.right() + 6.0, sub_y), Vec2::new(92.0, 24.0));
        let st_curse = Rect::from_min_size(Pos2::new(st_modrinth.right() + 6.0, sub_y), Vec2::new(98.0, 24.0));

        let inst_label = format!("{} ({})", tr(is_ru, "Мои моды", "Installed"), self.installed_mods.len());
        if draw_mini_pill(ui, st_installed, &inst_label, self.mods_subtab == ModsSubTab::Installed, theme, "sub_inst") {
            self.mods_subtab = ModsSubTab::Installed;
            self.installed_mods = scan_installed_mods(&mods_dir(self.config.version()));
        }
        if draw_mini_pill(ui, st_modrinth, "Modrinth", self.mods_subtab == ModsSubTab::Modrinth, theme, "sub_mr") {
            self.mods_subtab = ModsSubTab::Modrinth;
            let loaded = self.modrinth_state.lock().unwrap().loaded_once;
            if !loaded {
                self.trigger_catalog_search(ModSource::Modrinth, ctx.clone());
            }
        }
        if draw_mini_pill(ui, st_curse, "CurseForge", self.mods_subtab == ModsSubTab::CurseForge, theme, "sub_cf") {
            self.mods_subtab = ModsSubTab::CurseForge;
            let has_key = !self.config.curseforge_api_key.trim().is_empty();
            let loaded = self.curseforge_state.lock().unwrap().loaded_once;
            if has_key && !loaded {
                self.trigger_catalog_search(ModSource::CurseForge, ctx.clone());
            }
        }

        let folder_btn = Rect::from_min_size(Pos2::new(card_rect.right() - 78.0, sub_y), Vec2::new(64.0, 24.0));
        let add_btn = Rect::from_min_size(Pos2::new(folder_btn.left() - 86.0, sub_y), Vec2::new(80.0, 24.0));
        if draw_secondary_btn(ui, add_btn, "+ .jar", theme, "mods_add_jar") {
            *open_file_picker = true;
        }
        if draw_secondary_btn(ui, folder_btn, tr(is_ru, "Папка", "Folder"), theme, "mods_open_dir") {
            let d = mods_dir(self.config.version());
            let _ = fs::create_dir_all(&d);
            let _ = Command::new("explorer.exe").arg(&d).spawn();
        }

        let content_rect = Rect::from_min_max(
            Pos2::new(card_rect.left() + 14.0, sub_y + 34.0),
            Pos2::new(card_rect.right() - 14.0, card_rect.bottom() - 12.0),
        );

        let mut ui_child = ui.new_child(egui::UiBuilder::new().max_rect(content_rect));

        match self.mods_subtab {
            ModsSubTab::Installed => {
                ui_child.horizontal(|row| {
                    let edit = row.add_sized(
                        [content_rect.width() - 96.0, 24.0],
                        egui::TextEdit::singleline(&mut self.mod_url_input)
                            .hint_text(tr(is_ru, "Прямая ссылка на .jar (Modrinth/CurseForge CDN/Google Drive)...", "Direct .jar URL (Modrinth/CDN/Google Drive)..."))
                            .text_color(theme.text),
                    );
                    let enter = edit.lost_focus() && row.input(|i| i.key_pressed(egui::Key::Enter));
                    let btn = row.add_sized([88.0, 24.0], egui::Button::new(tr(is_ru, "Скачать", "Download")));
                    if btn.clicked() || enter {
                        self.trigger_url_mod_install(ctx.clone());
                    }
                });
                ui_child.add_space(6.0);

                if self.installed_mods.is_empty() {
                    ui_child.centered_and_justified(|c| {
                        c.label(
                            egui::RichText::new(tr(
                                is_ru,
                                "Папка модов пуста. Перетащите .jar сюда или установите моды из Modrinth / CurseForge.",
                                "Mods folder is empty. Drop .jar files here or install from Modrinth / CurseForge.",
                            ))
                            .color(theme.muted)
                            .size(12.0),
                        );
                    });
                } else {
                    let mut toggled: Option<InstalledMod> = None;
                    let mut deleted: Option<InstalledMod> = None;
                    let mods_snapshot = self.installed_mods.clone();

                    ScrollArea::vertical().id_salt("installed_mods_scroll").show(&mut ui_child, |scroll| {
                        for m in &mods_snapshot {
                            egui::Frame::NONE
                                .fill(theme.inner_bg)
                                .corner_radius(CornerRadius::same(8))
                                .stroke(Stroke::new(1.0_f32, theme.border))
                                .inner_margin(egui::Margin::symmetric(10, 7))
                                .show(scroll, |row| {
                                    row.horizontal(|h| {
                                        h.vertical(|left| {
                                            left.set_max_width(content_rect.width() - 155.0);
                                            let title_col = if m.enabled { theme.text } else { theme.muted };
                                            left.label(egui::RichText::new(&m.display_name).color(title_col).size(13.0));
                                            let sub = format!(
                                                "{}  •  {:.2} MB",
                                                if m.version.is_empty() { &m.file_name } else { &m.version },
                                                m.size_bytes as f64 / 1_048_576.0
                                            );
                                            left.label(egui::RichText::new(sub).color(theme.muted).size(10.5));
                                        });
                                        h.with_layout(egui::Layout::right_to_left(egui::Align::Center), |right| {
                                            if !m.is_core && right.small_button("×").clicked() {
                                                deleted = Some(m.clone());
                                            }
                                            let toggle_label = if m.enabled {
                                                tr(is_ru, "Вкл", "On")
                                            } else {
                                                tr(is_ru, "Выкл", "Off")
                                            };
                                            let toggle_btn = egui::Button::new(
                                                egui::RichText::new(toggle_label)
                                                    .color(if m.enabled { theme.positive } else { theme.muted })
                                                    .size(11.5),
                                            );
                                            if right.add(toggle_btn).clicked() {
                                                toggled = Some(m.clone());
                                            }
                                            if m.is_core {
                                                right.label(egui::RichText::new("CORE").color(theme.primary).size(10.0));
                                            }
                                        });
                                    });
                                });
                            scroll.add_space(5.0);
                        }
                    });

                    if let Some(m) = toggled {
                        let _ = toggle_mod(&m);
                        self.refresh_mods_and_status();
                    }
                    if let Some(m) = deleted {
                        let _ = delete_mod(&m);
                        self.refresh_mods_and_status();
                    }
                }
            }
            ModsSubTab::Modrinth => {
                self.render_catalog_view(&mut ui_child, ctx, ModSource::Modrinth, content_rect.width(), theme, is_ru);
            }
            ModsSubTab::CurseForge => {
                ui_child.horizontal(|key_row| {
                    key_row.label(egui::RichText::new("API Key:").color(theme.muted).size(11.0));
                    let key_edit = key_row.add_sized(
                        [content_rect.width() - 255.0, 22.0],
                        egui::TextEdit::singleline(&mut self.config.curseforge_api_key)
                            .password(true)
                            .hint_text(tr(is_ru, "Ключ CurseForge API (x-api-key)...", "CurseForge API key (x-api-key)..."))
                            .text_color(theme.text),
                    );
                    if key_edit.changed() {
                        save_config(&self.config);
                    }
                    if key_row.small_button(tr(is_ru, "Получить ключ", "Get Key")).clicked() {
                        let _ = Command::new("cmd").args(["/c", "start", "", "https://console.curseforge.com/"]).spawn();
                    }
                    if key_row.small_button(tr(is_ru, "Открыть сайт", "Open Site")).clicked() {
                        let mc_ver = self.config.version().mc_version();
                        let cf_url = format!(
                            "https://www.curseforge.com/minecraft/search?gameVersion={mc_ver}&class=mc-mods&loader=fabric"
                        );
                        let _ = Command::new("cmd")
                            .args(["/c", "start", "", &cf_url])
                            .spawn();
                    }
                });
                ui_child.add_space(5.0);
                self.render_catalog_view(&mut ui_child, ctx, ModSource::CurseForge, content_rect.width(), theme, is_ru);
            }
        }
    }

    fn render_catalog_view(
        &mut self,
        ui: &mut egui::Ui,
        ctx: &egui::Context,
        source: ModSource,
        width: f32,
        theme: LoaderTheme,
        is_ru: bool,
    ) {
        let query_ref = match source {
            ModSource::Modrinth => &mut self.modrinth_query,
            ModSource::CurseForge => &mut self.curseforge_query,
        };
        let mut do_search = false;
        let mc_ver = self.config.version().mc_version();
        let cf_hint_ru = format!("Поиск на CurseForge (Fabric {mc_ver})...");
        let cf_hint_en = format!("Search CurseForge (Fabric {mc_ver})...");
        ui.horizontal(|row| {
            let hint = match source {
                ModSource::Modrinth => tr(is_ru, "Поиск на Modrinth (Sodium, Iris, Lithium...)", "Search Modrinth (Sodium, Iris, Lithium...)"),
                ModSource::CurseForge => tr(is_ru, &cf_hint_ru, &cf_hint_en),
            };
            let edit = row.add_sized(
                [width - 96.0, 24.0],
                egui::TextEdit::singleline(query_ref)
                    .hint_text(hint)
                    .text_color(theme.text),
            );
            if edit.lost_focus() && row.input(|i| i.key_pressed(egui::Key::Enter)) {
                do_search = true;
            }
            if row.add_sized([88.0, 24.0], egui::Button::new(tr(is_ru, "Найти", "Search"))).clicked() {
                do_search = true;
            }
        });
        if do_search {
            self.trigger_catalog_search(source, ctx.clone());
        }
        ui.add_space(6.0);

        let state_arc = match source {
            ModSource::Modrinth => Arc::clone(&self.modrinth_state),
            ModSource::CurseForge => Arc::clone(&self.curseforge_state),
        };
        let (loading, installing_id, results, error, notice) = {
            let cs = state_arc.lock().unwrap();
            (
                cs.loading,
                cs.installing_id.clone(),
                cs.results.clone(),
                cs.error.clone(),
                cs.notice.clone(),
            )
        };

        if let Some(msg) = notice {
            ui.label(egui::RichText::new(msg).color(theme.positive).size(11.5));
            ui.add_space(3.0);
        }
        if let Some(err) = error {
            let pretty = if err == "CURSEFORGE_KEY_REQUIRED" {
                tr(
                    is_ru,
                    "Вставьте бесплатный ключ API выше для поиска прямо здесь, либо откройте сайт и перетащите скачанный .jar сюда.",
                    "Paste a CurseForge API key above to search in-app, or download from CurseForge and drop the .jar here.",
                )
                .to_string()
            } else {
                err
            };
            ui.label(egui::RichText::new(pretty).color(theme.secondary).size(11.5));
            ui.add_space(3.0);
        }

        if loading {
            ui.label(egui::RichText::new(tr(is_ru, "Загрузка каталога...", "Searching...")).color(theme.muted).size(12.0));
            return;
        }

        let mut to_install: Option<CatalogMod> = None;
        ScrollArea::vertical().id_salt(("cat_scroll", source as u8)).show(ui, |scroll| {
            for item in &results {
                egui::Frame::NONE
                    .fill(theme.inner_bg)
                    .corner_radius(CornerRadius::same(8))
                    .stroke(Stroke::new(1.0_f32, theme.border))
                    .inner_margin(egui::Margin::symmetric(10, 7))
                    .show(scroll, |row| {
                        row.horizontal(|h| {
                            h.vertical(|left| {
                                left.set_max_width(width - 135.0);
                                let header = if item.author.is_empty() {
                                    format!("{}  •  {}", item.title, format_downloads(item.downloads))
                                } else {
                                    format!("{}  •  {}  •  {}", item.title, item.author, format_downloads(item.downloads))
                                };
                                left.label(egui::RichText::new(header).color(theme.text).size(12.5));
                                let desc: String = item.description.chars().take(105).collect();
                                left.label(egui::RichText::new(desc).color(theme.muted).size(10.5));
                            });
                            h.with_layout(egui::Layout::right_to_left(egui::Align::Center), |right| {
                                let is_busy = installing_id.as_deref() == Some(item.id.as_str());
                                let btn_text = if is_busy {
                                    "..."
                                } else {
                                    tr(is_ru, "Установить", "Install")
                                };
                                if right
                                    .add_enabled(installing_id.is_none(), egui::Button::new(btn_text))
                                    .clicked()
                                {
                                    to_install = Some(item.clone());
                                }
                                if right.small_button("URL").clicked() {
                                    let _ = Command::new("cmd").args(["/c", "start", "", &item.web_url]).spawn();
                                }
                            });
                        });
                    });
                scroll.add_space(5.0);
            }
        });

        if let Some(item) = to_install {
            self.trigger_catalog_install(item, ctx.clone());
        }
    }
}

fn format_downloads(n: u64) -> String {
    if n >= 1_000_000 {
        format!("{:.1}M", n as f64 / 1_000_000.0)
    } else if n >= 1_000 {
        format!("{:.1}K", n as f64 / 1_000.0)
    } else {
        n.to_string()
    }
}

trait WorkerSnapshotExt {
    fn clone_snapshot(&self) -> WorkerSnapshot;
}

struct WorkerSnapshot {
    busy: bool,
    progress: f32,
    status: String,
    detail: String,
    mod_installed: bool,
    game_ready: bool,
    update_available: Option<String>,
}

impl WorkerSnapshotExt for WorkerState {
    fn clone_snapshot(&self) -> WorkerSnapshot {
        WorkerSnapshot {
            busy: self.busy,
            progress: self.progress,
            status: self.status.clone(),
            detail: self.detail.clone(),
            mod_installed: self.mod_installed,
            game_ready: self.game_ready,
            update_available: self.update_available.clone(),
        }
    }
}

fn draw_mini_pill(ui: &egui::Ui, rect: Rect, label: &str, active: bool, theme: LoaderTheme, id_salt: &str) -> bool {
    let resp = ui.interact(rect, ui.id().with(("mini_pill", id_salt)), Sense::click());
    let painter = ui.painter();
    if active {
        paint_horizontal_gradient(painter, rect, 4, theme.primary, theme.secondary);
    } else if resp.hovered() {
        painter.rect_filled(rect, 4, theme.elevated_bg);
    }
    painter.text(
        rect.center(),
        Align2::CENTER_CENTER,
        label,
        FontId::proportional(10.5),
        if active { Color32::WHITE } else { theme.muted },
    );
    resp.clicked()
}

fn draw_secondary_btn(ui: &egui::Ui, rect: Rect, label: &str, theme: LoaderTheme, id_salt: &str) -> bool {
    let resp = ui.interact(rect, ui.id().with(("sec_btn", id_salt)), Sense::click());
    let painter = ui.painter();
    painter.rect_filled(
        rect,
        8,
        if resp.hovered() { theme.elevated_bg } else { theme.card_bg },
    );
    painter.rect_stroke(rect, 8, Stroke::new(1.0_f32, theme.border), StrokeKind::Inside);
    painter.text(
        rect.center(),
        Align2::CENTER_CENTER,
        label,
        FontId::proportional(11.5),
        theme.text,
    );
    resp.clicked()
}

fn draw_header_btn(ui: &egui::Ui, rect: Rect, label: &str, active: bool, theme: LoaderTheme) -> bool {
    let resp = ui.interact(rect, ui.id().with(("hdr_btn", label)), Sense::click());
    let painter = ui.painter();
    let fill = if active {
        Color32::from_rgba_unmultiplied(theme.primary.r(), theme.primary.g(), theme.primary.b(), 65)
    } else if resp.hovered() {
        theme.elevated_bg
    } else {
        theme.inner_bg
    };
    let border = if active { theme.primary } else { theme.border };
    painter.rect_filled(rect, 5, fill);
    painter.rect_stroke(rect, 5, Stroke::new(1.0_f32, border), StrokeKind::Inside);
    painter.text(
        rect.center(),
        Align2::CENTER_CENTER,
        label,
        FontId::proportional(if label == "REPO" { 9.0 } else { 13.5 }),
        if active || resp.hovered() { theme.text } else { theme.muted },
    );
    resp.clicked()
}

fn paint_horizontal_gradient(painter: &egui::Painter, rect: Rect, rounding: u8, left: Color32, right: Color32) {
    let steps = 20usize;
    let slice_w = rect.width() / steps as f32;
    for i in 0..steps {
        let t = i as f32 / (steps - 1) as f32;
        let col = lerp_color(left, right, t);
        let x0 = rect.left() + i as f32 * slice_w;
        let x1 = if i + 1 == steps { rect.right() } else { x0 + slice_w + 0.6 };
        let r = CornerRadius {
            nw: if i == 0 { rounding } else { 0 },
            sw: if i == 0 { rounding } else { 0 },
            ne: if i + 1 == steps { rounding } else { 0 },
            se: if i + 1 == steps { rounding } else { 0 },
        };
        painter.rect_filled(Rect::from_min_max(Pos2::new(x0, rect.top()), Pos2::new(x1, rect.bottom())), r, col);
    }
}

fn lerp_color(a: Color32, b: Color32, t: f32) -> Color32 {
    let inv = 1.0 - t;
    Color32::from_rgba_unmultiplied(
        (a.r() as f32 * inv + b.r() as f32 * t).round() as u8,
        (a.g() as f32 * inv + b.g() as f32 * t).round() as u8,
        (a.b() as f32 * inv + b.b() as f32 * t).round() as u8,
        (a.a() as f32 * inv + b.a() as f32 * t).round() as u8,
    )
}

fn apply_egui_visuals(ctx: &egui::Context, theme: LoaderTheme) {
    let mut visuals = egui::Visuals::dark();
    visuals.override_text_color = Some(theme.text);
    visuals.selection.bg_fill = theme.primary;
    visuals.widgets.inactive.bg_fill = theme.inner_bg;
    visuals.widgets.inactive.bg_stroke = Stroke::new(1.0_f32, theme.border);
    visuals.widgets.hovered.bg_fill = theme.elevated_bg;
    ctx.set_visuals(visuals);
}

fn setup_cyrillic_fonts(ctx: &egui::Context) {
    let mut fonts = FontDefinitions::default();
    let candidates = [r"C:\Windows\Fonts\segoeui.ttf", r"C:\Windows\Fonts\arial.ttf"];
    for path in &candidates {
        if let Ok(bytes) = fs::read(path) {
            fonts
                .font_data
                .insert("win_ui".to_owned(), Arc::new(FontData::from_owned(bytes)));
            if let Some(family) = fonts.families.get_mut(&FontFamily::Proportional) {
                family.insert(0, "win_ui".to_owned());
            }
            if let Some(family) = fonts.families.get_mut(&FontFamily::Monospace) {
                family.insert(0, "win_ui".to_owned());
            }
            break;
        }
    }
    ctx.set_fonts(fonts);
}

fn tr<'a>(is_ru: bool, ru: &'a str, en: &'a str) -> &'a str {
    if is_ru { ru } else { en }
}

fn config_path() -> PathBuf {
    minecraft::appdata_dir().join("CatalystLoader").join("config.json")
}

fn load_config() -> LoaderConfig {
    let p = config_path();
    fs::read_to_string(p)
        .ok()
        .and_then(|s| serde_json::from_str::<LoaderConfig>(&s).ok())
        .unwrap_or_default()
}

fn save_config(cfg: &LoaderConfig) {
    let p = config_path();
    if let Some(parent) = p.parent() {
        let _ = fs::create_dir_all(parent);
    }
    if let Ok(json) = serde_json::to_string_pretty(cfg) {
        let _ = fs::write(p, json);
    }
}
