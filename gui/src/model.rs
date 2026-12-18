use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct Connection {
    #[serde(default)]
    pub error: Option<String>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct Status {
    pub server: Option<String>,
    pub logged_in: bool,
    pub key: Option<String>,
    pub default_folder: String,
    pub connection: Option<Connection>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Folder {
    pub id: String,
    pub name: Option<String>,
    pub path: String,
    pub is_secure: bool,
    pub files: u64,
}

impl Folder {
    pub fn reference(&self) -> String {
        format!("#{}", self.id)
    }

    pub fn depth(&self) -> usize {
        self.path.matches('/').count()
    }

    pub fn label(&self) -> &str {
        self.name.as_deref().unwrap_or("Pasta segura")
    }

    pub fn locked(&self) -> bool {
        self.name.is_none()
    }
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FileItem {
    pub id: String,
    pub name: Option<String>,
    pub size: f64,
    pub kind: String,
}

impl FileItem {
    pub fn label(&self) -> &str {
        self.name.as_deref().unwrap_or("Arquivo protegido")
    }
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ListItem {
    pub text: Option<String>,
    pub checked: bool,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Message {
    pub id: String,
    pub text: Option<String>,
    pub created_at: Option<String>,
    #[serde(default)]
    pub files: Vec<FileItem>,
    #[serde(default)]
    pub list_items: Vec<ListItem>,
}

impl Message {
    pub fn body(&self) -> Option<String> {
        if let Some(text) = self.text.as_deref().map(str::trim).filter(|text| !text.is_empty()) {
            return Some(text.to_string());
        }
        if self.list_items.is_empty() {
            return None;
        }
        Some(
            self.list_items
                .iter()
                .map(|item| format!("{} {}", if item.checked { egui_phosphor::regular::CHECK_SQUARE } else { egui_phosphor::regular::SQUARE }, item.text.as_deref().unwrap_or("")))
                .collect::<Vec<_>>()
                .join("\n"),
        )
    }

    pub fn matches(&self, query: &str) -> bool {
        if query.is_empty() {
            return true;
        }
        let query = query.to_lowercase();
        self.body().is_some_and(|text| text.to_lowercase().contains(&query))
            || self.files.iter().any(|file| file.label().to_lowercase().contains(&query))
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum ThemeChoice {
    #[default]
    System,
    Light,
    Dark,
}

impl ThemeChoice {
    pub fn preference(self) -> eframe::egui::ThemePreference {
        match self {
            Self::System => eframe::egui::ThemePreference::System,
            Self::Light => eframe::egui::ThemePreference::Light,
            Self::Dark => eframe::egui::ThemePreference::Dark,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Settings {
    pub download_dir: String,
    #[serde(default)]
    pub theme: ThemeChoice,
    pub auto_refresh: bool,
    pub last_folder: Option<String>,
}

impl Default for Settings {
    fn default() -> Self {
        Self { download_dir: default_download_dir(), theme: ThemeChoice::System, auto_refresh: true, last_folder: None }
    }
}

fn home() -> std::path::PathBuf {
    std::env::var_os("HOME").map(Into::into).unwrap_or_else(|| ".".into())
}

fn default_download_dir() -> String {
    let base = std::process::Command::new("xdg-user-dir")
        .arg("DOWNLOAD")
        .output()
        .ok()
        .and_then(|output| String::from_utf8(output.stdout).ok())
        .map(|text| text.trim().to_string())
        .filter(|text| !text.is_empty())
        .map(std::path::PathBuf::from)
        .unwrap_or_else(|| home().join("Downloads"));
    base.join("Relay").to_string_lossy().to_string()
}

pub fn config_dir() -> std::path::PathBuf {
    if let Some(dir) = std::env::var_os("RELAY_CONFIG_DIR") {
        return dir.into();
    }
    std::env::var_os("XDG_CONFIG_HOME")
        .map(std::path::PathBuf::from)
        .unwrap_or_else(|| home().join(".config"))
        .join("relay")
}

pub fn cache_dir() -> std::path::PathBuf {
    std::env::var_os("XDG_CACHE_HOME")
        .map(std::path::PathBuf::from)
        .unwrap_or_else(|| home().join(".cache"))
        .join("relay")
        .join("desktop")
}

impl Settings {
    fn path() -> std::path::PathBuf {
        config_dir().join("desktop.json")
    }

    pub fn load() -> Self {
        std::fs::read_to_string(Self::path())
            .ok()
            .and_then(|text| serde_json::from_str(&text).ok())
            .unwrap_or_default()
    }

    pub fn save(&self) {
        let path = Self::path();
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        if let Ok(text) = serde_json::to_string_pretty(self) {
            let temporary = path.with_extension("json.tmp");
            if std::fs::write(&temporary, text).is_ok() {
                let _ = std::fs::rename(temporary, path);
            }
        }
    }
}

pub fn format_bytes(bytes: f64) -> String {
    relay_core::kind::format_bytes(bytes)
}

pub fn format_date(value: Option<&str>) -> String {
    use chrono::{DateTime, Local};
    let Some(date) = value.and_then(|text| DateTime::parse_from_rfc3339(text).ok()) else {
        return String::new();
    };
    let local = date.with_timezone(&Local);
    let today = Local::now().date_naive();
    let day = local.date_naive();
    let time = local.format("%H:%M");
    if day == today {
        format!("Hoje, {time}")
    } else if today.pred_opt() == Some(day) {
        format!("Ontem, {time}")
    } else {
        local.format("%d/%m/%Y, %H:%M").to_string()
    }
}
