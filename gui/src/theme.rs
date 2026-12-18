use eframe::egui::{self, Color32, CornerRadius, FontFamily, FontId, Margin, Shadow, Stroke, TextStyle, Theme, Visuals};

pub const GOLD: Color32 = Color32::from_rgb(0xE8, 0xB0, 0x4B);
pub const GOLD_DEEP: Color32 = Color32::from_rgb(0xA8, 0x74, 0x16);
pub const DANGER: Color32 = Color32::from_rgb(0xE0, 0x5A, 0x4F);
pub const SUCCESS: Color32 = Color32::from_rgb(0x4F, 0xB2, 0x86);

#[derive(Clone, Copy)]
pub struct Palette {
    pub background: Color32,
    pub surface: Color32,
    pub raised: Color32,
    pub border: Color32,
    pub text: Color32,
    pub muted: Color32,
    pub accent: Color32,
    pub on_accent: Color32,
    pub accent_soft: Color32,
}

pub fn palette(dark: bool) -> Palette {
    if dark {
        Palette {
            background: Color32::from_rgb(0x17, 0x18, 0x1B),
            surface: Color32::from_rgb(0x1F, 0x21, 0x25),
            raised: Color32::from_rgb(0x29, 0x2B, 0x31),
            border: Color32::from_rgb(0x33, 0x36, 0x3C),
            text: Color32::from_rgb(0xF2, 0xF1, 0xEE),
            muted: Color32::from_rgb(0x9C, 0x9A, 0x94),
            accent: GOLD,
            on_accent: Color32::from_rgb(0x1F, 0x21, 0x25),
            accent_soft: Color32::from_rgba_unmultiplied(0xE8, 0xB0, 0x4B, 36),
        }
    } else {
        Palette {
            background: Color32::from_rgb(0xF4, 0xF2, 0xEC),
            surface: Color32::from_rgb(0xFF, 0xFE, 0xFB),
            raised: Color32::from_rgb(0xEC, 0xE9, 0xE1),
            border: Color32::from_rgb(0xDF, 0xDB, 0xD0),
            text: Color32::from_rgb(0x1F, 0x21, 0x25),
            muted: Color32::from_rgb(0x6E, 0x6B, 0x63),
            accent: GOLD_DEEP,
            on_accent: Color32::from_rgb(0xFF, 0xFE, 0xFB),
            accent_soft: Color32::from_rgba_unmultiplied(0xE8, 0xB0, 0x4B, 52),
        }
    }
}

pub fn current(ctx: &egui::Context) -> Palette {
    palette(ctx.theme() == Theme::Dark)
}

fn visuals(dark: bool) -> Visuals {
    let p = palette(dark);
    let mut v = if dark { Visuals::dark() } else { Visuals::light() };
    v.override_text_color = Some(p.text);
    v.panel_fill = p.background;
    v.window_fill = p.surface;
    v.window_stroke = Stroke::new(1.0, p.border);
    v.window_corner_radius = CornerRadius::same(14);
    v.menu_corner_radius = CornerRadius::same(10);
    v.window_shadow = Shadow { offset: [0, 8], blur: 28, spread: 0, color: Color32::from_black_alpha(if dark { 110 } else { 40 }) };
    v.popup_shadow = Shadow { offset: [0, 4], blur: 16, spread: 0, color: Color32::from_black_alpha(if dark { 90 } else { 30 }) };
    v.extreme_bg_color = if dark { Color32::from_rgb(0x13, 0x14, 0x16) } else { Color32::from_rgb(0xF1, 0xEE, 0xE6) };
    v.faint_bg_color = p.raised;
    v.hyperlink_color = p.accent;
    v.selection.bg_fill = p.accent_soft;
    v.selection.stroke = Stroke::new(1.0, p.accent);
    v.text_cursor.stroke = Stroke::new(2.0, p.accent);
    let radius = CornerRadius::same(8);
    v.widgets.noninteractive.bg_fill = p.surface;
    v.widgets.noninteractive.weak_bg_fill = p.surface;
    v.widgets.noninteractive.bg_stroke = Stroke::new(1.0, p.border);
    v.widgets.noninteractive.fg_stroke = Stroke::new(1.0, p.text);
    v.widgets.noninteractive.corner_radius = radius;
    v.widgets.inactive.bg_fill = p.raised;
    v.widgets.inactive.weak_bg_fill = p.raised;
    v.widgets.inactive.bg_stroke = Stroke::NONE;
    v.widgets.inactive.fg_stroke = Stroke::new(1.0, p.text);
    v.widgets.inactive.corner_radius = radius;
    v.widgets.hovered.bg_fill = p.border;
    v.widgets.hovered.weak_bg_fill = p.border;
    v.widgets.hovered.bg_stroke = Stroke::new(1.0, p.accent);
    v.widgets.hovered.fg_stroke = Stroke::new(1.5, p.text);
    v.widgets.hovered.corner_radius = radius;
    v.widgets.hovered.expansion = 0.0;
    v.widgets.active.bg_fill = p.accent_soft;
    v.widgets.active.weak_bg_fill = p.accent_soft;
    v.widgets.active.bg_stroke = Stroke::new(1.0, p.accent);
    v.widgets.active.fg_stroke = Stroke::new(1.5, p.text);
    v.widgets.active.corner_radius = radius;
    v.widgets.open = v.widgets.active;
    v
}

pub fn install(ctx: &egui::Context) {
    let mut fonts = egui::FontDefinitions::default();
    egui_phosphor::add_to_fonts(&mut fonts, egui_phosphor::Variant::Regular);
    ctx.set_fonts(fonts);
    ctx.set_visuals_of(Theme::Dark, visuals(true));
    ctx.set_visuals_of(Theme::Light, visuals(false));
    ctx.all_styles_mut(|style| {
        style.text_styles = [
            (TextStyle::Heading, FontId::new(21.0, FontFamily::Proportional)),
            (TextStyle::Body, FontId::new(14.5, FontFamily::Proportional)),
            (TextStyle::Button, FontId::new(14.0, FontFamily::Proportional)),
            (TextStyle::Small, FontId::new(12.0, FontFamily::Proportional)),
            (TextStyle::Monospace, FontId::new(13.5, FontFamily::Monospace)),
        ]
        .into();
        style.spacing.item_spacing = egui::vec2(8.0, 8.0);
        style.spacing.button_padding = egui::vec2(12.0, 6.0);
        style.spacing.interact_size.y = 30.0;
        style.spacing.window_margin = Margin::same(18);
        style.spacing.menu_margin = Margin::same(8);
        style.spacing.scroll.bar_width = 6.0;
        style.spacing.scroll.floating = true;
    });
}
