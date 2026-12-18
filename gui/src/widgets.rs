use eframe::egui::{self, Align2, Button, Color32, CornerRadius, FontId, Frame, Margin, Response, RichText, Sense, Stroke, Ui, Vec2};

use crate::theme::{self, Palette};

pub fn card(p: &Palette) -> Frame {
    Frame::new()
        .fill(p.surface)
        .stroke(Stroke::new(1.0, p.border))
        .corner_radius(CornerRadius::same(12))
        .inner_margin(Margin::same(14))
}

pub fn primary(ui: &mut Ui, text: &str, enabled: bool) -> Response {
    let p = theme::current(ui.ctx());
    let fill = if enabled { p.accent } else { p.raised };
    let color = if enabled { p.on_accent } else { p.muted };
    ui.add_enabled(
        enabled,
        Button::new(RichText::new(text).color(color).strong())
            .fill(fill)
            .stroke(Stroke::NONE)
            .corner_radius(CornerRadius::same(8))
            .min_size(Vec2::new(0.0, 34.0)),
    )
}

pub fn secondary(ui: &mut Ui, text: &str) -> Response {
    let p = theme::current(ui.ctx());
    ui.add(
        Button::new(RichText::new(text).color(p.text))
            .fill(p.raised)
            .stroke(Stroke::NONE)
            .corner_radius(CornerRadius::same(8))
            .min_size(Vec2::new(0.0, 34.0)),
    )
}

pub fn danger(ui: &mut Ui, text: &str) -> Response {
    ui.add(
        Button::new(RichText::new(text).color(Color32::WHITE).strong())
            .fill(theme::DANGER)
            .stroke(Stroke::NONE)
            .corner_radius(CornerRadius::same(8))
            .min_size(Vec2::new(0.0, 34.0)),
    )
}

pub fn icon_button(ui: &mut Ui, icon: &str, tip: &str) -> Response {
    let p = theme::current(ui.ctx());
    let size = Vec2::splat(30.0);
    let (rect, response) = ui.allocate_exact_size(size, Sense::click());
    if ui.is_rect_visible(rect) {
        if response.hovered() {
            ui.painter().rect_filled(rect, CornerRadius::same(8), p.raised);
        }
        let color = if response.hovered() { p.text } else { p.muted };
        ui.painter().text(rect.center(), Align2::CENTER_CENTER, icon, FontId::proportional(17.0), color);
    }
    response.on_hover_text(tip).on_hover_cursor(egui::CursorIcon::PointingHand)
}

pub fn kind_icon(kind: &str) -> &'static str {
    use egui_phosphor::regular as i;
    match kind {
        "image" => i::IMAGE,
        "video" => i::FILM_STRIP,
        "audio" => i::WAVEFORM,
        "pdf" => i::FILE_PDF,
        "archive" => i::FILE_ZIP,
        "code" => i::FILE_CODE,
        "document" => i::FILE_TEXT,
        "link" => i::LINK,
        _ => i::FILE,
    }
}

pub fn kind_color(kind: &str) -> Color32 {
    match kind {
        "image" => Color32::from_rgb(0x5B, 0x9B, 0xD5),
        "video" => Color32::from_rgb(0xB0, 0x7C, 0xD8),
        "audio" => Color32::from_rgb(0x4F, 0xB2, 0x86),
        "pdf" => Color32::from_rgb(0xE0, 0x6C, 0x5F),
        "archive" => Color32::from_rgb(0xC9, 0x9A, 0x4E),
        "code" => Color32::from_rgb(0x6F, 0xB7, 0xB0),
        "document" => Color32::from_rgb(0x7D, 0x98, 0xD6),
        _ => Color32::from_rgb(0x9C, 0x9A, 0x94),
    }
}

pub fn badge(ui: &mut Ui, icon: &str, color: Color32, size: f32) {
    let (rect, _) = ui.allocate_exact_size(Vec2::splat(size), Sense::hover());
    if ui.is_rect_visible(rect) {
        ui.painter().rect_filled(rect, CornerRadius::same((size / 3.5) as u8), color.gamma_multiply(0.18));
        ui.painter().text(rect.center(), Align2::CENTER_CENTER, icon, FontId::proportional(size * 0.52), color);
    }
}

pub fn centered<R>(ui: &mut Ui, max_width: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    let width = max_width.min(ui.available_width() - 24.0).max(200.0);
    let margin = ((ui.available_width() - width) / 2.0).max(0.0);
    ui.horizontal(|ui| {
        ui.add_space(margin);
        ui.vertical(|ui| {
            ui.set_width(width);
            add(ui)
        })
        .inner
    })
    .inner
}
