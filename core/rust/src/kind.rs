const MIME_BY_EXTENSION: &[(&str, &str)] = &[
    ("png", "image/png"), ("jpg", "image/jpeg"), ("jpeg", "image/jpeg"), ("gif", "image/gif"), ("webp", "image/webp"),
    ("heic", "image/heic"), ("bmp", "image/bmp"), ("svg", "image/svg+xml"), ("avif", "image/avif"),
    ("mp4", "video/mp4"), ("mkv", "video/x-matroska"), ("webm", "video/webm"), ("mov", "video/quicktime"),
    ("avi", "video/x-msvideo"), ("3gp", "video/3gpp"),
    ("mp3", "audio/mpeg"), ("m4a", "audio/mp4"), ("ogg", "audio/ogg"), ("opus", "audio/opus"), ("wav", "audio/wav"),
    ("flac", "audio/flac"), ("aac", "audio/aac"),
    ("pdf", "application/pdf"), ("zip", "application/zip"), ("rar", "application/vnd.rar"),
    ("7z", "application/x-7z-compressed"), ("tar", "application/x-tar"), ("gz", "application/gzip"),
    ("txt", "text/plain"), ("md", "text/markdown"), ("csv", "text/csv"), ("log", "text/plain"),
    ("json", "application/json"), ("xml", "application/xml"), ("html", "text/html"), ("css", "text/css"),
    ("js", "text/javascript"), ("ts", "text/plain"), ("kt", "text/plain"), ("java", "text/plain"),
    ("py", "text/x-python"), ("php", "text/plain"), ("sql", "text/plain"),
    ("doc", "application/msword"),
    ("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ("xls", "application/vnd.ms-excel"),
    ("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ("ppt", "application/vnd.ms-powerpoint"),
    ("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    ("odt", "application/vnd.oasis.opendocument.text"), ("ods", "application/vnd.oasis.opendocument.spreadsheet"),
    ("odp", "application/vnd.oasis.opendocument.presentation"), ("rtf", "application/rtf"),
    ("apk", "application/vnd.android.package-archive"),
];

const KINDS: &[&str] = &["image", "video", "audio", "pdf", "archive", "code", "document", "link"];
const ARCHIVES: &[&str] = &["zip", "rar", "7z", "tar", "gz"];
const CODE: &[&str] = &["js", "ts", "kt", "java", "py", "php", "html", "css", "json", "md", "xml", "sql"];
const DOCUMENTS: &[&str] = &["xls", "xlsx", "csv", "ods", "ppt", "pptx", "odp", "txt", "rtf", "doc", "docx", "odt"];

pub fn extension_of(file_name: &str) -> String {
    let units: Vec<u16> = file_name.encode_utf16().collect();
    match units.iter().rposition(|&unit| unit == u16::from(b'.')) {
        Some(dot) if dot > 0 => String::from_utf16_lossy(&units[dot + 1..]).to_lowercase(),
        _ => String::new(),
    }
}

pub fn guess_mime_type(file_name: &str, hint: Option<&str>) -> String {
    if let Some(hint) = hint.filter(|hint| !hint.is_empty() && *hint != "application/octet-stream") {
        return hint.to_string();
    }
    let extension = extension_of(file_name);
    MIME_BY_EXTENSION
        .iter()
        .find(|(name, _)| *name == extension)
        .map(|(_, mime)| (*mime).to_string())
        .unwrap_or_else(|| "application/octet-stream".to_string())
}

pub fn classify_file(file_name: &str, mime_type: Option<&str>) -> &'static str {
    let mime = mime_type.unwrap_or("").to_lowercase();
    let extension = extension_of(file_name);
    let extension = extension.as_str();
    if mime.starts_with("image/") {
        "image"
    } else if mime.starts_with("video/") {
        "video"
    } else if mime.starts_with("audio/") {
        "audio"
    } else if mime == "application/pdf" || extension == "pdf" {
        "pdf"
    } else if ARCHIVES.contains(&extension) {
        "archive"
    } else if CODE.contains(&extension) {
        "code"
    } else if DOCUMENTS.contains(&extension) || mime.starts_with("text/") || mime.contains("document") {
        "document"
    } else {
        "other"
    }
}

pub fn normalize_kind(value: Option<&str>, file_name: &str, mime_type: Option<&str>) -> String {
    match value {
        Some(kind) if KINDS.contains(&kind) => kind.to_string(),
        _ => classify_file(file_name, mime_type).to_string(),
    }
}

fn round_decimal(value: f64, digits: usize) -> String {
    let text = format!("{value}");
    let (integer, fraction) = text.split_once('.').unwrap_or((&text, ""));
    let mut digits_vec: Vec<u8> = integer.bytes().map(|b| b - b'0').collect();
    let integer_len = digits_vec.len();
    let fraction_bytes: Vec<u8> = fraction.bytes().map(|b| b - b'0').collect();
    digits_vec.extend(fraction_bytes.iter().take(digits));
    while digits_vec.len() < integer_len + digits {
        digits_vec.push(0);
    }
    if fraction_bytes.get(digits).is_some_and(|&next| next >= 5) {
        let mut index = digits_vec.len();
        loop {
            if index == 0 {
                digits_vec.insert(0, 1);
                break;
            }
            index -= 1;
            if digits_vec[index] == 9 {
                digits_vec[index] = 0;
            } else {
                digits_vec[index] += 1;
                break;
            }
        }
    }
    let split = digits_vec.len() - digits;
    let integer: String = digits_vec[..split].iter().map(|d| (d + b'0') as char).collect();
    let mut grouped = String::new();
    for (index, c) in integer.chars().enumerate() {
        if index > 0 && (integer.len() - index).is_multiple_of(3) {
            grouped.push('.');
        }
        grouped.push(c);
    }
    let fraction: String = digits_vec[split..].iter().map(|d| (d + b'0') as char).collect();
    let fraction = fraction.trim_end_matches('0');
    if fraction.is_empty() {
        grouped
    } else {
        format!("{grouped},{fraction}")
    }
}

pub fn format_bytes(bytes: f64) -> String {
    if !bytes.is_finite() || bytes <= 0.0 {
        return "0 B".to_string();
    }
    const UNITS: [&str; 5] = ["B", "KB", "MB", "GB", "TB"];
    let last = UNITS.len() as i32 - 1;
    let mut exponent = ((bytes.ln() / 1024f64.ln()).floor() as i32).min(last);
    let digits = |value: f64, exponent: i32| if exponent == 0 || value >= 100.0 { 0 } else { 1 };
    let rounded = |value: f64, exponent: i32| {
        let scale = 10f64.powi(digits(value, exponent));
        (value * scale).round() / scale
    };
    if exponent < last && rounded(bytes / 1024f64.powi(exponent), exponent) >= 1024.0 {
        exponent += 1;
    }
    let value = bytes / 1024f64.powi(exponent);
    format!("{} {}", round_decimal(value, digits(value, exponent) as usize), UNITS[exponent as usize])
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn extensions_and_mimes() {
        assert_eq!(extension_of("foto.JPG"), "jpg");
        assert_eq!(extension_of("backup.tar.gz"), "gz");
        assert_eq!(extension_of(".bashrc"), "");
        assert_eq!(extension_of("arquivo."), "");
        assert_eq!(guess_mime_type("a.png", Some("image/x-custom")), "image/x-custom");
        assert_eq!(guess_mime_type("a.PNG", None), "image/png");
        assert_eq!(guess_mime_type("a.7z", Some("")), "application/x-7z-compressed");
        assert_eq!(guess_mime_type("semextensao", None), "application/octet-stream");
        assert_eq!(classify_file("x.bin", Some("VIDEO/MP4")), "video");
        assert_eq!(classify_file("dados.json", Some("application/json")), "code");
        assert_eq!(classify_file("x", Some("application/vnd.oasis.opendocument.text")), "document");
        assert_eq!(normalize_kind(Some("banana"), "a.zip", None), "archive");
    }

    #[test]
    fn formats_like_pt_br() {
        assert_eq!(format_bytes(0.0), "0 B");
        assert_eq!(format_bytes(-10.0), "0 B");
        assert_eq!(format_bytes(f64::NAN), "0 B");
        assert_eq!(format_bytes(1.0), "1 B");
        assert_eq!(format_bytes(1023.0), "1.023 B");
        assert_eq!(format_bytes(1024.0), "1 KB");
        assert_eq!(format_bytes(1536.0), "1,5 KB");
        assert_eq!(format_bytes(150.0 * 1024.0 + 700.0), "151 KB");
        assert_eq!(format_bytes(10.0 * 1024f64.powi(2) + 1.0), "10 MB");
        assert_eq!(format_bytes(2.25 * 1024f64.powi(3)), "2,3 GB");
        assert_eq!(format_bytes(1024f64.powi(2) - 1.0), "1 MB");
        assert_eq!(format_bytes(2000.0 * 1024f64.powi(4)), "2.000 TB");
        assert_eq!(format_bytes(1024f64.powi(5)), "1.024 TB");
        assert_eq!(round_decimal(1.15, 1), "1,2");
        assert_eq!(round_decimal(99.96, 1), "100");
    }
}
