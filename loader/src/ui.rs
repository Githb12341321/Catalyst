use crate::minecraft::{catalyst_dir, mods_dir, FABRIC_LOADER_VERSION};
use crate::mods::{scan_installed_mods, MC_VERSION};
use crate::{save_config, tr, CatalystLoaderApp, MainTab, WorkerSnapshot, WorkerSnapshotExt};
use eframe::egui::{
    self, pos2, vec2, Align, Align2, Button, Color32, ColorImage, CornerRadius, FontData,
    FontDefinitions, FontFamily, FontId, Frame, Layout, Margin, Mesh, Pos2, Rect, RichText,
    ScrollArea, Sense, Stroke, TextEdit, TextureHandle, TextureOptions, Ui, ViewportCommand,
};
use std::{fs, process::Command, sync::Arc};

const EDGE: f32 = 20.0;
const GAP: f32 = 12.0;
const TARGET: f32 = 48.0;
const PRIMARY_HEIGHT: f32 = 56.0;
const CARD_RADIUS: u8 = 24;
const FULL_RADIUS: u8 = 28;
const DISPLAY: f32 = 57.0;
const HEADLINE: f32 = 24.0;
const TITLE: f32 = 16.0;
const BODY: f32 = 14.0;
const LABEL: f32 = 12.0;

#[derive(Clone, Copy)]
pub(super) struct LoaderTheme {
    pub name: &'static str,
    pub window_bg: Color32,
    pub card_bg: Color32,
    pub inner_bg: Color32,
    pub elevated_bg: Color32,
    pub border: Color32,
    pub primary: Color32,
    pub secondary: Color32,
    pub text: Color32,
    pub muted: Color32,
    pub positive: Color32,
    hero: Color32,
    on_hero: Color32,
    on_primary: Color32,
    tonic: Color32,
    on_tonic: Color32,
    error: Color32,
}

const fn rgb(hex: u32) -> Color32 {
    Color32::from_rgb((hex >> 16) as u8, (hex >> 8) as u8, hex as u8)
}

const OFFLINE: LoaderTheme = LoaderTheme {
    name: "Offline",
    window_bg: rgb(0x15121A),
    card_bg: rgb(0x231F2B),
    inner_bg: rgb(0x191620),
    elevated_bg: rgb(0x30293D),
    border: rgb(0x53495F),
    primary: rgb(0xDCC4FF),
    secondary: rgb(0xF5BDDA),
    text: rgb(0xF5EDF9),
    muted: rgb(0xC8BCD3),
    positive: rgb(0xBCE7B4),
    hero: rgb(0xE2CCFA),
    on_hero: rgb(0x241439),
    on_primary: rgb(0x34204E),
    tonic: rgb(0x4B3B63),
    on_tonic: rgb(0xF1E2FF),
    error: rgb(0xFFB4AB),
};

pub(super) const THEMES: &[LoaderTheme] = &[
    OFFLINE,
    LoaderTheme {
        name: "Obsidian",
        window_bg: rgb(0x11151B),
        card_bg: rgb(0x1C232D),
        inner_bg: rgb(0x151B23),
        elevated_bg: rgb(0x283342),
        border: rgb(0x49586D),
        primary: rgb(0xC2D8F7),
        secondary: rgb(0xA9E0E2),
        hero: rgb(0xCCDEF7),
        on_hero: rgb(0x14283E),
        on_primary: rgb(0x18334E),
        tonic: rgb(0x354A65),
        on_tonic: rgb(0xE0EDFF),
        ..OFFLINE
    },
    LoaderTheme {
        name: "Phonk Neon",
        window_bg: rgb(0x15170D),
        card_bg: rgb(0x22271A),
        inner_bg: rgb(0x191D11),
        elevated_bg: rgb(0x303924),
        border: rgb(0x505B3E),
        primary: rgb(0xD1EE97),
        secondary: rgb(0x9DE2C5),
        hero: rgb(0xD6ECA7),
        on_hero: rgb(0x202C12),
        on_primary: rgb(0x293811),
        tonic: rgb(0x3D4A28),
        on_tonic: rgb(0xE2F8B7),
        ..OFFLINE
    },
    LoaderTheme {
        name: "Crimson",
        window_bg: rgb(0x1A1115),
        card_bg: rgb(0x2B1D24),
        inner_bg: rgb(0x21161B),
        elevated_bg: rgb(0x3B2630),
        border: rgb(0x62444F),
        primary: rgb(0xFFB3CA),
        secondary: rgb(0xFFD19E),
        hero: rgb(0xF8BFD0),
        on_hero: rgb(0x3E1729),
        on_primary: rgb(0x4E1A30),
        tonic: rgb(0x593244),
        on_tonic: rgb(0xFFDCE7),
        ..OFFLINE
    },
    LoaderTheme {
        name: "Lavender",
        window_bg: rgb(0x121323),
        card_bg: rgb(0x222339),
        inner_bg: rgb(0x181A2E),
        elevated_bg: rgb(0x2E3050),
        border: rgb(0x4D4F75),
        primary: rgb(0xC4C7FF),
        secondary: rgb(0xF3BADF),
        hero: rgb(0xD0D0FF),
        on_hero: rgb(0x24264C),
        on_primary: rgb(0x24275B),
        tonic: rgb(0x3D4071),
        on_tonic: rgb(0xE7E6FF),
        ..OFFLINE
    },
];

