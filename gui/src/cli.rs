use std::collections::HashMap;
use std::io::{BufRead, BufReader, Read, Write};
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::mpsc::Sender;
use std::sync::{Arc, Mutex};
use std::thread;

use eframe::egui;
use serde_json::Value;

pub type JobId = u64;

pub enum Event {
    Progress { job: JobId, name: String, done: u64, total: u64, files: bool },
    Saved { job: JobId, name: String, path: Option<PathBuf> },
    Line { job: JobId, value: Value },
    Finished { job: JobId, result: Result<Value, String> },
    Picked { purpose: Pick, paths: Vec<PathBuf> },
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Pick {
    Files,
    Folder,
    DownloadDir,
}

#[derive(Clone)]
pub struct Runner {
    program: Option<Vec<String>>,
    sender: Sender<Event>,
    ctx: egui::Context,
    next: Arc<Mutex<JobId>>,
    pids: Arc<Mutex<HashMap<JobId, u32>>>,
    pin: Arc<Mutex<Option<String>>>,
}

fn executable(path: &Path) -> bool {
    path.is_file()
}

fn find_in_path(name: &str) -> Option<PathBuf> {
    let paths = std::env::var_os("PATH")?;
    std::env::split_paths(&paths).map(|dir| dir.join(name)).find(|candidate| executable(candidate))
}

fn bundled(program: &Path) -> Option<Vec<String>> {
    let program = program.canonicalize().ok()?;
    let root = program.parent()?.parent()?;
    let parts = [root.join("node/bin/node"), root.join("relay.mjs")];
    parts.iter().all(|part| executable(part)).then(|| parts.iter().map(|part| part.to_string_lossy().to_string()).collect())
}

fn installed() -> Option<PathBuf> {
    find_in_path("relay").or_else(|| {
        let home = std::env::var_os("HOME")?;
        let local = PathBuf::from(home).join(".local/bin/relay");
        executable(&local).then_some(local)
    })
}

pub fn locate() -> Option<Vec<String>> {
    choose(
        std::env::var_os("RELAY_BIN").map(PathBuf::from),
        std::env::current_exe().ok().as_deref().and_then(bundled),
        installed,
    )
}

fn choose(
    requested: Option<PathBuf>,
    bundled: Option<Vec<String>>,
    installed: impl FnOnce() -> Option<PathBuf>,
) -> Option<Vec<String>> {
    match requested.filter(|path| executable(path)) {
        Some(path) => Some(launch(&path)),
        None => bundled.or_else(|| installed().map(|path| launch(&path))),
    }
}

fn launch(found: &Path) -> Vec<String> {
    let text = found.to_string_lossy().to_string();
    if text.ends_with(".mjs") || text.ends_with(".js") {
        vec!["node".to_string(), text]
    } else {
        vec![text]
    }
}

impl Runner {
    pub fn new(sender: Sender<Event>, ctx: egui::Context) -> Self {
        Self {
            program: locate(),
            sender,
            ctx,
            next: Arc::new(Mutex::new(0)),
            pids: Arc::new(Mutex::new(HashMap::new())),
            pin: Arc::new(Mutex::new(None)),
        }
    }

    pub fn available(&self) -> bool {
        self.program.is_some()
    }

    pub fn set_pin(&self, pin: Option<String>) {
        *self.pin.lock().expect("pin") = pin;
    }

    pub fn has_pin(&self) -> bool {
        self.pin.lock().expect("pin").is_some()
    }

    pub fn cancel(&self, job: JobId) {
        if let Some(pid) = self.pids.lock().expect("pids").get(&job).copied() {
            let _ = Command::new("kill").arg("-TERM").arg(pid.to_string()).status();
        }
    }

