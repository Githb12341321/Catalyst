#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod minecraft;
mod mods;
mod ui;

use eframe::egui::{
    self, Align2, CornerRadius, IconData, Pos2, Rect, ScrollArea, Stroke, TextureHandle, Vec2,
};
use minecraft::{
    fetch_latest_github_release, is_game_files_ready, mods_dir, parse_github_repo, prepare_and_launch,
};
use mods::{
    delete_mod, find_local_dev_mod_jar, import_local_jar, install_curseforge_mod,
    install_mod_from_url, install_modrinth_project, is_catalyst_mod_installed,
    pick_jar_files_native, scan_installed_mods, search_curseforge, search_modrinth, toggle_mod,
    CatalogMod, InstalledMod, ModSource,
};
use serde::{Deserialize, Serialize};
use std::collections::HashSet;
use std::fs;
use std::path::PathBuf;
use std::process::Command;
use std::sync::{Arc, Mutex};
use std::thread;
use ui::{apply_egui_visuals, setup_cyrillic_fonts, tonal_at, tonal_button, LoaderTheme, THEMES};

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
            .with_inner_size([960.0, 700.0])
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

#[derive(Serialize, Deserialize, Clone, Default)]
struct LoaderConfig {
    language: String,
    theme: String,
    download_url: String,
    github_repo: String,
    installed_tag: String,
    username: String,
    ram_mb: u32,
    curseforge_api_key: String,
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
    installed_tag: String,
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
        let m_dir = mods_dir();
        let _ = fs::create_dir_all(&m_dir);
        let mod_installed = is_catalyst_mod_installed(&m_dir);
        let game_ready = is_game_files_ready();
        let local_dev_jar = find_local_dev_mod_jar();
        let installed_mods = scan_installed_mods(&m_dir);

        let status = Self::compute_idle_status(
            is_ru,
            mod_installed,
            game_ready,
            &config.installed_tag,
            None,
        );
        let progress = if mod_installed && game_ready { 1.0 } else { 0.0 };
        let detail = if mod_installed && game_ready {
            "100%".to_string()
        } else {
            String::new()
        };

