use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::sync::mpsc::{channel, Receiver};
use std::time::{Duration, Instant};

use eframe::egui::{
    self, Align, Align2, Color32, CornerRadius, FontId, Frame, Id, Key, Layout, Margin, Modifiers, Order, ProgressBar,
    RichText, ScrollArea, Sense, Stroke, TextEdit, TextureHandle, Ui, UiBuilder, Vec2,
};
use egui_phosphor::regular as icon;
use serde_json::Value;

use crate::cli::{Event, JobId, Pick, Runner};
use crate::model::{cache_dir, format_bytes, format_date, Folder, Message, Settings, Status, ThemeChoice};
use crate::theme::{self, Palette};
use crate::widgets;

const REFRESH_EVERY: Duration = Duration::from_secs(20);
const PAGE: usize = 100;
const NARROW: f32 = 680.0;

#[derive(Clone, Debug)]
enum Job {
    Status,
    Folders,
    Unlock,
    Messages(Option<String>),
    Login,
    Pair,
    KeySet,
    Logout,
    Note(String),
    Delete(String),
    Mkdir,
    DefaultFolder,
    Transfer,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Purpose {
    Upload,
    Download,
    Open,
    Pull,
    Link,
    Copy,
}

enum TransferState {
    Running,
    Done,
    Failed(String),
}

struct Transfer {
    job: JobId,
    purpose: Purpose,
    title: String,
    current: String,
    done: u64,
    total: u64,
    counting_files: bool,
    saved: Vec<PathBuf>,
    state: TransferState,
    started: Instant,
    target: Option<PathBuf>,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Tone {
    Info,
    Success,
    Error,
}

struct Toast {
    text: String,
    tone: Tone,
    created: Instant,
    open: Option<PathBuf>,
}

#[derive(PartialEq, Eq)]
enum Screen {
    Checking,
    MissingCli,
    Login,
    Pair,
    Main,
}

#[derive(Default)]
struct LoginForm {
    server: String,
    email: String,
    password: String,
    token: String,
    use_token: bool,
    busy: bool,
    error: Option<String>,
}

#[derive(Default)]
struct PairState {
    job: Option<JobId>,
    code: Option<String>,
    expires: Option<chrono::DateTime<chrono::FixedOffset>>,
    error: Option<String>,
    key: String,
    busy_key: bool,
}

enum Dialog {
    Settings,
    NewFolder { name: String, parent: Option<String>, busy: bool, error: Option<String> },
    Pin { pin: String, busy: bool, error: Option<String> },
    ConfirmDelete { message: String, label: String },
}

pub struct RelayApp {
    runner: Runner,
    events: Receiver<Event>,
    logo: TextureHandle,
    screen: Screen,
    check_error: Option<String>,
    status: Option<Status>,
    login: LoginForm,
    pair: PairState,
    jobs: HashMap<JobId, Job>,
    folders: Vec<Folder>,
    folders_loaded: bool,
    selected: Option<String>,
    messages: Vec<Message>,
    messages_for: Option<Option<String>>,
    loading_messages: Option<JobId>,
    loading_folders: Option<JobId>,
    limit: usize,
    query: String,
    expanded: HashSet<String>,
    deleting: HashSet<String>,
    removed: HashSet<String>,
    staged: Vec<PathBuf>,
    draft: String,
    transfers: Vec<Transfer>,
    transfers_open: bool,
    toasts: Vec<Toast>,
    dialog: Option<Dialog>,
    settings: Settings,
    last_refresh: Instant,
}

fn args(items: &[&str]) -> Vec<String> {
    items.iter().map(|item| item.to_string()).collect()
}

fn file_name(path: &Path) -> String {
    path.file_name().map(|name| name.to_string_lossy().to_string()).unwrap_or_else(|| path.to_string_lossy().to_string())
}

fn speed(transfer: &Transfer) -> String {
    let seconds = transfer.started.elapsed().as_secs_f64().max(0.001);
    format!("{}/s", format_bytes(transfer.done as f64 / seconds))
}

impl RelayApp {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        theme::install(&cc.egui_ctx);
        let (rgba, width, height) = crate::icon_rgba();
        let logo = cc.egui_ctx.load_texture(
            "logo",
            egui::ColorImage::from_rgba_unmultiplied([width as usize, height as usize], &rgba),
            egui::TextureOptions::LINEAR,
        );
        let _ = std::fs::remove_dir_all(cache_dir());
        let (sender, events) = channel();
        let runner = Runner::new(sender, cc.egui_ctx.clone());
        let settings = Settings::load();
        cc.egui_ctx.set_theme(settings.theme.preference());
        let mut app = Self {
            runner,
            events,
            logo,
            screen: Screen::Checking,
            check_error: None,
            status: None,
            login: LoginForm::default(),
            pair: PairState::default(),
            jobs: HashMap::new(),
            folders: Vec::new(),
            folders_loaded: false,
            selected: settings.last_folder.clone(),
            messages: Vec::new(),
            messages_for: None,
            loading_messages: None,
            loading_folders: None,
            limit: PAGE,
            query: String::new(),
            expanded: HashSet::new(),
            deleting: HashSet::new(),
            removed: HashSet::new(),
            staged: Vec::new(),
            draft: String::new(),
            transfers: Vec::new(),
            transfers_open: true,
            toasts: Vec::new(),
            dialog: None,
            settings,
            last_refresh: Instant::now(),
        };
        app.check();
        app
    }

    fn spawn(&mut self, job: Job, arguments: Vec<String>, stdin: Option<String>) -> JobId {
        let id = self.runner.run(arguments, stdin);
        self.jobs.insert(id, job);
        id
    }

    fn toast(&mut self, tone: Tone, text: impl Into<String>) {
        self.toasts.push(Toast { text: text.into(), tone, created: Instant::now(), open: None });
    }

    fn toast_open(&mut self, text: impl Into<String>, path: PathBuf) {
        self.toasts.push(Toast { text: text.into(), tone: Tone::Success, created: Instant::now(), open: Some(path) });
    }

    fn check(&mut self) {
        if !self.runner.available() {
            self.screen = Screen::MissingCli;
            return;
        }
        self.check_error = None;
        if self.screen != Screen::Main {
            self.screen = Screen::Checking;
        }
        self.spawn(Job::Status, args(&["status", "--json"]), None);
    }

    fn selected_folder(&self) -> Option<&Folder> {
        self.selected.as_ref().and_then(|id| self.folders.iter().find(|folder| &folder.id == id))
    }

    fn folder_name(&self) -> String {
        self.selected_folder()
            .map(|folder| folder.label().to_string())
            .or_else(|| self.status.as_ref().map(|status| status.default_folder.clone()))
            .unwrap_or_else(|| "Transferências".to_string())
    }

    fn target_args(&self, flag: &str) -> Vec<String> {
        self.selected_folder().map(|folder| vec![flag.to_string(), folder.reference()]).unwrap_or_default()
    }

    fn refresh_folders(&mut self) {
        if self.loading_folders.is_none() {
            self.loading_folders = Some(self.spawn(Job::Folders, args(&["folders", "--json"]), None));
        }
    }

    fn refresh_messages(&mut self) {
        if self.loading_messages.is_some() {
            return;
        }
        let folder = self.selected.clone();
        let mut arguments = vec!["messages".to_string()];
        if let Some(folder) = self.selected_folder() {
            arguments.push(folder.reference());
        }
        arguments.extend(args(&["--json", "-n"]));
        arguments.push(self.limit.to_string());
        self.loading_messages = Some(self.spawn(Job::Messages(folder), arguments, None));
        self.last_refresh = Instant::now();
    }

    fn refresh(&mut self) {
        self.refresh_folders();
        self.refresh_messages();
    }

    fn select(&mut self, id: Option<String>) {
        if self.selected == id {
            return;
        }
        self.selected = id.clone();
        self.settings.last_folder = id;
        self.settings.save();
        self.messages.clear();
        self.messages_for = None;
        self.limit = PAGE;
        self.expanded.clear();
        if let Some(job) = self.loading_messages.take() {
            self.jobs.remove(&job);
        }
        self.refresh_messages();
    }

    fn start_pair(&mut self) {
        if self.pair.job.is_some() {
            return;
        }
        self.pair.code = None;
        self.pair.expires = None;
        self.pair.error = None;
        self.pair.job = Some(self.spawn(Job::Pair, args(&["pair", "--json"]), None));
    }

    fn stop_pair(&mut self) {
        if let Some(job) = self.pair.job.take() {
            self.jobs.remove(&job);
            self.runner.cancel(job);
        }
    }

    fn start_transfer(&mut self, purpose: Purpose, title: String, arguments: Vec<String>, target: Option<PathBuf>) {
        let job = self.spawn(Job::Transfer, arguments, None);
        self.transfers.push(Transfer {
            job,
            purpose,
            title,
            current: String::new(),
            done: 0,
            total: 0,
            counting_files: false,
            saved: Vec::new(),
            state: TransferState::Running,
            started: Instant::now(),
            target,
        });
        self.transfers_open = true;
    }