    pub fn pick(&self, purpose: Pick, start: Option<PathBuf>) {
        let sender = self.sender.clone();
        let ctx = self.ctx.clone();
        thread::spawn(move || {
            let mut dialog = rfd::FileDialog::new();
            if let Some(start) = start.filter(|dir| dir.is_dir()) {
                dialog = dialog.set_directory(start);
            }
            let paths = match purpose {
                Pick::Files => dialog.set_title("Escolher arquivos para enviar").pick_files().unwrap_or_default(),
                Pick::Folder => dialog.set_title("Escolher pastas para enviar").pick_folders().unwrap_or_default(),
                Pick::DownloadDir => dialog.set_title("Pasta de downloads").pick_folder().into_iter().collect(),
            };
            let _ = sender.send(Event::Picked { purpose, paths });
            ctx.request_repaint();
        });
    }

    pub fn run(&self, args: Vec<String>, stdin: Option<String>) -> JobId {
        let job = {
            let mut next = self.next.lock().expect("next");
            *next += 1;
            *next
        };
        let sender = self.sender.clone();
        let ctx = self.ctx.clone();
        let pids = self.pids.clone();
        let program = self.program.clone();
        let pin = self.pin.lock().expect("pin").clone();
        thread::spawn(move || {
            let result = match program {
                Some(program) => execute(job, &program, &args, stdin, pin, &sender, &ctx, &pids),
                None => Err("O comando relay não foi encontrado.".to_string()),
            };
            pids.lock().expect("pids").remove(&job);
            let _ = sender.send(Event::Finished { job, result });
            ctx.request_repaint();
        });
        job
    }
}

#[allow(clippy::too_many_arguments)]
fn execute(
    job: JobId,
    program: &[String],
    args: &[String],
    stdin: Option<String>,
    pin: Option<String>,
    sender: &Sender<Event>,
    ctx: &egui::Context,
    pids: &Arc<Mutex<HashMap<JobId, u32>>>,
) -> Result<Value, String> {
    let mut command = Command::new(&program[0]);
    command
        .args(&program[1..])
        .args(args)
        .env("RELAY_PROGRESS", "json")
        .env_remove("RELAY_PIN")
        .stdin(if stdin.is_some() { Stdio::piped() } else { Stdio::null() })
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());
    if let Some(pin) = pin {
        command.env("RELAY_PIN", pin);
    }
    let mut child = command.spawn().map_err(|error| format!("Não foi possível executar o relay: {error}"))?;
    pids.lock().expect("pids").insert(job, child.id());
    if let Some(text) = stdin {
        if let Some(mut input) = child.stdin.take() {
            let _ = input.write_all(text.as_bytes());
        }
    }
    let stderr = child.stderr.take().expect("stderr");
    let errors = {
        let sender = sender.clone();
        let ctx = ctx.clone();
        thread::spawn(move || {
            let mut failure: Option<String> = None;
            let mut last_plain: Option<String> = None;
            for line in BufReader::new(stderr).lines().map_while(Result::ok) {
                let trimmed = line.trim();
                if trimmed.is_empty() {
                    continue;
                }
                match serde_json::from_str::<Value>(trimmed) {
                    Ok(value) if value.get("event").is_some() => {
                        let name = value["name"].as_str().unwrap_or_default().to_string();
                        match value["event"].as_str() {
                            Some("progress") => {
                                let _ = sender.send(Event::Progress {
                                    job,
                                    name,
                                    done: value["done"].as_u64().unwrap_or(0),
                                    total: value["total"].as_u64().unwrap_or(0),
                                    files: value["unit"].as_str() == Some("files"),
                                });
                            }
                            Some("done") => {
                                let path = value["path"].as_str().map(PathBuf::from);
                                let _ = sender.send(Event::Saved { job, name, path });
                            }
                            Some("error") => failure = value["message"].as_str().map(str::to_string),
                            _ => {}
                        }
                        ctx.request_repaint();
                    }
                    _ => last_plain = Some(trimmed.trim_start_matches('✗').trim().to_string()),
                }
            }
            failure.or(last_plain)
        })
    };
    let mut stdout = BufReader::new(child.stdout.take().expect("stdout"));
    let mut collected = String::new();
    let mut lines = Vec::new();
    let mut buffer = String::new();
    loop {
        buffer.clear();
        match stdout.read_line(&mut buffer) {
            Ok(0) | Err(_) => break,
            Ok(_) => {
                collected.push_str(&buffer);
                if let Ok(value) = serde_json::from_str::<Value>(buffer.trim()) {
                    if buffer.trim().starts_with('{') {
                        let _ = sender.send(Event::Line { job, value: value.clone() });
                        ctx.request_repaint();
                    }
                    lines.push(value);
                }
            }
        }
    }
    let _ = stdout.read_to_string(&mut collected);
    let status = child.wait().map_err(|error| error.to_string())?;
    let failure = errors.join().ok().flatten();
    if !status.success() {
        return Err(failure.unwrap_or_else(|| "O relay terminou com erro.".to_string()));
    }
    let text = collected.trim();
    if text.is_empty() {
        return Ok(Value::Null);
    }
    Ok(serde_json::from_str(text).unwrap_or(Value::Array(lines)))
}