impl CatalystLoaderApp {
    pub(super) fn render_window(
        &mut self,
        ctx: &egui::Context,
        theme: LoaderTheme,
        is_ru: bool,
        hovering_files: bool,
        launch: &mut bool,
        import_local: &mut bool,
        pick_file: &mut bool,
    ) {
        let frame = Frame::NONE
            .fill(theme.window_bg)
            .corner_radius(22)
            .stroke(Stroke::new(
                1.0_f32,
                if hovering_files {
                    theme.primary
                } else {
                    theme.border
                },
            ));

        egui::CentralPanel::default().frame(frame).show(ctx, |ui| {
            let screen = ui.max_rect();
            let source_opened = self.render_titlebar(ui, screen, theme, is_ru);

            let layout = Rect::from_min_max(
                screen.left_top() + vec2(EDGE, 78.0),
                screen.right_bottom() - vec2(EDGE, EDGE),
            );
            let rail = Rect::from_min_size(layout.min, vec2(158.0, layout.height()));
            self.render_navigation(ui, rail, theme, is_ru);

            let content = Rect::from_min_max(pos2(rail.right() + 16.0, rail.top()), layout.max);
            let mut view = ui.new_child(egui::UiBuilder::new().max_rect(content));
            view.set_clip_rect(content);
            match self.active_tab {
                MainTab::Launch => {
                    ScrollArea::vertical()
                        .id_salt("launch_scroll")
                        .auto_shrink([false, false])
                        .show(&mut view, |page| {
                            let snapshot = self.state.lock().unwrap().clone_snapshot();
                            if hovering_files {
                                panel(theme.tonic).show(page, |banner| {
                                    banner.label(
                                        RichText::new(tr(
                                            is_ru,
                                            "Отпустите файл .jar, чтобы добавить мод",
                                            "Drop the .jar to add a mod",
                                        ))
                                        .color(theme.on_tonic),
                                    );
                                });
                                page.add_space(GAP);
                            }
                            *launch = self.render_hero(page, theme, is_ru, &snapshot);
                            page.add_space(GAP);
                            self.render_profile(page, theme, is_ru);
                            page.add_space(GAP);
                            self.render_status(
                                page,
                                theme,
                                is_ru,
                                &snapshot,
                                import_local,
                                pick_file,
                            );
                            if self.show_source_editor {
                                page.add_space(GAP);
                                self.render_source(page, theme, is_ru, source_opened);
                            }
                        });
                }
                MainTab::Mods => {
                    self.render_mods_tab(&mut view, ctx, content, theme, is_ru, pick_file)
                }
            }
        });
    }