    fn download_dir(&self) -> PathBuf {
        PathBuf::from(&self.settings.download_dir)
    }

    fn send(&mut self) {
        let text = self.draft.trim().to_string();
        let staged = std::mem::take(&mut self.staged);
        if text.is_empty() && staged.is_empty() {
            return;
        }
        let (folders, files): (Vec<PathBuf>, Vec<PathBuf>) = staged.into_iter().partition(|path| path.is_dir());
        let destination = self.folder_name();
        for folder in &folders {
            let mut arguments = args(&["send", "-k", "--json"]);
            arguments.extend(self.target_args("-t"));
            arguments.push(folder.to_string_lossy().to_string());
            self.start_transfer(Purpose::Upload, format!("{} {} {}", file_name(folder), icon::ARROW_RIGHT, destination), arguments, None);
        }
        let mut note = text.clone();
        if !files.is_empty() {
            let mut arguments = args(&["send", "--json"]);
            arguments.extend(self.target_args("-t"));
            if !text.is_empty() {
                arguments.push("-m".to_string());
                arguments.push(text.clone());
                note.clear();
            }
            arguments.push("--".to_string());
            arguments.extend(files.iter().map(|path| path.to_string_lossy().to_string()));
            let title = if files.len() == 1 { file_name(&files[0]) } else { format!("{} arquivos", files.len()) };
            self.start_transfer(Purpose::Upload, format!("{title} {} {destination}", icon::ARROW_RIGHT), arguments, None);
        }
        if !note.is_empty() {
            let mut arguments = args(&["note", "--json"]);
            arguments.extend(self.target_args("-t"));
            arguments.push("-".to_string());
            self.spawn(Job::Note(note.clone()), arguments, Some(note));
        }
        self.draft.clear();
    }

    fn download(&mut self, ids: Vec<String>, title: String) {
        let target = self.download_dir();
        let mut arguments = args(&["get", "--json", "-o"]);
        arguments.push(target.to_string_lossy().to_string());
        arguments.extend(ids.iter().map(|id| format!("#{id}")));
        self.start_transfer(Purpose::Download, title, arguments, Some(target));
    }

    fn open_file(&mut self, id: &str, title: String) {
        let target = cache_dir().join(id);
        let mut arguments = args(&["get", "--json", "-o"]);
        arguments.push(target.to_string_lossy().to_string());
        arguments.push(format!("#{id}"));
        self.start_transfer(Purpose::Open, title, arguments, Some(target));
    }

    fn pull(&mut self) {
        let target = self.download_dir();
        let mut arguments = args(&["pull", "--json", "-o"]);
        arguments.push(target.to_string_lossy().to_string());
        if let Some(folder) = self.selected_folder() {
            arguments.push(folder.reference());
        }
        let title = format!("Novidades de {}", self.folder_name());
        self.start_transfer(Purpose::Pull, title, arguments, Some(target));
    }

    fn poll(&mut self, ctx: &egui::Context) {
        while let Ok(event) = self.events.try_recv() {
            match event {
                Event::Progress { job, name, done, total, files } => {
                    if let Some(transfer) = self.transfers.iter_mut().find(|transfer| transfer.job == job) {
                        transfer.current = name;
                        transfer.done = done;
                        transfer.total = total;
                        transfer.counting_files = files;
                    }
                }
                Event::Saved { job, name, path } => {
                    if let Some(transfer) = self.transfers.iter_mut().find(|transfer| transfer.job == job) {
                        transfer.current = name;
                        if let Some(path) = path {
                            transfer.saved.push(path);
                        }
                    }
                }
                Event::Line { job, value } => {
                    if self.pair.job == Some(job) {
                        if let Some(code) = value["code"].as_str() {
                            self.pair.code = Some(code.to_string());
                            self.pair.expires = value["expiresAt"]
                                .as_str()
                                .and_then(|text| chrono::DateTime::parse_from_rfc3339(text).ok());
                        }
                    }
                }
                Event::Picked { purpose, paths } => match purpose {
                    Pick::Files | Pick::Folder => {
                        for path in paths {
                            if !self.staged.contains(&path) {
                                self.staged.push(path);
                            }
                        }
                    }
                    Pick::DownloadDir => {
                        if let Some(path) = paths.into_iter().next() {
                            self.settings.download_dir = path.to_string_lossy().to_string();
                            self.settings.save();
                        }
                    }
                },
                Event::Finished { job, result } => {
                    if let Some(kind) = self.jobs.remove(&job) {
                        self.finish(ctx, job, kind, result);
                    }
                }
            }
        }
    }

    fn finish(&mut self, ctx: &egui::Context, id: JobId, job: Job, result: Result<Value, String>) {
        match job {
            Job::Status => match result {
                Ok(value) => {
                    let status: Status = serde_json::from_value(value).unwrap_or_default();
                    let expired = status
                        .connection
                        .as_ref()
                        .and_then(|connection| connection.error.as_deref())
                        .is_some_and(|error| error.contains("relay login"));
                    if !status.logged_in || expired {
                        if self.login.server.is_empty() {
                            self.login.server = status.server.clone().unwrap_or_default();
                        }
                        if expired {
                            self.login.error = Some("A sessão expirou ou o token foi revogado. Entre de novo.".to_string());
                        }
                        self.screen = Screen::Login;
                    } else if status.key.is_none() {
                        self.screen = Screen::Pair;
                        self.start_pair();
                    } else {
                        if let Some(error) = status.connection.as_ref().and_then(|connection| connection.error.clone()) {
                            self.toast(Tone::Error, error);
                        }
                        self.screen = Screen::Main;
                        self.refresh();
                    }
                    self.status = Some(status);
                }
                Err(error) => {
                    self.check_error = Some(error);
                    self.screen = Screen::Checking;
                }
            },
            Job::Folders | Job::Unlock => {
                if self.loading_folders == Some(id) {
                    self.loading_folders = None;
                }
                let unlocking = matches!(job, Job::Unlock);
                match result.and_then(|value| serde_json::from_value::<Vec<Folder>>(value).map_err(|error| error.to_string())) {
                    Ok(folders) => {
                        self.folders = folders;
                        self.folders_loaded = true;
                        if unlocking {
                            self.dialog = None;
                            self.toast(Tone::Success, "Pastas seguras desbloqueadas.");
                        }
                        let valid = self.selected.as_ref().is_some_and(|id| self.folders.iter().any(|folder| &folder.id == id && !folder.locked()));
                        if !valid {
                            let default = self.status.as_ref().map(|status| status.default_folder.to_lowercase()).unwrap_or_default();
                            let fallback = self
                                .folders
                                .iter()
                                .find(|folder| folder.path.to_lowercase() == default)
                                .map(|folder| folder.id.clone());
                            self.select(fallback);
                        } else if self.messages_for.is_none() {
                            self.refresh_messages();
                        }
                    }
                    Err(error) => {
                        if unlocking {
                            self.runner.set_pin(None);
                            if let Some(Dialog::Pin { busy, error: slot, .. }) = &mut self.dialog {
                                *busy = false;
                                *slot = Some(error);
                            }
                        } else {
                            self.toast(Tone::Error, error);
                        }
                    }
                }
            }
            Job::Messages(folder) => {
                if self.loading_messages == Some(id) {
                    self.loading_messages = None;
                }
                if folder != self.selected {
                    return;
                }
                match result.and_then(|value| serde_json::from_value::<Vec<Message>>(value).map_err(|error| error.to_string())) {
                    Ok(mut messages) => {
                        messages.retain(|message| !self.removed.contains(&message.id));
                        self.messages = messages;
                        self.messages_for = Some(folder);
                    }
                    Err(error) => self.toast(Tone::Error, error),
                }
            }
            Job::Login => {
                self.login.busy = false;
                match result {
                    Ok(_) => {
                        self.login.password.clear();
                        self.login.token.clear();
                        self.login.error = None;
                        self.check();
                    }
                    Err(error) => self.login.error = Some(error),
                }
            }
            Job::Pair => {
                if self.pair.job != Some(id) {
                    return;
                }
                self.pair.job = None;
                match result {
                    Ok(value) => {
                        let fingerprint = value
                            .as_array()
                            .and_then(|lines| lines.iter().find_map(|line| line["fingerprint"].as_str()))
                            .or_else(|| value["fingerprint"].as_str())
                            .unwrap_or_default()
                            .to_string();
                        self.toast(Tone::Success, format!("Chave recebida · {fingerprint}"));
                        self.check();
                    }
                    Err(error) => self.pair.error = Some(error),
                }
            }
            Job::KeySet => {
                self.pair.busy_key = false;
                match result {
                    Ok(value) => {
                        self.stop_pair();
                        self.pair.key.clear();
                        self.toast(Tone::Success, format!("Chave salva · {}", value["fingerprint"].as_str().unwrap_or_default()));
                        self.check();
                    }
                    Err(error) => self.pair.error = Some(error),
                }
            }
            Job::Logout => {
                self.folders.clear();
                self.messages.clear();
                self.messages_for = None;
                self.runner.set_pin(None);
                self.check();
            }
            Job::Note(text) => match result {
                Ok(_) => {
                    self.toast(Tone::Success, format!("Texto enviado para {}", self.folder_name()));
                    self.refresh();
                }
                Err(error) => {
                    if self.draft.trim().is_empty() {
                        self.draft = text;
                    }
                    self.toast(Tone::Error, error);
                }
            },
            Job::Delete(message) => {
                self.deleting.remove(&message);
                match result {
                    Ok(_) => {
                        self.messages.retain(|item| item.id != message);
                        self.removed.insert(message);
                        self.toast(Tone::Info, "Apagado.");
                        self.refresh_folders();
                    }
                    Err(error) => self.toast(Tone::Error, error),
                }
            }
            Job::Mkdir => match result {
                Ok(value) => {
                    self.dialog = None;
                    let id = value["id"].as_str().map(str::to_string);
                    self.toast(Tone::Success, format!("Pasta \"{}\" criada.", value["name"].as_str().unwrap_or_default()));
                    self.select(id);
                    self.refresh_folders();
                }
                Err(error) => {
                    if let Some(Dialog::NewFolder { busy, error: slot, .. }) = &mut self.dialog {
                        *busy = false;
                        *slot = Some(error);
                    }
                }
            },
            Job::DefaultFolder => match result {
                Ok(_) => self.check(),
                Err(error) => self.toast(Tone::Error, error),
            },
            Job::Transfer => self.finish_transfer(ctx, id, result),
        }
    }