        let logo_texture = ui::load_logo(&cc.egui_ctx, ICON_RGBA);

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
                installed_tag: config.installed_tag.clone(),
            })),
            modrinth_state: Arc::new(Mutex::new(CatalogState::default())),
            curseforge_state: Arc::new(Mutex::new(CatalogState::default())),
        };
        apply_egui_visuals(&cc.egui_ctx, app.current_theme());

        // Check GitHub Releases automatically on startup
        if let Some(repo) = parse_github_repo(&source_input) {
            let state_ref = Arc::clone(&app.state);
            let ctx_clone = cc.egui_ctx.clone();
            let current_tag = app.config.installed_tag.clone();
            thread::spawn(move || {
                if let Ok(rel) = fetch_latest_github_release(&repo) {
                    if let Ok(mut st) = state_ref.lock() {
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

        app
    }

    fn compute_idle_status(
        is_ru: bool,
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
            return tr(
                is_ru,
                "Готов к запуску • Minecraft + Fabric 1.21.11",
                "Ready to launch • Minecraft + Fabric 1.21.11",
            )
            .to_string();
        }
        if mod_installed {
            return tr(
                is_ru,
                "Нажмите для загрузки файлов Minecraft 1.21.11 и запуска",
                "Click below to download Minecraft 1.21.11 and launch",
            )
            .to_string();
        }
        tr(
            is_ru,
            "Лоадер сам скачает Minecraft 1.21.11, Fabric API и запустит игру",
            "Auto-downloads Minecraft 1.21.11, Fabric API and launches directly",
        )
        .to_string()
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

    fn refresh_mods_and_status(&mut self) {
        let m_dir = mods_dir();
        self.installed_mods = scan_installed_mods(&m_dir);
        self.local_dev_jar = find_local_dev_mod_jar();
        let mod_installed = is_catalyst_mod_installed(&m_dir);
        let game_ready = is_game_files_ready();
        let is_ru = self.is_ru();
        let tag = self.config.installed_tag.clone();

        if let Ok(mut st) = self.state.lock() {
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
        let source = self.source_input.trim().to_string();
        let is_ru = self.is_ru();
        let installed_tag = self.config.installed_tag.clone();
        let username = self.config.username.clone();
        let ram_mb = self.config.ram_mb;

        {
            let mut st = self.state.lock().unwrap();
            if st.busy {
                return;
            }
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
                st.mod_installed = is_catalyst_mod_installed(&mods_dir());
                st.game_ready = is_game_files_ready();
                match res {
                    Ok(new_tag) => {
                        st.update_available = None;
                        if let Some(tag) = new_tag {
                            st.installed_tag = tag;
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
                ModSource::Modrinth => search_modrinth(&query, 24),
                ModSource::CurseForge => search_curseforge(&query, &cf_key, 24),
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
        thread::spawn(move || {
            let dest_dir = mods_dir();
            let res = match item.source {
                ModSource::Modrinth => {
                    let mut visited = HashSet::new();
                    install_modrinth_project(&item.id, &dest_dir, &mut visited)
                }
                ModSource::CurseForge => install_curseforge_mod(&item.id, &cf_key, &dest_dir),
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
        thread::spawn(move || {
            let res = install_mod_from_url(&raw, &mods_dir());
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
        let dest = mods_dir();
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

        if let Ok(st) = self.state.lock() {
            if !st.installed_tag.is_empty() && st.installed_tag != self.config.installed_tag {
                self.config.installed_tag = st.installed_tag.clone();
                save_config(&self.config);
            }
        }

        // Refresh installed list automatically after background catalog/url install completes
        let need_refresh = {
            let m_done = self.modrinth_state.lock().unwrap().notice.is_some();
            let c_done = self.curseforge_state.lock().unwrap().notice.is_some();
            m_done || c_done
        };
        if need_refresh {
            self.installed_mods = scan_installed_mods(&mods_dir());
        }

        let mut trigger_launch = false;
        let mut import_dev_jar_clicked = false;
        let mut open_file_picker = false;

        self.render_window(
            ctx,
            theme,
            is_ru,
            hovering_files,
            &mut trigger_launch,
            &mut import_dev_jar_clicked,
            &mut open_file_picker,
        );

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
        let painter = ui.painter().clone();
        painter.rect_filled(full_rect, 24, theme.card_bg);
        painter.text(
            full_rect.min + Vec2::new(20.0, 14.0),
            Align2::LEFT_TOP,
            tr(is_ru, "Моды", "Mods"),
            ui::emphasized(32.0),
            theme.text,
        );

        let sub_y = full_rect.top() + 67.0;
        let sub_x = full_rect.left() + 20.0;
        let st_installed = Rect::from_min_size(Pos2::new(sub_x, sub_y), Vec2::new(140.0, 48.0));
        let st_modrinth = Rect::from_min_size(
            Pos2::new(st_installed.right() + 2.0, sub_y),
            Vec2::new(104.0, 48.0),
        );
        let st_curse = Rect::from_min_size(
            Pos2::new(st_modrinth.right() + 2.0, sub_y),
            Vec2::new(112.0, 48.0),
        );

        let inst_label = format!(
            "{} · {}",
            tr(is_ru, "Мои моды", "Installed"),
            self.installed_mods.len()
        );
        if tonal_at(
            ui,
            st_installed,
            &inst_label,
            self.mods_subtab == ModsSubTab::Installed,
            theme,
        )
        .clicked()
        {
            self.mods_subtab = ModsSubTab::Installed;
            self.installed_mods = scan_installed_mods(&mods_dir());
        }
        if tonal_at(
            ui,
            st_modrinth,
            "Modrinth",
            self.mods_subtab == ModsSubTab::Modrinth,
            theme,
        )
        .clicked()
        {
            self.mods_subtab = ModsSubTab::Modrinth;
            let loaded = self.modrinth_state.lock().unwrap().loaded_once;
            if !loaded {
                self.trigger_catalog_search(ModSource::Modrinth, ctx.clone());
            }
        }
        if tonal_at(
            ui,
            st_curse,
            "CurseForge",
            self.mods_subtab == ModsSubTab::CurseForge,
            theme,
        )
        .clicked()
        {
            self.mods_subtab = ModsSubTab::CurseForge;
            let has_key = !self.config.curseforge_api_key.trim().is_empty();
            let loaded = self.curseforge_state.lock().unwrap().loaded_once;
            if has_key && !loaded {
                self.trigger_catalog_search(ModSource::CurseForge, ctx.clone());
            }
        }

        let folder_btn = Rect::from_min_size(
            Pos2::new(full_rect.right() - 112.0, sub_y),
            Vec2::new(92.0, 48.0),
        );
        let add_btn = Rect::from_min_size(
            Pos2::new(folder_btn.left() - 94.0, sub_y),
            Vec2::new(86.0, 48.0),
        );
        if tonal_at(ui, add_btn, "+ .jar", false, theme).clicked() {
            *open_file_picker = true;
        }
        if tonal_at(ui, folder_btn, tr(is_ru, "Папка", "Folder"), false, theme).clicked() {
            ui::open_folder(mods_dir());
        }

        let content_rect = Rect::from_min_max(
            Pos2::new(full_rect.left() + 20.0, sub_y + 62.0),
            full_rect.right_bottom() - Vec2::splat(20.0),
        );
        let mut ui_child = ui.new_child(egui::UiBuilder::new().max_rect(content_rect));
        ui_child.set_clip_rect(content_rect);
        match self.mods_subtab {
            ModsSubTab::Installed => {
                ui_child.horizontal(|row| {
                    let edit = row.add_sized(
                        [content_rect.width() - 126.0, 48.0],
                        ui::text_field(&mut self.mod_url_input)
                            .hint_text(tr(
                                is_ru,
                                "Прямая ссылка на .jar (Modrinth/CurseForge CDN/Google Drive)...",
                                "Direct .jar URL (Modrinth/CDN/Google Drive)...",
                            ))
                            .text_color(theme.text),
                    );
                    let enter = edit.lost_focus() && row.input(|i| i.key_pressed(egui::Key::Enter));
                    let btn = row.add_sized(
                        [118.0, 48.0],
                        tonal_button(tr(is_ru, "Скачать", "Download"), false, theme),
                    );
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

                    ScrollArea::vertical()
                        .id_salt("installed_mods_scroll")
                        .show(&mut ui_child, |scroll| {
                            for m in &mods_snapshot {
                                egui::Frame::NONE
                                    .fill(theme.inner_bg)
                                    .corner_radius(CornerRadius::same(16))
                                    .stroke(Stroke::new(1.0_f32, theme.border))
                                    .inner_margin(egui::Margin::symmetric(14, 8))
                                    .show(scroll, |row| {
                                        row.horizontal(|h| {
                                            h.vertical(|left| {
                                                left.set_max_width(content_rect.width() - 230.0);
                                                let title_col = if m.enabled {
                                                    theme.text
                                                } else {
                                                    theme.muted
                                                };
                                                left.label(
                                                    egui::RichText::new(&m.display_name)
                                                        .color(title_col)
                                                        .size(13.0),
                                                );
                                                let sub = format!(
                                                    "{}  •  {:.2} MB",
                                                    if m.version.is_empty() {
                                                        &m.file_name
                                                    } else {
                                                        &m.version
                                                    },
                                                    m.size_bytes as f64 / 1_048_576.0
                                                );
                                                left.label(
                                                    egui::RichText::new(sub)
                                                        .color(theme.muted)
                                                        .size(10.5),
                                                );
                                            });
                                            h.with_layout(
                                                egui::Layout::right_to_left(egui::Align::Center),
                                                |right| {
                                                    if !m.is_core
                                                        && right
                                                            .add_sized(
                                                                [48.0, 48.0],
                                                                tonal_button("×", false, theme),
                                                            )
                                                            .on_hover_text(tr(
                                                                is_ru,
                                                                "Удалить мод",
                                                                "Delete mod",
                                                            ))
                                                            .clicked()
                                                    {
                                                        deleted = Some(m.clone());
                                                    }
                                                    let toggle_label = if m.enabled {
                                                        tr(is_ru, "Вкл", "On")
                                                    } else {
                                                        tr(is_ru, "Выкл", "Off")
                                                    };
                                                    if right
                                                        .add_sized(
                                                            [64.0, 48.0],
                                                            tonal_button(
                                                                toggle_label,
                                                                m.enabled,
                                                                theme,
                                                            ),
                                                        )
                                                        .clicked()
                                                    {
                                                        toggled = Some(m.clone());
                                                    }
                                                    if m.is_core {
                                                        right.label(
                                                            egui::RichText::new("CORE")
                                                                .color(theme.primary)
                                                                .size(10.0),
                                                        );
                                                    }
                                                },
                                            );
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
                self.render_catalog_view(
                    &mut ui_child,
                    ctx,
                    ModSource::Modrinth,
                    content_rect.width(),
                    theme,
                    is_ru,
                );
            }
            ModsSubTab::CurseForge => {
                ui_child.horizontal(|key_row| {
                    key_row.label(egui::RichText::new(tr(is_ru, "Ключ API", "API key")).color(theme.muted).size(12.0));
                    let key_edit = key_row.add_sized(
                        [key_row.available_width() - 244.0, 48.0],
                        ui::text_field(&mut self.config.curseforge_api_key)
                            .password(true)
                            .hint_text(tr(is_ru, "Ключ CurseForge API (x-api-key)...", "CurseForge API key (x-api-key)..."))
                            .text_color(theme.text),
                    );
                    if key_edit.changed() {
                        save_config(&self.config);
                    }
                    if key_row.add_sized([132.0, 48.0], tonal_button(tr(is_ru, "Получить ключ", "Get key"), false, theme)).clicked() {
                        let _ = Command::new("cmd").args(["/c", "start", "", "https://console.curseforge.com/"]).spawn();
                    }
                    if key_row.add_sized([96.0, 48.0], tonal_button(tr(is_ru, "Сайт", "Website"), false, theme)).clicked() {
                        let _ = Command::new("cmd")
                            .args(["/c", "start", "", "https://www.curseforge.com/minecraft/search?gameVersion=1.21.11&class=mc-mods&loader=fabric"])
                            .spawn();
                    }
                });
                ui_child.add_space(5.0);
                self.render_catalog_view(
                    &mut ui_child,
                    ctx,
                    ModSource::CurseForge,
                    content_rect.width(),
                    theme,
                    is_ru,
                );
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
        ui.horizontal(|row| {
            let hint = match source {
                ModSource::Modrinth => tr(
                    is_ru,
                    "Поиск на Modrinth (Sodium, Iris, Lithium...)",
                    "Search Modrinth (Sodium, Iris, Lithium...)",
                ),
                ModSource::CurseForge => tr(
                    is_ru,
                    "Поиск на CurseForge (Fabric 1.21.11)...",
                    "Search CurseForge (Fabric 1.21.11)...",
                ),
            };
            let edit = row.add_sized(
                [width - 126.0, 48.0],
                ui::text_field(query_ref)
                    .hint_text(hint)
                    .text_color(theme.text),
            );
            if edit.lost_focus() && row.input(|i| i.key_pressed(egui::Key::Enter)) {
                do_search = true;
            }
            if row
                .add_sized(
                    [118.0, 48.0],
                    tonal_button(tr(is_ru, "Найти", "Search"), false, theme),
                )
                .clicked()
            {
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
            ui.label(
                egui::RichText::new(pretty)
                    .color(theme.secondary)
                    .size(11.5),
            );
            ui.add_space(3.0);
        }

        if loading {
            ui.horizontal(|row| {
                let (indicator, _) =
                    row.allocate_exact_size(Vec2::splat(48.0), egui::Sense::hover());
                ui::loading_indicator(row, indicator.center(), theme.elevated_bg, theme.primary);
                row.label(
                    egui::RichText::new(tr(is_ru, "Загрузка каталога…", "Searching…"))
                        .color(theme.muted),
                );
            });
            return;
        }

        let mut to_install: Option<CatalogMod> = None;
        ScrollArea::vertical()
            .id_salt(("cat_scroll", source as u8))
            .show(ui, |scroll| {
                for item in &results {
                    egui::Frame::NONE
                        .fill(theme.inner_bg)
                        .corner_radius(CornerRadius::same(16))
                        .stroke(Stroke::new(1.0_f32, theme.border))
                        .inner_margin(egui::Margin::symmetric(14, 8))
                        .show(scroll, |row| {
                            row.horizontal(|h| {
                                h.vertical(|left| {
                                    left.set_max_width(width - 228.0);
                                    let header = if item.author.is_empty() {
                                        format!(
                                            "{}  •  {}",
                                            item.title,
                                            format_downloads(item.downloads)
                                        )
                                    } else {
                                        format!(
                                            "{}  •  {}  •  {}",
                                            item.title,
                                            item.author,
                                            format_downloads(item.downloads)
                                        )
                                    };
                                    left.label(
                                        egui::RichText::new(header).color(theme.text).size(12.5),
                                    );
                                    let desc: String = item.description.chars().take(105).collect();
                                    left.label(
                                        egui::RichText::new(desc).color(theme.muted).size(10.5),
                                    );
                                });
                                h.with_layout(
                                    egui::Layout::right_to_left(egui::Align::Center),
                                    |right| {
                                        let is_busy =
                                            installing_id.as_deref() == Some(item.id.as_str());
                                        let btn_text = if is_busy {
                                            "..."
                                        } else {
                                            tr(is_ru, "Установить", "Install")
                                        };
                                        if right
                                            .add_enabled_ui(installing_id.is_none(), |action| {
                                                action.add_sized(
                                                    [114.0, 48.0],
                                                    tonal_button(btn_text, false, theme),
                                                )
                                            })
                                            .inner
                                            .clicked()
                                        {
                                            to_install = Some(item.clone());
                                        }
                                        if right
                                            .add_sized(
                                                [48.0, 48.0],
                                                tonal_button("URL", false, theme),
                                            )
                                            .on_hover_text(tr(
                                                is_ru,
                                                "Открыть страницу мода",
                                                "Open mod page",
                                            ))
                                            .clicked()
                                        {
                                            let _ = Command::new("cmd")
                                                .args(["/c", "start", "", &item.web_url])
                                                .spawn();
                                        }
                                    },
                                );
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