    fn render_titlebar(
        &mut self,
        ui: &mut Ui,
        screen: Rect,
        theme: LoaderTheme,
        is_ru: bool,
    ) -> bool {
        let top = screen.top() + 11.0;
        let right = screen.right() - EDGE;
        let rect_at =
            |x: f32, width| Rect::from_min_size(pos2(right - x, top), vec2(width, TARGET));
        let close = rect_at(48.0, TARGET);
        let minimize = rect_at(98.0, TARGET);
        let en = rect_at(164.0, TARGET);
        let ru = rect_at(214.0, TARGET);
        let source = rect_at(330.0, 110.0);
        let drag = Rect::from_min_max(screen.min, pos2(source.left() - GAP, top + TARGET));
        if ui
            .interact(drag, ui.id().with("window_drag"), Sense::drag())
            .drag_started()
        {
            ui.ctx().send_viewport_cmd(ViewportCommand::StartDrag);
        }

        let logo = Rect::from_min_size(pos2(screen.left() + EDGE, top + 5.0), vec2(38.0, 38.0));
        ui.painter().rect_filled(logo, 12, theme.tonic);
        ui.painter().image(
            self.logo_texture.id(),
            logo.shrink(5.0),
            Rect::from_min_max(Pos2::ZERO, pos2(1.0, 1.0)),
            Color32::WHITE,
        );
        ui.painter().text(
            pos2(logo.right() + 12.0, logo.center().y),
            Align2::LEFT_CENTER,
            "Offline",
            emphasized(22.0),
            theme.text,
        );

        let source_clicked = tonal_at(
            ui,
            source,
            tr(is_ru, "Источник", "Source"),
            self.show_source_editor,
            theme,
        )
        .clicked();
        if source_clicked {
            self.active_tab = MainTab::Launch;
            self.show_source_editor = !self.show_source_editor;
        }
        let change_ru = tonal_at(ui, ru, "RU", is_ru, theme).clicked();
        let change_en = tonal_at(ui, en, "EN", !is_ru, theme).clicked();
        if change_ru || change_en {
            self.config.language = if change_ru { "RU" } else { "EN" }.to_owned();
            save_config(&self.config);
            self.refresh_mods_and_status();
        }
        if tonal_at(ui, minimize, "−", false, theme)
            .on_hover_text(tr(is_ru, "Свернуть", "Minimize"))
            .clicked()
        {
            ui.ctx().send_viewport_cmd(ViewportCommand::Minimized(true));
        }
        if tonal_at(ui, close, "×", false, theme)
            .on_hover_text(tr(is_ru, "Закрыть", "Close"))
            .clicked()
        {
            ui.ctx().send_viewport_cmd(ViewportCommand::Close);
        }
        source_clicked && self.show_source_editor
    }

    fn render_navigation(&mut self, ui: &mut Ui, rail: Rect, theme: LoaderTheme, is_ru: bool) {
        ui.painter().rect_filled(rail, CARD_RADIUS, theme.card_bg);
        let item = |y| {
            Rect::from_min_size(
                pos2(rail.left() + 9.0, y),
                vec2(rail.width() - 18.0, TARGET),
            )
        };
        let home = item(rail.top() + 12.0);
        let mods = item(home.bottom() + 4.0);
        if tonal_at(
            ui,
            home,
            tr(is_ru, "Запуск", "Play"),
            self.active_tab == MainTab::Launch,
            theme,
        )
        .clicked()
        {
            self.active_tab = MainTab::Launch;
        }
        let mods_label = format!(
            "{} · {}",
            tr(is_ru, "Моды", "Mods"),
            self.installed_mods.iter().filter(|m| m.enabled).count()
        );
        if tonal_at(
            ui,
            mods,
            &mods_label,
            self.active_tab == MainTab::Mods,
            theme,
        )
        .clicked()
        {
            self.active_tab = MainTab::Mods;
            self.installed_mods = scan_installed_mods(&mods_dir());
        }

        let folder_game = item(rail.bottom() - 242.0);
        let folder_mods = folder_game.translate(vec2(0.0, TARGET + 2.0));
        if tonal_at(
            ui,
            folder_game,
            tr(is_ru, "Папка игры", "Game folder"),
            false,
            theme,
        )
        .clicked()
        {
            open_folder(catalyst_dir());
        }
        if tonal_at(
            ui,
            folder_mods,
            tr(is_ru, "Папка модов", "Mods folder"),
            false,
            theme,
        )
        .clicked()
        {
            open_folder(mods_dir());
        }
        let theme_box = Rect::from_min_size(
            pos2(rail.left() + 15.0, rail.bottom() - 125.0),
            vec2(rail.width() - 30.0, 112.0),
        );
        ui.scope_builder(egui::UiBuilder::new().max_rect(theme_box), |swatches| {
            swatches.separator();
            swatches.add_space(9.0);
            swatches.label(
                RichText::new(tr(is_ru, "Оформление", "Appearance"))
                    .color(theme.muted)
                    .size(LABEL),
            );
            swatches.add_space(3.0);
            egui::ComboBox::from_id_salt("loader_theme")
                .width(112.0)
                .selected_text(theme.name)
                .show_ui(swatches, |list| {
                    for &option in THEMES {
                        let label = RichText::new(option.name).color(option.primary).size(BODY);
                        if list
                            .selectable_label(option.name == theme.name, label)
                            .clicked()
                        {
                            self.config.theme = option.name.to_owned();
                            save_config(&self.config);
                            apply_egui_visuals(list.ctx(), option);
                        }
                    }
                });
        });
    }