    fn finish_transfer(&mut self, ctx: &egui::Context, id: JobId, result: Result<Value, String>) {
        let Some(index) = self.transfers.iter().position(|transfer| transfer.job == id) else {
            return;
        };
        let purpose = self.transfers[index].purpose;
        let target = self.transfers[index].target.clone();
        let mut saved = self.transfers[index].saved.clone();
        let title = self.transfers[index].title.clone();
        match result {
            Err(error) => {
                self.transfers[index].state = TransferState::Failed(error.clone());
                self.toast(Tone::Error, format!("{title}: {error}"));
            }
            Ok(value) => {
                self.transfers[index].state = TransferState::Done;
                if saved.is_empty() {
                    let from = |item: &Value| item["path"].as_str().map(PathBuf::from);
                    saved = match &value {
                        Value::Array(items) => items.iter().filter_map(from).collect(),
                        other => from(other).into_iter().collect(),
                    };
                }
                match purpose {
                    Purpose::Upload => {
                        self.toast(Tone::Success, format!("Enviado: {title}"));
                        self.refresh();
                    }
                    Purpose::Download | Purpose::Pull => {
                        let folder = target.unwrap_or_else(|| self.download_dir());
                        if saved.is_empty() {
                            self.toast(Tone::Info, "Nada novo para baixar.");
                        } else {
                            let text = if saved.len() == 1 { format!("Baixado: {}", file_name(&saved[0])) } else { format!("{} arquivos baixados", saved.len()) };
                            self.toast_open(text, folder);
                        }
                    }
                    Purpose::Open => match saved.first() {
                        Some(path) => {
                            if let Err(error) = open::that_detached(path) {
                                self.toast(Tone::Error, format!("Não foi possível abrir: {error}"));
                            }
                        }
                        None => self.toast(Tone::Error, "O arquivo não foi baixado."),
                    },
                    Purpose::Link => {
                        let urls: Vec<String> = value["urls"].as_array().map(|urls| urls.iter().filter_map(|url| url.as_str().map(str::to_string)).collect()).unwrap_or_default();
                        if urls.is_empty() {
                            self.toast(Tone::Error, "O servidor não devolveu o link.");
                        } else {
                            ctx.copy_text(urls.join("\n"));
                            self.toast(Tone::Success, "Link copiado. Ele vale por 5 minutos.");
                        }
                    }
                    Purpose::Copy => self.toast(Tone::Success, "Copiado para a área de transferência."),
                }
            }
        }
        self.transfers[index].saved = saved;
        if matches!(purpose, Purpose::Open | Purpose::Link | Purpose::Copy) && matches!(self.transfers[index].state, TransferState::Done) {
            self.transfers.remove(index);
        }
    }

    fn handle_drops(&mut self, ctx: &egui::Context) {
        if self.screen != Screen::Main {
            return;
        }
        let dropped: Vec<PathBuf> = ctx.input(|input| input.raw.dropped_files.iter().map(|file| file.path().to_path_buf()).collect());
        for path in dropped {
            if !self.staged.contains(&path) {
                self.staged.push(path);
            }
        }
        let hovering = ctx.input(|input| !input.raw.hovered_files.is_empty());
        if hovering {
            let p = theme::current(ctx);
            let painter = ctx.layer_painter(egui::LayerId::new(Order::Foreground, Id::unique("drop-overlay")));
            let rect = ctx.content_rect();
            painter.rect_filled(rect, CornerRadius::ZERO, p.background.gamma_multiply(0.86));
            let inner = rect.shrink(18.0);
            painter.rect_stroke(inner, CornerRadius::same(18), Stroke::new(2.0, p.accent), egui::StrokeKind::Inside);
            painter.text(inner.center() - Vec2::new(0.0, 22.0), Align2::CENTER_CENTER, icon::TRAY_ARROW_DOWN, FontId::proportional(46.0), p.accent);
            painter.text(
                inner.center() + Vec2::new(0.0, 26.0),
                Align2::CENTER_CENTER,
                format!("Solte para preparar o envio para {}", self.folder_name()),
                FontId::proportional(18.0),
                p.text,
            );
        }
    }

    fn logo(&self, ui: &mut Ui, size: f32) {
        ui.add(egui::Image::new(egui::load::SizedTexture::new(self.logo.id(), Vec2::splat(size))).corner_radius(CornerRadius::same((size / 4.5) as u8)));
    }

    fn screen_checking(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        ui.add_space((ui.available_height() / 2.0 - 90.0).max(24.0));
        widgets::centered(ui, 380.0, |ui| {
            ui.vertical_centered(|ui| {
                self.logo(ui, 64.0);
                ui.add_space(12.0);
                match self.check_error.clone() {
                    None => {
                        ui.spinner();
                        ui.label(RichText::new("Conectando ao Relay…").color(p.muted));
                    }
                    Some(error) => {
                        ui.label(RichText::new("Não foi possível falar com o servidor").strong().size(17.0));
                        ui.label(RichText::new(error).color(p.muted));
                        ui.add_space(8.0);
                        if widgets::primary(ui, &format!("{} Tentar de novo", icon::ARROW_CLOCKWISE), true).clicked() {
                            self.check();
                        }
                    }
                }
            });
        });
    }

