#![cfg_attr(windows, windows_subsystem = "windows")]

mod app;
mod cli;
mod model;
mod theme;
mod widgets;

use std::sync::Arc;

use eframe::egui;

const ICON: &[u8] = include_bytes!("../assets/icon.png");

pub fn icon_rgba() -> (Vec<u8>, u32, u32) {
    let image = image::load_from_memory(ICON).expect("icon").into_rgba8();
    let (width, height) = image.dimensions();
    (image.into_raw(), width, height)
}

fn main() -> eframe::Result {
    let (rgba, width, height) = icon_rgba();
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_title("Relay")
            .with_app_id("relay-desktop")
            .with_inner_size([1000.0, 700.0])
            .with_min_inner_size([420.0, 520.0])
            .with_drag_and_drop(true)
            .with_icon(Arc::new(egui::IconData { rgba, width, height })),
        ..Default::default()
    };
    eframe::run_native("Relay", options, Box::new(|cc| Ok(Box::new(app::RelayApp::new(cc)))))
}