    fn render_hero(
        &self,
        ui: &mut Ui,
        theme: LoaderTheme,
        is_ru: bool,
        state: &WorkerSnapshot,
    ) -> bool {
        let (hero, _) = ui.allocate_exact_size(vec2(ui.available_width(), 240.0), Sense::hover());
        let painter = ui.painter().with_clip_rect(hero);
        painter.rect_filled(
            hero,
            CornerRadius {
                nw: 30,
                ne: 46,
                sw: 14,
                se: 30,
            },
            theme.hero,
        );

        let center = pos2(hero.right() - 132.0, hero.center().y);
        paint_emblem(
            &painter,
            center,
            99.0,
            0.13,
            blend(theme.hero, theme.on_hero, 0.14),
            -0.16,
        );
        paint_emblem(&painter, center, 76.0, 0.13, theme.on_hero, 0.12);
        let logo = Rect::from_center_size(center, vec2(78.0, 78.0));
        painter.image(
            self.logo_texture.id(),
            logo,
            Rect::from_min_max(Pos2::ZERO, pos2(1.0, 1.0)),
            theme.hero,
        );

        let title_at = hero.min + vec2(28.0, 22.0);
        painter.text(
            title_at,
            Align2::LEFT_TOP,
            "Minecraft",
            emphasized(DISPLAY),
            theme.on_hero,
        );
        painter.text(
            title_at + vec2(2.0, 77.0),
            Align2::LEFT_TOP,
            format!("{MC_VERSION} · Fabric {FABRIC_LOADER_VERSION} · Java 21"),
            FontId::proportional(BODY),
            theme.on_hero,
        );

        let cta_label = if state.busy {
            tr(is_ru, "Подготовка игры…", "Preparing game…")
        } else if state.update_available.is_some() {
            tr(is_ru, "Обновить и запустить", "Update and launch")
        } else if state.mod_installed && state.game_ready {
            tr(is_ru, "Запустить Minecraft", "Launch Minecraft")
        } else {
            tr(is_ru, "Скачать и запустить", "Download and launch")
        };
        let area = Rect::from_min_size(
            pos2(title_at.x, hero.bottom() - 80.0),
            vec2(270.0, PRIMARY_HEIGHT),
        );
        ui.scope(|ui| {
            if state.busy {
                let center = area.left_center() + vec2(24.0, 0.0);
                loading_indicator(ui, center, theme.on_hero, theme.hero);
                ui.disable();
            }
            let label = RichText::new(cta_label)
                .font(emphasized(TITLE))
                .color(theme.hero);
            let rect = if state.busy {
                Rect::from_min_max(area.min + vec2(TARGET, 0.0), area.max)
            } else {
                area
            };
            ui.put(
                rect,
                Button::new(label)
                    .fill(theme.on_hero)
                    .corner_radius(FULL_RADIUS),
            )
            .clicked()
        })
        .inner
    }