    fn screen_missing(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        ui.add_space((ui.available_height() / 2.0 - 160.0).max(24.0));
        widgets::centered(ui, 460.0, |ui| {
            widgets::card(&p).show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.vertical_centered(|ui| {
                    self.logo(ui, 56.0);
                    ui.add_space(8.0);
                    ui.label(RichText::new("O comando relay não foi encontrado").strong().size(18.0));
                });
                ui.add_space(6.0);
                ui.label(RichText::new("Este app usa o CLI do Relay por baixo. Instale-o com o script do repositório ou aponte RELAY_BIN para ele.").color(p.muted));
                ui.add_space(6.0);
                Frame::new().fill(p.raised).corner_radius(CornerRadius::same(8)).inner_margin(Margin::same(10)).show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.add(egui::Label::new(RichText::new("cli/desktop/install.sh\nRELAY_BIN=~/.local/bin/relay relay-desktop").monospace()).wrap());
                });
                ui.add_space(10.0);
                if widgets::primary(ui, &format!("{} Procurar de novo", icon::ARROW_CLOCKWISE), true).clicked() {
                    let (sender, events) = channel();
                    self.runner = Runner::new(sender, ui.ctx().clone());
                    self.events = events;
                    self.check();
                }
            });
        });
    }

    fn screen_login(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        ui.add_space((ui.available_height() / 2.0 - 250.0).max(24.0));
        let mut submit = false;
        widgets::centered(ui, 400.0, |ui| {
            widgets::card(&p).inner_margin(Margin::same(24)).show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.vertical_centered(|ui| {
                    self.logo(ui, 56.0);
                    ui.add_space(6.0);
                    ui.label(RichText::new("Conectar ao Relay").strong().size(20.0));
                    ui.label(RichText::new("Use a mesma conta do celular. A senha não fica salva: é criado um token só para arquivos.").color(p.muted).size(13.0));
                });
                ui.add_space(12.0);
                ui.horizontal(|ui| {
                    ui.selectable_value(&mut self.login.use_token, false, "E-mail e senha");
                    ui.selectable_value(&mut self.login.use_token, true, "Token de API");
                });
                ui.add_space(6.0);
                let field = |ui: &mut Ui, label: &str, value: &mut String, hint: &str, password: bool| -> bool {
                    ui.label(RichText::new(label).color(p.muted).size(12.5));
                    let response = ui.add(TextEdit::singleline(value).hint_text(hint).password(password).desired_width(f32::INFINITY).margin(Margin::symmetric(10, 7)));
                    response.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter))
                };
                submit |= field(ui, "Servidor", &mut self.login.server, "https://manage.seudominio.com", false);
                if self.login.use_token {
                    submit |= field(ui, "Token", &mut self.login.token, "manage_…", true);
                } else {
                    submit |= field(ui, "E-mail", &mut self.login.email, "voce@exemplo.com", false);
                    submit |= field(ui, "Senha", &mut self.login.password, "", true);
                }
                if let Some(error) = &self.login.error {
                    ui.add_space(4.0);
                    ui.label(RichText::new(error).color(theme::DANGER));
                }
                ui.add_space(10.0);
                let ready = !self.login.busy
                    && !self.login.server.trim().is_empty()
                    && if self.login.use_token { !self.login.token.trim().is_empty() } else { !self.login.email.trim().is_empty() && !self.login.password.is_empty() };
                ui.horizontal(|ui| {
                    let label = if self.login.busy { "Entrando…".to_string() } else { format!("{} Entrar", icon::SIGN_IN) };
                    if widgets::primary(ui, &label, ready).clicked() {
                        submit = true;
                    }
                    if self.login.busy {
                        ui.spinner();
                    }
                });
                submit &= ready;
            });
        });
        if submit {
            self.login.busy = true;
            self.login.error = None;
            let mut arguments = args(&["login", "--json", "-s"]);
            arguments.push(self.login.server.trim().to_string());
            if self.login.use_token {
                arguments.push("-t".to_string());
                arguments.push(self.login.token.trim().to_string());
                self.spawn(Job::Login, arguments, None);
            } else {
                arguments.extend(["-e".to_string(), self.login.email.trim().to_string(), "--password-stdin".to_string()]);
                let password = self.login.password.clone();
                self.spawn(Job::Login, arguments, Some(password));
            }
        }
    }

    fn screen_pair(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        ui.add_space((ui.available_height() / 2.0 - 260.0).max(24.0));
        let mut save_key = false;
        let mut retry = false;
        let mut logout = false;
        widgets::centered(ui, 440.0, |ui| {
            widgets::card(&p).inner_margin(Margin::same(24)).show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.vertical_centered(|ui| {
                    widgets::badge(ui, icon::KEY, p.accent, 52.0);
                    ui.add_space(6.0);
                    ui.label(RichText::new("Traga a chave do celular").strong().size(20.0));
                    ui.label(RichText::new(format!("No celular, abra Relay {0} Ajustes {0} Conectar computador e digite este código:", icon::CARET_RIGHT)).color(p.muted).size(13.0));
                    ui.add_space(14.0);
                    match (&self.pair.code, &self.pair.error) {
                        (_, Some(error)) => {
                            ui.label(RichText::new(error).color(theme::DANGER));
                            ui.add_space(6.0);
                            if widgets::primary(ui, &format!("{} Gerar novo código", icon::ARROW_CLOCKWISE), true).clicked() {
                                retry = true;
                            }
                        }
                        (Some(code), None) => {
                            Frame::new().fill(p.raised).corner_radius(CornerRadius::same(12)).inner_margin(Margin::symmetric(22, 12)).show(ui, |ui| {
                                ui.label(RichText::new(code).font(FontId::monospace(34.0)).color(p.text).strong());
                            });
                            ui.add_space(8.0);
                            ui.horizontal(|ui| {
                                let remaining = self
                                    .pair
                                    .expires
                                    .map(|expires| (expires.with_timezone(&chrono::Utc) - chrono::Utc::now()).num_seconds().max(0))
                                    .unwrap_or(0);
                                let text = format!("Aguardando o celular · expira em {}:{:02}", remaining / 60, remaining % 60);
                                let width = ui.fonts_mut(|fonts| fonts.layout_no_wrap(text.clone(), FontId::proportional(13.0), p.muted).size().x) + 26.0;
                                ui.add_space(((ui.available_width() - width) / 2.0).max(0.0));
                                ui.spinner();
                                ui.label(RichText::new(text).color(p.muted).size(13.0));
                            });
                        }
                        (None, None) => {
                            ui.spinner();
                            ui.label(RichText::new("Gerando código…").color(p.muted));
                        }
                    }
                });
                ui.add_space(16.0);
                ui.separator();
                egui::CollapsingHeader::new(RichText::new("Prefere colar a chave em base64?").color(p.muted)).show(ui, |ui| {
                    ui.add(TextEdit::singleline(&mut self.pair.key).password(true).hint_text(format!("Chave (Ajustes {} Chave, no app)", icon::CARET_RIGHT)).desired_width(f32::INFINITY).margin(Margin::symmetric(10, 7)));
                    ui.add_space(4.0);
                    if widgets::primary(ui, "Salvar chave", !self.pair.key.trim().is_empty() && !self.pair.busy_key).clicked() {
                        save_key = true;
                    }
                });
                ui.add_space(4.0);
                if ui.add(egui::Label::new(RichText::new("Sair desta conta").color(p.muted).size(12.5).underline()).sense(Sense::click())).clicked() {
                    logout = true;
                }
            });
        });
        if self.pair.code.is_some() {
            ui.ctx().request_repaint_after(Duration::from_millis(500));
        }
        if retry {
            self.start_pair();
        }
        if save_key {
            self.pair.busy_key = true;
            self.pair.error = None;
            let key = self.pair.key.trim().to_string();
            self.spawn(Job::KeySet, args(&["key", "set", "-", "--json"]), Some(key));
        }
        if logout {
            self.stop_pair();
            self.spawn(Job::Logout, args(&["logout", "--json"]), None);
        }
    }

    fn top_bar(&mut self, ui: &mut Ui, narrow: bool) {
        let p = theme::current(ui.ctx());
        let logo = self.logo.id();
        let folder_name = self.folder_name();
        let mut choice = self.selected.clone();
        let has_secure = self.folders.iter().any(|folder| folder.is_secure);
        let unlocked = self.runner.has_pin();
        let loading = self.loading_messages.is_some() || self.loading_folders.is_some();
        let pulling = self.transfers.iter().any(|t| t.purpose == Purpose::Pull && matches!(t.state, TransferState::Running));
        let pull_tip = format!("Baixa o que chegou em {folder_name} desde a última vez para {}", self.settings.download_dir);
        let folders = &self.folders;
        let mut settings = false;
        let mut lock = false;
        let mut unlock = false;
        let mut refresh = false;
        let mut pull = false;
        egui::Panel::top("top")
            .frame(Frame::new().fill(p.background).inner_margin(Margin::symmetric(16, 10)))
            .show_separator_line(false)
            .show(ui, |ui| {
                egui::Sides::new().height(34.0).shrink_left().truncate().show(
                    ui,
                    |ui| {
                        ui.add(egui::Image::new(egui::load::SizedTexture::new(logo, Vec2::splat(26.0))).corner_radius(CornerRadius::same(6)));
                        if narrow {
                            folder_combo(ui, folders, &folder_name, &mut choice);
                        } else {
                            ui.label(RichText::new("Relay").strong().size(17.0));
                        }
                    },
                    |ui| {
                        settings = widgets::icon_button(ui, icon::GEAR_SIX, "Ajustes").clicked();
                        if has_secure {
                            if unlocked {
                                lock = widgets::icon_button(ui, icon::LOCK_SIMPLE_OPEN, "Bloquear pastas seguras").clicked();
                            } else {
                                unlock = widgets::icon_button(ui, icon::LOCK_SIMPLE, "Desbloquear pastas seguras").clicked();
                            }
                        }
                        if loading {
                            ui.add_sized(Vec2::splat(30.0), egui::Spinner::new().size(16.0));
                        } else {
                            refresh = widgets::icon_button(ui, icon::ARROW_CLOCKWISE, "Atualizar").clicked();
                        }
                        let label = if narrow { icon::TRAY_ARROW_DOWN.to_string() } else { format!("{} Receber novos", icon::TRAY_ARROW_DOWN) };
                        pull = ui.add_enabled_ui(!pulling, |ui| widgets::secondary(ui, &label)).inner.on_hover_text(pull_tip).clicked();
                    },
                );
            });
        if choice != self.selected {
            self.select(choice);
        }
        if settings {
            self.dialog = Some(Dialog::Settings);
        }
        if lock {
            self.runner.set_pin(None);
            self.refresh();
        }
        if unlock {
            self.dialog = Some(Dialog::Pin { pin: String::new(), busy: false, error: None });
        }
        if refresh {
            self.refresh();
        }
        if pull {
            self.pull();
        }
    }

    fn sidebar(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        egui::Panel::left("folders")
            .resizable(true)
            .default_size(236.0)
            .size_range(190.0..=340.0)
            .frame(Frame::new().fill(p.background).inner_margin(Margin { left: 12, right: 8, top: 4, bottom: 12 }))
            .show_separator_line(false)
            .show(ui, |ui| {
                egui::Sides::new().height(28.0).show(
                    ui,
                    |ui| {
                        ui.label(RichText::new("PASTAS").size(11.5).color(p.muted).strong());
                    },
                    |ui| {
                        if widgets::icon_button(ui, icon::FOLDER_SIMPLE_PLUS, "Nova pasta").clicked() {
                            self.dialog = Some(Dialog::NewFolder { name: String::new(), parent: None, busy: false, error: None });
                        }
                    },
                );
                ui.add_space(2.0);
                ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| {
                    if !self.folders_loaded {
                        ui.add_space(12.0);
                        ui.spinner();
                        return;
                    }
                    if self.folders.is_empty() {
                        ui.label(RichText::new("Nenhuma pasta ainda. O primeiro envio cria a pasta Transferências.").color(p.muted).size(13.0));
                    }
                    let mut clicked = None;
                    let mut unlock = false;
                    for folder in &self.folders {
                        let selected = self.selected.as_deref() == Some(folder.id.as_str());
                        let response = folder_row(ui, &p, folder, selected);
                        if response.clicked() {
                            if folder.locked() {
                                unlock = true;
                            } else {
                                clicked = Some(folder.id.clone());
                            }
                        }
                    }
                    if unlock {
                        self.dialog = Some(Dialog::Pin { pin: String::new(), busy: false, error: None });
                    }
                    if clicked.is_some() {
                        self.select(clicked);
                    }
                });
            });
    }

    fn composer(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        let hovering = ui.input(|input| !input.raw.hovered_files.is_empty());
        widgets::card(&p).show(ui, |ui| {
            ui.set_width(ui.available_width());
            let height = if self.staged.is_empty() { 92.0 } else { 54.0 };
            let (rect, response) = ui.allocate_exact_size(Vec2::new(ui.available_width(), height), Sense::click());
            let active = hovering || response.hovered();
            let stroke = Stroke::new(1.5, if active { p.accent } else { p.border });
            ui.painter().rect(rect, CornerRadius::same(10), if active { p.accent_soft } else { p.background }, stroke, egui::StrokeKind::Inside);
            if self.staged.is_empty() {
                ui.painter().text(rect.center() - Vec2::new(0.0, 16.0), Align2::CENTER_CENTER, icon::CLOUD_ARROW_UP, FontId::proportional(28.0), if active { p.accent } else { p.muted });
                ui.painter().text(rect.center() + Vec2::new(0.0, 14.0), Align2::CENTER_CENTER, "Arraste arquivos ou pastas para cá", FontId::proportional(14.5), p.text);
                ui.painter().text(rect.center() + Vec2::new(0.0, 32.0), Align2::CENTER_CENTER, "ou clique para escolher", FontId::proportional(12.0), p.muted);
            } else {
                ui.painter().text(
                    rect.center(),
                    Align2::CENTER_CENTER,
                    format!("{}  Adicionar mais", icon::PLUS),
                    FontId::proportional(14.0),
                    if active { p.accent } else { p.muted },
                );
            }
            if response.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                self.runner.pick(Pick::Files, None);
            }
            if !self.staged.is_empty() {
                ui.add_space(4.0);
                let mut remove = None;
                ui.horizontal_wrapped(|ui| {
                    for (index, path) in self.staged.iter().enumerate() {
                        if staged_chip(ui, &p, path) {
                            remove = Some(index);
                        }
                    }
                });
                if let Some(index) = remove {
                    self.staged.remove(index);
                }
            }
            ui.add_space(6.0);
            let editor = ui.add(
                TextEdit::multiline(&mut self.draft)
                    .hint_text("Escreva um texto, um link ou uma legenda para os arquivos…")
                    .desired_rows(2)
                    .desired_width(f32::INFINITY)
                    .margin(Margin::symmetric(10, 8)),
            );
            let shortcut = editor.has_focus() && ui.input_mut(|input| input.consume_key(Modifiers::COMMAND, Key::Enter));
            ui.add_space(4.0);
            let ready = !self.staged.is_empty() || !self.draft.trim().is_empty();
            let mut send = shortcut && ready;
            let destination = self.folder_name();
            egui::Sides::new().shrink_left().truncate().height(34.0).show(
                ui,
                |ui| {
                    if widgets::icon_button(ui, icon::FILE_PLUS, "Escolher arquivos").clicked() {
                        self.runner.pick(Pick::Files, None);
                    }
                    if widgets::icon_button(ui, icon::FOLDER_PLUS, "Escolher pastas (enviadas com as subpastas)").clicked() {
                        self.runner.pick(Pick::Folder, None);
                    }
                    ui.add(egui::Label::new(RichText::new(format!("Para {destination} · Ctrl+Enter envia")).color(p.muted).size(12.5)).truncate());
                },
                |ui| {
                    if widgets::primary(ui, &format!("{} Enviar", icon::PAPER_PLANE_RIGHT), ready).clicked() {
                        send = true;
                    }
                },
            );
            if send {
                self.send();
            }
        });
    }

    fn feed(&mut self, ui: &mut Ui) {
        let p = theme::current(ui.ctx());
        ui.add_space(14.0);
        let title = self.folder_name();
        let count = self.messages_for.is_some().then(|| format!("{} itens", self.messages.len()));
        egui::Sides::new().shrink_left().truncate().height(32.0).show(
            ui,
            |ui| {
                ui.add(egui::Label::new(RichText::new(title).strong().size(16.0)).truncate());
                if let Some(count) = count {
                    ui.label(RichText::new(count).color(p.muted).size(12.5));
                }
            },
            |ui| {
                let width = (ui.available_width() * 0.5).clamp(120.0, 240.0);
                ui.add(TextEdit::singleline(&mut self.query).hint_text(format!("{} Buscar", icon::MAGNIFYING_GLASS)).desired_width(width).margin(Margin::symmetric(10, 6)));
            },
        );
        ui.add_space(6.0);
        if self.messages_for.is_none() {
            ui.add_space(30.0);
            ui.vertical_centered(|ui| ui.spinner());
            return;
        }
        let query = self.query.trim().to_string();
        let visible: Vec<usize> = (0..self.messages.len()).filter(|&index| self.messages[index].matches(&query)).collect();
        if visible.is_empty() {
            ui.add_space(36.0);
            ui.vertical_centered(|ui| {
                widgets::badge(ui, if query.is_empty() { icon::TRAY } else { icon::MAGNIFYING_GLASS }, p.muted, 54.0);
                ui.add_space(6.0);
                if query.is_empty() {
                    ui.label(RichText::new("Nada aqui ainda").strong());
                    ui.label(RichText::new("Envie arquivos ou textos pelo quadro acima. O que chegar do celular aparece aqui.").color(p.muted).size(13.0));
                } else {
                    ui.label(RichText::new("Nada encontrado").strong());
                }
            });
            return;
        }
        let mut actions = Vec::new();
        for index in visible {
            let message = &self.messages[index];
            let expanded = self.expanded.contains(&message.id);
            let deleting = self.deleting.contains(&message.id);
            message_card(ui, &p, message, expanded, deleting, &mut actions);
            ui.add_space(8.0);
        }
        if self.messages.len() >= self.limit {
            ui.vertical_centered(|ui| {
                if widgets::secondary(ui, "Carregar mais").clicked() {
                    actions.push(Action::More);
                }
            });
        }
        for action in actions {
            self.apply(ui.ctx(), action);
        }
    }

    fn apply(&mut self, ctx: &egui::Context, action: Action) {
        match action {
            Action::Download(ids, title) => self.download(ids, title),
            Action::Open(id, title) => self.open_file(&id, title),
            Action::CopyText(text) => {
                ctx.copy_text(text);
                self.toast(Tone::Success, "Texto copiado.");
            }
            Action::CopyFiles(message) => {
                let mut arguments = args(&["copy", "--json", "-i"]);
                arguments.push(message);
                self.start_transfer(Purpose::Copy, "Copiando para a área de transferência".to_string(), arguments, None);
            }
            Action::Link(message) => {
                let mut arguments = args(&["link", "--json", "--no-copy", "-i"]);
                arguments.push(message);
                self.start_transfer(Purpose::Link, "Criando link público".to_string(), arguments, None);
            }
            Action::AskDelete(message, label) => self.dialog = Some(Dialog::ConfirmDelete { message, label }),
            Action::Toggle(message) => {
                if !self.expanded.remove(&message) {
                    self.expanded.insert(message);
                }
            }
            Action::More => {
                self.limit += PAGE;
                self.refresh_messages();
            }
        }
    }

    fn transfers_panel(&mut self, ui: &mut Ui) {
        if self.transfers.is_empty() {
            return;
        }
        let p = theme::current(ui.ctx());
        let running = self.transfers.iter().filter(|transfer| matches!(transfer.state, TransferState::Running)).count();
        let mut clear = false;
        let mut cancel = None;
        let mut open_dir = None;
        egui::Panel::bottom("transfers")
            .frame(Frame::new().fill(p.surface).inner_margin(Margin::symmetric(16, 10)).stroke(Stroke::new(1.0, p.border)))
            .show_separator_line(false)
            .show(ui, |ui| {
                egui::Sides::new().shrink_left().truncate().height(26.0).show(
                    ui,
                    |ui| {
                        let chevron = if self.transfers_open { icon::CARET_DOWN } else { icon::CARET_UP };
                        if ui.add(egui::Label::new(RichText::new(chevron).color(p.muted)).sense(Sense::click())).clicked() {
                            self.transfers_open = !self.transfers_open;
                        }
                        let title = if running > 0 { format!("Transferências · {running} em andamento") } else { "Transferências".to_string() };
                        ui.add(egui::Label::new(RichText::new(title).strong().size(13.5)).truncate());
                    },
                    |ui| {
                        if running < self.transfers.len() && ui.add(egui::Label::new(RichText::new("Limpar concluídas").color(p.muted).size(12.5)).sense(Sense::click())).clicked() {
                            clear = true;
                        }
                    },
                );
                if !self.transfers_open {
                    return;
                }
                ScrollArea::vertical().max_height(180.0).auto_shrink([false, true]).show(ui, |ui| {
                    for transfer in self.transfers.iter().rev() {
                        ui.add_space(4.0);
                        let (glyph, color) = match (&transfer.state, transfer.purpose) {
                            (TransferState::Failed(_), _) => (icon::WARNING_CIRCLE, theme::DANGER),
                            (TransferState::Done, _) => (icon::CHECK_CIRCLE, theme::SUCCESS),
                            (_, Purpose::Upload) => (icon::ARROW_UP, p.accent),
                            _ => (icon::ARROW_DOWN, p.accent),
                        };
                        egui::Sides::new().shrink_left().truncate().height(24.0).show(
                            ui,
                            |ui| {
                                ui.label(RichText::new(glyph).color(color).size(16.0));
                                ui.add(egui::Label::new(RichText::new(&transfer.title).size(13.5)).truncate());
                            },
                            |ui| match &transfer.state {
                                TransferState::Running => {
                                    if widgets::icon_button(ui, icon::X, "Cancelar").clicked() {
                                        cancel = Some(transfer.job);
                                    }
                                    let detail = if transfer.counting_files {
                                        format!("{} de {} arquivos", transfer.done, transfer.total)
                                    } else if transfer.total > 0 {
                                        format!("{} de {} · {}", format_bytes(transfer.done as f64), format_bytes(transfer.total as f64), speed(transfer))
                                    } else {
                                        "Preparando…".to_string()
                                    };
                                    ui.label(RichText::new(detail).color(p.muted).size(12.0));
                                }
                                TransferState::Done => {
                                    if let Some(target) = &transfer.target {
                                        if !transfer.saved.is_empty() && widgets::icon_button(ui, icon::FOLDER_OPEN, "Mostrar na pasta").clicked() {
                                            open_dir = Some(target.clone());
                                        }
                                    }
                                    ui.label(RichText::new("Concluído").color(p.muted).size(12.0));
                                }
                                TransferState::Failed(_) => {
                                    ui.label(RichText::new("Falhou").color(theme::DANGER).size(12.0));
                                }
                            },
                        );
                        match &transfer.state {
                            TransferState::Running => {
                                let fraction = if transfer.total > 0 { transfer.done as f32 / transfer.total as f32 } else { 0.0 };
                                let mut bar = ProgressBar::new(fraction).desired_height(5.0).fill(p.accent).corner_radius(CornerRadius::same(3));
                                if transfer.total == 0 {
                                    bar = bar.animate(true);
                                }
                                ui.add(bar);
                                if !transfer.current.is_empty() && !transfer.counting_files {
                                    ui.add(egui::Label::new(RichText::new(&transfer.current).color(p.muted).size(11.5)).truncate());
                                }
                            }
                            TransferState::Failed(error) => {
                                ui.add(egui::Label::new(RichText::new(error).color(p.muted).size(12.0)).wrap());
                            }
                            TransferState::Done => {}
                        }
                    }
                });
            });
        if clear {
            self.transfers.retain(|transfer| matches!(transfer.state, TransferState::Running));
        }
        if let Some(job) = cancel {
            self.runner.cancel(job);
        }
        if let Some(dir) = open_dir {
            let _ = open::that_detached(dir);
        }
        if running > 0 {
            ui.ctx().request_repaint_after(Duration::from_millis(250));
        }
    }

    fn screen_main(&mut self, ui: &mut Ui) {
        let narrow = ui.available_width() < NARROW;
        self.top_bar(ui, narrow);
        self.transfers_panel(ui);
        if !narrow {
            self.sidebar(ui);
        }
        let p = theme::current(ui.ctx());
        egui::CentralPanel::no_frame().frame(Frame::new().fill(p.background)).show(ui, |ui| {
            ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| {
                let side = if narrow { 12 } else { 20 };
                Frame::new().inner_margin(Margin { left: side, right: side, top: 4, bottom: 24 }).show(ui, |ui| {
                    let width = ui.available_width().min(860.0);
                    let margin = ((ui.available_width() - width) / 2.0).max(0.0);
                    ui.horizontal(|ui| {
                        ui.add_space(margin);
                        ui.vertical(|ui| {
                            ui.set_width(width);
                            self.composer(ui);
                            self.feed(ui);
                        });
                    });
                });
            });
        });
    }

    fn dialogs(&mut self, ctx: &egui::Context) {
        let Some(mut dialog) = self.dialog.take() else {
            return;
        };
        let p = theme::current(ctx);
        let mut keep = true;
        let modal = egui::Modal::new(Id::unique("dialog"))
            .frame(Frame::new().fill(p.surface).corner_radius(CornerRadius::same(14)).inner_margin(Margin::same(22)).stroke(Stroke::new(1.0, p.border)))
            .show(ctx, |ui| {
                let width = 400.0_f32.min(ctx.content_rect().width() - 64.0);
                ui.set_width(width);
                match &mut dialog {
                    Dialog::Settings => keep = self.settings_dialog(ui, &p),
                    Dialog::NewFolder { name, parent, busy, error } => {
                        ui.label(RichText::new("Nova pasta").strong().size(18.0));
                        ui.add_space(6.0);
                        let field = ui.add(TextEdit::singleline(name).hint_text("Nome da pasta").desired_width(f32::INFINITY).margin(Margin::symmetric(10, 7)));
                        if !*busy && name.is_empty() {
                            field.request_focus();
                        }
                        ui.add_space(4.0);
                        ui.label(RichText::new("Dentro de").color(p.muted).size(12.5));
                        let current = parent
                            .as_ref()
                            .and_then(|id| self.folders.iter().find(|folder| &folder.id == id))
                            .map(|folder| folder.path.clone())
                            .unwrap_or_else(|| "Nenhuma (pasta principal)".to_string());
                        egui::ComboBox::from_id_salt("parent").selected_text(current).width(ui.available_width()).truncate().show_ui(ui, |ui| {
                            ui.selectable_value(parent, None, "Nenhuma (pasta principal)");
                            for folder in self.folders.iter().filter(|folder| !folder.locked()) {
                                ui.selectable_value(parent, Some(folder.id.clone()), folder.path.clone());
                            }
                        });
                        if let Some(error) = error {
                            ui.label(RichText::new(error.as_str()).color(theme::DANGER));
                        }
                        ui.add_space(10.0);
                        let enter = field.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter));
                        ui.horizontal(|ui| {
                            let ready = !*busy && !name.trim().is_empty();
                            if (widgets::primary(ui, "Criar pasta", ready).clicked() || enter) && ready {
                                *busy = true;
                                *error = None;
                                let mut arguments = args(&["mkdir", "--json"]);
                                if let Some(parent) = parent {
                                    arguments.push("-p".to_string());
                                    arguments.push(format!("#{parent}"));
                                }
                                arguments.push("--".to_string());
                                arguments.push(name.trim().to_string());
                                let id = self.runner.run(arguments, None);
                                self.jobs.insert(id, Job::Mkdir);
                            }
                            if widgets::secondary(ui, "Cancelar").clicked() {
                                keep = false;
                            }
                            if *busy {
                                ui.spinner();
                            }
                        });
                    }
                    Dialog::Pin { pin, busy, error } => {
                        ui.label(RichText::new("Pastas seguras").strong().size(18.0));
                        ui.label(RichText::new("Digite o PIN de 4 dígitos do celular. Ele fica só na memória deste app até você fechá-lo.").color(p.muted).size(13.0));
                        ui.add_space(6.0);
                        let field = ui.add(TextEdit::singleline(pin).password(true).hint_text("PIN").char_limit(4).desired_width(120.0).font(FontId::monospace(20.0)).margin(Margin::symmetric(10, 7)));
                        if !*busy && pin.is_empty() {
                            field.request_focus();
                        }
                        if let Some(error) = error {
                            ui.label(RichText::new(error.as_str()).color(theme::DANGER));
                        }
                        ui.add_space(10.0);
                        let valid = pin.len() == 4 && pin.chars().all(|c| c.is_ascii_digit());
                        let enter = field.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter));
                        ui.horizontal(|ui| {
                            let ready = valid && !*busy;
                            if (widgets::primary(ui, &format!("{} Desbloquear", icon::LOCK_SIMPLE_OPEN), ready).clicked() || enter) && ready {
                                *busy = true;
                                *error = None;
                                self.runner.set_pin(Some(pin.clone()));
                                let id = self.runner.run(args(&["folders", "--json"]), None);
                                self.jobs.insert(id, Job::Unlock);
                            }
                            if widgets::secondary(ui, "Cancelar").clicked() {
                                keep = false;
                            }
                            if *busy {
                                ui.spinner();
                            }
                        });
                    }
                    Dialog::ConfirmDelete { message, label } => {
                        ui.label(RichText::new("Apagar este item?").strong().size(18.0));
                        ui.add(egui::Label::new(RichText::new(label.as_str()).color(p.muted)).truncate());
                        ui.label(RichText::new("Ele some do servidor e do celular também.").color(p.muted).size(13.0));
                        ui.add_space(10.0);
                        ui.horizontal(|ui| {
                            if widgets::danger(ui, &format!("{} Apagar", icon::TRASH)).clicked() {
                                self.deleting.insert(message.clone());
                                let mut arguments = args(&["rm", "--json", "--message"]);
                                arguments.push(message.clone());
                                let id = self.runner.run(arguments, None);
                                self.jobs.insert(id, Job::Delete(message.clone()));
                                keep = false;
                            }
                            if widgets::secondary(ui, "Cancelar").clicked() {
                                keep = false;
                            }
                        });
                    }
                }
            });
        if modal.should_close() {
            keep = false;
        }
        if keep && self.dialog.is_none() {
            self.dialog = Some(dialog);
        } else if !keep && matches!(dialog, Dialog::Settings) {
            self.settings.save();
        }
    }

    fn settings_dialog(&mut self, ui: &mut Ui, p: &Palette) -> bool {
        let mut keep = true;
        ui.label(RichText::new("Ajustes").strong().size(18.0));
        ui.add_space(8.0);
        ui.label(RichText::new("Pasta de downloads").color(p.muted).size(12.5));
        ui.horizontal(|ui| {
            let width = ui.available_width() - 110.0;
            ui.add(TextEdit::singleline(&mut self.settings.download_dir).desired_width(width.max(80.0)).margin(Margin::symmetric(10, 7)));
            if widgets::secondary(ui, "Escolher…").clicked() {
                self.runner.pick(Pick::DownloadDir, Some(self.download_dir()));
            }
        });
        ui.add_space(6.0);
        ui.label(RichText::new("Tema").color(p.muted).size(12.5));
        let before = self.settings.theme;
        ui.horizontal(|ui| {
            ui.selectable_value(&mut self.settings.theme, ThemeChoice::System, format!("{} Sistema", icon::DESKTOP));
            ui.selectable_value(&mut self.settings.theme, ThemeChoice::Light, format!("{} Claro", icon::SUN));
            ui.selectable_value(&mut self.settings.theme, ThemeChoice::Dark, format!("{} Escuro", icon::MOON));
        });
        if self.settings.theme != before {
            ui.ctx().set_theme(self.settings.theme.preference());
        }
        ui.add_space(6.0);
        ui.checkbox(&mut self.settings.auto_refresh, "Atualizar a lista sozinho a cada 20 segundos");
        ui.add_space(6.0);
        ui.label(RichText::new("Pasta padrão (usada pelo CLI e pela extensão)").color(p.muted).size(12.5));
        let current = self.status.as_ref().map(|status| status.default_folder.clone()).unwrap_or_default();
        let mut chosen = current.clone();
        egui::ComboBox::from_id_salt("default-folder").selected_text(current.clone()).width(ui.available_width()).truncate().show_ui(ui, |ui| {
            for folder in self.folders.iter().filter(|folder| !folder.locked() && !folder.is_secure) {
                ui.selectable_value(&mut chosen, folder.path.clone(), folder.path.clone());
            }
        });
        if chosen != current {
            let mut arguments = args(&["config", "--default-folder"]);
            arguments.push(chosen);
            let id = self.runner.run(arguments, None);
            self.jobs.insert(id, Job::DefaultFolder);
        }
        ui.add_space(10.0);
        ui.separator();
        if let Some(status) = &self.status {
            egui::Grid::new("about").num_columns(2).spacing([12.0, 6.0]).show(ui, |ui| {
                ui.label(RichText::new("Servidor").color(p.muted).size(12.5));
                ui.add(egui::Label::new(status.server.clone().unwrap_or_default()).truncate());
                ui.end_row();
                ui.label(RichText::new("Chave").color(p.muted).size(12.5));
                ui.label(RichText::new(status.key.clone().unwrap_or_default()).monospace().size(12.5));
                ui.end_row();
            });
        }
        ui.add_space(12.0);
        ui.horizontal(|ui| {
            if widgets::primary(ui, "Fechar", true).clicked() {
                keep = false;
            }
            if widgets::danger(ui, &format!("{} Sair da conta", icon::SIGN_OUT)).clicked() {
                let id = self.runner.run(args(&["logout", "--json"]), None);
                self.jobs.insert(id, Job::Logout);
                keep = false;
            }
        });
        keep
    }

    fn toasts(&mut self, ctx: &egui::Context) {
        self.toasts.retain(|toast| toast.created.elapsed() < Duration::from_secs(if toast.tone == Tone::Error { 9 } else { 5 }));
        if self.toasts.is_empty() {
            return;
        }
        let p = theme::current(ctx);
        let bottom = if self.transfers.is_empty() { 18.0 } else if self.transfers_open { 80.0 } else { 60.0 };
        let mut dismiss = None;
        let mut open_dir = None;
        egui::Area::new(Id::unique("toasts"))
            .anchor(Align2::RIGHT_BOTTOM, Vec2::new(-18.0, -bottom))
            .order(Order::Tooltip)
            .show(ctx, |ui| {
                let width = 340.0_f32.min(ctx.content_rect().width() - 36.0);
                ui.set_max_width(width);
                for (index, toast) in self.toasts.iter().enumerate().rev() {
                    let (glyph, color) = match toast.tone {
                        Tone::Info => (icon::INFO, p.muted),
                        Tone::Success => (icon::CHECK_CIRCLE, theme::SUCCESS),
                        Tone::Error => (icon::WARNING_CIRCLE, theme::DANGER),
                    };
                    Frame::new()
                        .fill(p.raised)
                        .stroke(Stroke::new(1.0, p.border))
                        .corner_radius(CornerRadius::same(10))
                        .inner_margin(Margin::symmetric(12, 10))
                        .shadow(ctx.global_style().visuals.popup_shadow)
                        .show(ui, |ui| {
                            ui.set_width(width - 24.0);
                            ui.horizontal(|ui| {
                                ui.label(RichText::new(glyph).color(color).size(17.0));
                                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                                    if widgets::icon_button(ui, icon::X, "Fechar").clicked() {
                                        dismiss = Some(index);
                                    }
                                    if let Some(path) = &toast.open {
                                        if ui.add(egui::Label::new(RichText::new("Abrir pasta").color(p.accent).strong()).sense(Sense::click())).clicked() {
                                            open_dir = Some(path.clone());
                                            dismiss = Some(index);
                                        }
                                    }
                                    ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                                        ui.add(egui::Label::new(RichText::new(&toast.text).size(13.5)).wrap());
                                    });
                                });
                            });
                        });
                    ui.add_space(6.0);
                }
            });
        if let Some(index) = dismiss {
            self.toasts.remove(index);
        }
        if let Some(dir) = open_dir {
            let _ = open::that_detached(dir);
        }
        ctx.request_repaint_after(Duration::from_millis(500));
    }
}