#[cfg(test)]
mod tests {
    use std::fs;

    use super::*;

    struct Folder(PathBuf);

    impl Folder {
        fn new(name: &str) -> Self {
            let path = std::env::temp_dir().join(format!("relay-desktop-{name}-{}", std::process::id()));
            let _ = fs::remove_dir_all(&path);
            fs::create_dir_all(&path).unwrap();
            Self(path.canonicalize().unwrap())
        }

        fn file(&self, name: &str) -> PathBuf {
            let path = self.0.join(name);
            fs::create_dir_all(path.parent().unwrap()).unwrap();
            fs::write(&path, "").unwrap();
            path
        }
    }

    impl Drop for Folder {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    fn texts(paths: &[&Path]) -> Vec<String> {
        paths.iter().map(|path| path.to_string_lossy().to_string()).collect()
    }

    #[cfg(unix)]
    #[test]
    fn finds_the_bundled_cli_through_links() {
        let folder = Folder::new("links");
        let program = folder.file("versions/1/bin/relay-desktop");
        let node = folder.file("versions/1/node/bin/node");
        let script = folder.file("versions/1/relay.mjs");
        std::os::unix::fs::symlink("versions/1", folder.0.join("current")).unwrap();
        let link = folder.0.join("relay-desktop");
        std::os::unix::fs::symlink(folder.0.join("current/bin/relay-desktop"), &link).unwrap();

        assert_eq!(bundled(&program), Some(texts(&[&node, &script])));
        assert_eq!(bundled(&link), Some(texts(&[&node, &script])));
    }

    #[test]
    fn ignores_an_incomplete_bundle() {
        let folder = Folder::new("incomplete");
        let program = folder.file("bin/relay-desktop");
        assert_eq!(bundled(&program), None);
        folder.file("relay.mjs");
        assert_eq!(bundled(&program), None);
    }

    #[test]
    fn prefers_the_requested_cli_then_the_bundled_then_the_installed() {
        let folder = Folder::new("order");
        let requested = folder.file("custom/relay");
        let installed = folder.file("installed/relay");
        let bundle = texts(&[Path::new("node"), Path::new("relay.mjs")]);

        assert_eq!(choose(Some(requested.clone()), Some(bundle.clone()), || None), Some(texts(&[&requested])));
        assert_eq!(choose(Some(folder.0.join("missing")), Some(bundle.clone()), || None), Some(bundle));
        assert_eq!(choose(None, None, || Some(installed.clone())), Some(texts(&[&installed])));
        assert_eq!(choose(None, None, || None), None);
    }

    #[test]
    fn runs_a_script_with_node() {
        assert_eq!(launch(Path::new("/opt/relay.mjs")), ["node", "/opt/relay.mjs"]);
    }
}