    fn render_profile(&mut self, ui: &mut Ui, theme: LoaderTheme, is_ru: bool) {
        panel(theme.card_bg).show(ui, |card| {
            card.set_min_width(card.available_width());
            card.label(
                RichText::new(tr(is_ru, "Профиль запуска", "Launch profile"))
                    .font(emphasized(HEADLINE)),
            );
            card.add_space(5.0);
            card.horizontal_top(|row| {
                row.spacing_mut().item_spacing.x = 14.0;
                let nick_width = (row.available_width() - 310.0).min(310.0);
                row.vertical(|nick| {
                    nick.label(
                        RichText::new(tr(is_ru, "Никнейм", "Username"))
                            .size(LABEL)
                            .color(theme.muted),
                    );
                    if nick
                        .add_sized(
                            [nick_width, TARGET],
                            text_field(&mut self.config.username).hint_text(tr(
                                is_ru,
                                "Введите никнейм",
                                "Enter a username",
                            )),
                        )
                        .changed()
                    {
                        save_config(&self.config);
                    }
                });
                row.vertical(|ram| {
                    ram.label(
                        RichText::new(tr(is_ru, "Оперативная память", "Memory"))
                            .size(LABEL)
                            .color(theme.muted),
                    );
                    ram.horizontal(|group| {
                        group.spacing_mut().item_spacing.x = 2.0;
                        for (index, mb) in [2048, 4096, 6144, 8192].into_iter().enumerate() {
                            let label = format!("{} {}", mb / 1024, tr(is_ru, "ГБ", "GB"));
                            let outer = if index == 0 { 24 } else { 6 };
                            let end = if index == 3 { 24 } else { 6 };
                            let radius = CornerRadius {
                                nw: outer,
                                sw: outer,
                                ne: end,
                                se: end,
                            };
                            let selected = self.config.ram_mb == mb;
                            let (fill, text) = if selected {
                                (theme.primary, theme.on_primary)
                            } else {
                                (theme.elevated_bg, theme.text)
                            };
                            if group
                                .add_sized(
                                    [64.0, TARGET],
                                    Button::new(
                                        RichText::new(label).font(emphasized(BODY)).color(text),
                                    )
                                    .fill(fill)
                                    .corner_radius(radius)
                                    .selected(selected),
                                )
                                .clicked()
                            {
                                self.config.ram_mb = mb;
                                save_config(&self.config);
                            }
                        }
                    });
                });
            });
        });
    }

    fn render_status(
        &mut self,
        ui: &mut Ui,
        theme: LoaderTheme,
        is_ru: bool,
        state: &WorkerSnapshot,
        import_local: &mut bool,
        pick_file: &mut bool,
    ) {
        panel(theme.card_bg).show(ui, |card| {
            card.set_min_width(card.available_width());
            card.horizontal(|row| {
                row.label(RichText::new(tr(is_ru, "Состояние", "Status")).font(emphasized(TITLE)));
                row.with_layout(Layout::right_to_left(Align::Center), |right| {
                    let (message, color) = if state.busy {
                        (state.detail.as_str(), theme.primary)
                    } else if state.update_available.is_some() {
                        (
                            tr(is_ru, "Есть обновление", "Update available"),
                            theme.secondary,
                        )
                    } else if state.mod_installed && state.game_ready {
                        (tr(is_ru, "Файлы готовы", "Files ready"), theme.positive)
                    } else {
                        (
                            tr(is_ru, "Требуется установка", "Setup required"),
                            theme.muted,
                        )
                    };
                    right.label(RichText::new(message).font(emphasized(LABEL)).color(color));
                });
            });
            let error = state.status.starts_with("Ошибка:") || state.status.starts_with("Error:");
            card.add(
                egui::Label::new(
                    RichText::new(&state.status)
                        .color(if error { theme.error } else { theme.muted })
                        .size(BODY),
                )
                .wrap(),
            );
            if state.busy {
                card.add_space(5.0);
                let value = card.ctx().animate_value_with_time(
                    card.id().with("progress"),
                    state.progress.clamp(0.0, 1.0),
                    0.20,
                );
                let (track, _) =
                    card.allocate_exact_size(vec2(card.available_width(), 8.0), Sense::hover());
                card.painter().rect_filled(track, 4, theme.elevated_bg);
                let end = (track.width() * value).max(0.0);
                if end > 0.0 {
                    card.painter().rect_filled(
                        Rect::from_min_size(track.min, vec2(end, track.height())),
                        4,
                        theme.primary,
                    );
                }
            }
            card.add_space(5.0);
            card.horizontal(|actions| {
                if actions
                    .add_sized(
                        [148.0, TARGET],
                        tonal_button(tr(is_ru, "Выбрать .jar", "Choose .jar"), false, theme),
                    )
                    .clicked()
                {
                    *pick_file = true;
                }
                if let Some(path) = &self.local_dev_jar {
                    let label = if state.mod_installed {
                        tr(is_ru, "Обновить из сборки", "Update from build")
                    } else {
                        tr(is_ru, "Подключить сборку", "Install local build")
                    };
                    if actions
                        .add_sized([176.0, TARGET], tonal_button(label, false, theme))
                        .on_hover_text(path.display().to_string())
                        .clicked()
                    {
                        *import_local = true;
                    }
                }
            });
        });
    }