enum Action {
    Download(Vec<String>, String),
    Open(String, String),
    CopyText(String),
    CopyFiles(String),
    Link(String),
    AskDelete(String, String),
    Toggle(String),
    More,
}

fn folder_combo(ui: &mut Ui, folders: &[Folder], current: &str, choice: &mut Option<String>) {
    egui::ComboBox::from_id_salt("folder-combo")
        .selected_text(RichText::new(current).strong())
        .width(ui.available_width().min(220.0))
        .truncate()
        .show_ui(ui, |ui| {
            for folder in folders.iter().filter(|folder| !folder.locked()) {
                ui.selectable_value(choice, Some(folder.id.clone()), folder.path.clone());
            }
        });
}

fn folder_row(ui: &mut Ui, p: &Palette, folder: &Folder, selected: bool) -> egui::Response {
    let (rect, response) = ui.allocate_exact_size(Vec2::new(ui.available_width(), 34.0), Sense::click());
    if ui.is_rect_visible(rect) {
        let fill = if selected {
            p.accent_soft
        } else if response.hovered() {
            p.raised
        } else {
            Color32::TRANSPARENT
        };
        ui.painter().rect_filled(rect, CornerRadius::same(8), fill);
        let indent = (folder.depth() as f32 * 14.0).min(70.0);
        let glyph = if folder.locked() {
            icon::LOCK_SIMPLE
        } else if folder.is_secure {
            icon::SHIELD_CHECK
        } else if selected {
            icon::FOLDER_OPEN
        } else {
            icon::FOLDER_SIMPLE
        };
        let color = if selected { p.accent } else { p.muted };
        ui.painter().text(rect.left_center() + Vec2::new(12.0 + indent, 0.0), Align2::LEFT_CENTER, glyph, FontId::proportional(16.0), color);
        let count = folder.files.to_string();
        let count_width = if folder.files > 0 {
            ui.painter().text(rect.right_center() - Vec2::new(10.0, 0.0), Align2::RIGHT_CENTER, &count, FontId::proportional(12.0), p.muted).width()
        } else {
            0.0
        };
        let left = rect.left() + 36.0 + indent;
        let right = rect.right() - 16.0 - count_width;
        if right > left {
            let text_rect = egui::Rect::from_min_max(egui::pos2(left, rect.top()), egui::pos2(right, rect.bottom()));
            let mut child = ui.new_child(UiBuilder::new().max_rect(text_rect).layout(Layout::left_to_right(Align::Center)));
            let text = RichText::new(folder.label()).color(if selected { p.text } else if folder.locked() { p.muted } else { p.text });
            child.add(egui::Label::new(if selected { text.strong() } else { text }).truncate().selectable(false));
        }
    }
    let tip = if folder.locked() { "Pasta segura: clique para desbloquear com o PIN".to_string() } else { folder.path.clone() };
    response.on_hover_text(tip).on_hover_cursor(egui::CursorIcon::PointingHand)
}

fn staged_chip(ui: &mut Ui, p: &Palette, path: &Path) -> bool {
    let mut remove = false;
    let is_dir = path.is_dir();
    let size = if is_dir { String::new() } else { std::fs::metadata(path).map(|meta| format_bytes(meta.len() as f64)).unwrap_or_default() };
    let kind = if is_dir { "folder".to_string() } else { relay_core::kind::classify_file(&file_name(path), None).to_string() };
    Frame::new().fill(p.raised).corner_radius(CornerRadius::same(8)).inner_margin(Margin { left: 8, right: 2, top: 2, bottom: 2 }).show(ui, |ui| {
        ui.set_max_width(260.0_f32.min(ui.available_width()));
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            let glyph = if is_dir { icon::FOLDER_SIMPLE } else { widgets::kind_icon(&kind) };
            ui.label(RichText::new(glyph).color(if is_dir { p.accent } else { widgets::kind_color(&kind) }));
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                if widgets::icon_button(ui, icon::X, "Remover").clicked() {
                    remove = true;
                }
                if !size.is_empty() {
                    ui.label(RichText::new(&size).color(p.muted).size(12.0));
                }
                ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
                    ui.add(egui::Label::new(RichText::new(file_name(path)).size(13.0)).truncate());
                });
            });
        });
    });
    remove
}