    fn render_source(&mut self, ui: &mut Ui, theme: LoaderTheme, is_ru: bool, opened: bool) {
        let response = panel(theme.card_bg).show(ui, |card| {
            card.set_min_width(card.available_width());
            card.label(
                RichText::new(tr(is_ru, "Источник клиента", "Client source"))
                    .font(emphasized(TITLE)),
            );
            card.label(
                RichText::new(tr(
                    is_ru,
                    "Репозиторий GitHub или ссылка на .jar / .zip",
                    "GitHub repository or a .jar / .zip URL",
                ))
                .color(theme.muted),
            );
            if card
                .add_sized(
                    [card.available_width(), TARGET],
                    text_field(&mut self.source_input).hint_text("owner/repo"),
                )
                .changed()
            {
                self.save_source();
            }
        });
        if opened {
            response.response.scroll_to_me(Some(Align::BOTTOM));
        }
    }
}

pub(super) fn panel(fill: Color32) -> Frame {
    Frame::NONE
        .fill(fill)
        .corner_radius(CARD_RADIUS)
        .inner_margin(Margin::symmetric(20, 13))
}

pub(super) fn text_field(value: &mut String) -> TextEdit<'_> {
    TextEdit::singleline(value)
        .margin(Margin::symmetric(12, 4))
        .vertical_align(Align::Center)
}

pub(super) fn load_logo(ctx: &egui::Context, rgba: &[u8]) -> TextureHandle {
    // The existing icon has an opaque black matte. Use its brightness as a mask for the UI.
    let pixels = rgba
        .chunks_exact(4)
        .map(|pixel| {
            let brightness = u16::from(pixel[0].max(pixel[1]).max(pixel[2]));
            let alpha = (brightness * u16::from(pixel[3]) + 127) / 255;
            Color32::from_white_alpha(alpha as u8)
        })
        .collect();
    ctx.load_texture(
        "catalyst_logo",
        ColorImage {
            size: [64, 64],
            pixels,
        },
        TextureOptions::LINEAR,
    )
}

pub(super) fn open_folder(path: std::path::PathBuf) {
    let _ = fs::create_dir_all(&path);
    let _ = Command::new("explorer.exe").arg(path).spawn();
}

pub(super) fn tonal_at(
    ui: &mut Ui,
    rect: Rect,
    label: &str,
    selected: bool,
    theme: LoaderTheme,
) -> egui::Response {
    ui.put(rect, tonal_button(label, selected, theme))
}

pub(super) fn tonal_button(label: &str, selected: bool, theme: LoaderTheme) -> Button<'static> {
    let (fill, text) = if selected {
        (theme.tonic, theme.on_tonic)
    } else {
        (theme.elevated_bg, theme.text)
    };
    Button::new(
        RichText::new(label.to_owned())
            .font(emphasized(BODY))
            .color(text),
    )
    .fill(fill)
    .corner_radius(24)
    .selected(selected)
}

pub(super) fn emphasized(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name("emphasis".into()))
}

fn blend(a: Color32, b: Color32, ratio: f32) -> Color32 {
    let mix = |x: u8, y: u8| egui::lerp(x as f32..=y as f32, ratio).round() as u8;
    Color32::from_rgb(mix(a.r(), b.r()), mix(a.g(), b.g()), mix(a.b(), b.b()))
}