fn message_card(ui: &mut Ui, p: &Palette, message: &Message, expanded: bool, deleting: bool, actions: &mut Vec<Action>) {
    widgets::card(p).inner_margin(Margin::symmetric(14, 12)).show(ui, |ui| {
        ui.set_width(ui.available_width());
        if deleting {
            ui.set_opacity(0.45);
        }
        for file in &message.files {
            egui::Sides::new().shrink_left().truncate().height(40.0).show(
                ui,
                |ui| {
                    widgets::badge(ui, widgets::kind_icon(&file.kind), widgets::kind_color(&file.kind), 36.0);
                    ui.vertical(|ui| {
                        ui.spacing_mut().item_spacing.y = 1.0;
                        ui.add(egui::Label::new(RichText::new(file.label()).strong()).truncate());
                        ui.label(RichText::new(format_bytes(file.size)).color(p.muted).size(12.0));
                    });
                },
                |ui| {
                    if file.name.is_some() {
                        if widgets::icon_button(ui, icon::DOWNLOAD_SIMPLE, "Baixar para a pasta de downloads").clicked() {
                            actions.push(Action::Download(vec![file.id.clone()], file.label().to_string()));
                        }
                        if widgets::icon_button(ui, icon::ARROW_SQUARE_OUT, "Abrir").clicked() {
                            actions.push(Action::Open(file.id.clone(), format!("Abrindo {}", file.label())));
                        }
                    }
                },
            );
        }
        if let Some(body) = message.body() {
            if !message.files.is_empty() {
                ui.add_space(2.0);
            }
            let long = body.chars().count() > 420 || body.lines().count() > 8;
            let shown = if long && !expanded {
                let mut cut: String = body.lines().take(8).collect::<Vec<_>>().join("\n").chars().take(420).collect();
                cut.push('…');
                cut
            } else {
                body.clone()
            };
            ui.add(egui::Label::new(RichText::new(shown).size(14.5)).wrap().selectable(true));
            if long && ui.add(egui::Label::new(RichText::new(if expanded { "Mostrar menos" } else { "Mostrar tudo" }).color(p.accent).size(12.5)).sense(Sense::click())).clicked() {
                actions.push(Action::Toggle(message.id.clone()));
            }
        } else if message.files.is_empty() {
            ui.label(RichText::new("Conteúdo protegido").color(p.muted).italics());
        }
        ui.add_space(2.0);
        egui::Sides::new().shrink_left().truncate().height(28.0).show(
            ui,
            |ui| {
                ui.add(egui::Label::new(RichText::new(format_date(message.created_at.as_deref())).color(p.muted).size(12.0)).truncate());
            },
            |ui| {
                let label = message
                    .files
                    .first()
                    .map(|file| file.label().to_string())
                    .or_else(|| message.body().map(|body| body.chars().take(60).collect()))
                    .unwrap_or_default();
                if widgets::icon_button(ui, icon::TRASH, "Apagar").clicked() && !deleting {
                    actions.push(Action::AskDelete(message.id.clone(), label));
                }
                let readable = message.files.iter().all(|file| file.name.is_some());
                if !message.files.is_empty() && readable {
                    if widgets::icon_button(ui, icon::LINK_SIMPLE, "Criar link público de 5 minutos").clicked() {
                        actions.push(Action::Link(message.id.clone()));
                    }
                    if widgets::icon_button(ui, icon::CLIPBOARD, "Copiar arquivo para a área de transferência").clicked() {
                        actions.push(Action::CopyFiles(message.id.clone()));
                    }
                    if message.files.len() > 1 && widgets::icon_button(ui, icon::DOWNLOAD_SIMPLE, "Baixar todos").clicked() {
                        actions.push(Action::Download(message.files.iter().map(|file| file.id.clone()).collect(), format!("{} arquivos", message.files.len())));
                    }
                }
                if let Some(body) = message.body() {
                    if widgets::icon_button(ui, icon::COPY, "Copiar texto").clicked() {
                        actions.push(Action::CopyText(body));
                    }
                }
            },
        );
    });
}

impl eframe::App for RelayApp {
    fn ui(&mut self, ui: &mut Ui, _frame: &mut eframe::Frame) {
        let ctx = ui.ctx().clone();
        self.poll(&ctx);
        self.handle_drops(&ctx);
        match self.screen {
            Screen::Main => self.screen_main(ui),
            _ => {
                let p = theme::current(&ctx);
                egui::CentralPanel::no_frame().frame(Frame::new().fill(p.background)).show(ui, |ui| {
                    ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| match self.screen {
                        Screen::Checking => self.screen_checking(ui),
                        Screen::MissingCli => self.screen_missing(ui),
                        Screen::Login => self.screen_login(ui),
                        Screen::Pair => self.screen_pair(ui),
                        Screen::Main => {}
                    });
                });
            }
        }
        self.dialogs(&ctx);
        self.toasts(&ctx);
        if self.screen == Screen::Main && self.settings.auto_refresh {
            if self.last_refresh.elapsed() > REFRESH_EVERY && self.dialog.is_none() {
                self.refresh();
            }
            ctx.request_repaint_after(REFRESH_EVERY);
        }
    }

    fn on_exit(&mut self, _gl: Option<&eframe::glow::Context>) {
        self.settings.save();
        self.stop_pair();
    }
}