fn paint_emblem(
    painter: &egui::Painter,
    center: Pos2,
    radius: f32,
    lobes: f32,
    color: Color32,
    rotation: f32,
) {
    const SEGMENTS: u32 = 96;
    let mut mesh = Mesh::default();
    mesh.colored_vertex(center, color);
    for step in 0..SEGMENTS {
        let angle = std::f32::consts::TAU * step as f32 / SEGMENTS as f32;
        let r = radius * (1.0 + lobes * (angle * 8.0).cos()) / (1.0 + lobes);
        mesh.colored_vertex(
            center + vec2((angle + rotation).cos(), (angle + rotation).sin()) * r,
            color,
        );
        mesh.add_triangle(0, step + 1, (step + 1) % SEGMENTS + 1);
    }
    painter.add(egui::Shape::mesh(mesh));
}

pub(super) fn loading_indicator(ui: &Ui, center: Pos2, color: Color32, on_color: Color32) {
    let time = ui.input(|input| input.time) as f32;
    let phase = (time * 1.5).fract();
    let spring = 1.0 - (-7.0 * phase).exp() * (9.0 * phase).cos();
    let morph = spring * (1.0 - phase.powi(6));
    ui.painter().circle_filled(center, 20.0, color);
    paint_emblem(
        ui.painter(),
        center,
        12.0,
        0.23 * morph,
        on_color,
        time * 1.9,
    );
    ui.ctx()
        .request_repaint_after(std::time::Duration::from_millis(16));
}

pub(super) fn apply_egui_visuals(ctx: &egui::Context, theme: LoaderTheme) {
    let mut style = egui::Style::default();
    style.spacing.item_spacing = vec2(8.0, 5.0);
    style.spacing.button_padding = vec2(12.0, 6.0);
    style.spacing.interact_size = vec2(40.0, 36.0);
    style.visuals = egui::Visuals::dark();
    let visuals = &mut style.visuals;
    visuals.override_text_color = Some(theme.text);
    visuals.panel_fill = theme.window_bg;
    visuals.window_fill = theme.card_bg;
    visuals.extreme_bg_color = theme.inner_bg;
    visuals.selection.bg_fill = theme.tonic;
    visuals.selection.stroke = Stroke::new(1.0_f32, theme.on_tonic);
    visuals.widgets.inactive.bg_fill = theme.elevated_bg;
    visuals.widgets.inactive.weak_bg_fill = theme.elevated_bg;
    visuals.widgets.inactive.bg_stroke = Stroke::NONE;
    visuals.widgets.inactive.corner_radius = CornerRadius::same(16);
    visuals.widgets.hovered.bg_fill = blend(theme.elevated_bg, theme.primary, 0.12);
    visuals.widgets.hovered.weak_bg_fill = visuals.widgets.hovered.bg_fill;
    visuals.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, theme.border);
    visuals.widgets.hovered.corner_radius = CornerRadius::same(16);
    visuals.widgets.active.bg_fill = theme.tonic;
    visuals.widgets.active.weak_bg_fill = theme.tonic;
    visuals.widgets.active.bg_stroke = Stroke::new(1.0_f32, theme.primary);
    visuals.widgets.active.corner_radius = CornerRadius::same(10);
    visuals.error_fg_color = theme.error;
    ctx.set_style(style);
}

pub(super) fn setup_cyrillic_fonts(ctx: &egui::Context) {
    let mut fonts = FontDefinitions::default();
    for (name, candidates, family) in [
        (
            "win_ui",
            [
                r"C:\Windows\Fonts\segoeui.ttf",
                r"C:\Windows\Fonts\arial.ttf",
            ],
            FontFamily::Proportional,
        ),
        (
            "win_ui_semibold",
            [
                r"C:\Windows\Fonts\seguisb.ttf",
                r"C:\Windows\Fonts\arialbd.ttf",
            ],
            FontFamily::Name("emphasis".into()),
        ),
    ] {
        let mut fallback = fonts.families[&FontFamily::Proportional].clone();
        if let Some(bytes) = candidates.into_iter().find_map(|path| fs::read(path).ok()) {
            fonts
                .font_data
                .insert(name.to_owned(), Arc::new(FontData::from_owned(bytes)));
            fallback.insert(0, name.to_owned());
        }
        fonts.families.insert(family, fallback);
    }
    ctx.set_fonts(fonts);
}
