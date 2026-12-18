use aes_gcm::aead::{Aead, KeyInit};
use aes_gcm::{Aes256Gcm, Nonce};
use base64::alphabet;
use base64::engine::{DecodePaddingMode, GeneralPurpose, GeneralPurposeConfig};
use base64::Engine;
use rand_core::{OsRng, RngCore};
use serde::Serialize;
use serde_json::Value;
use sha2::{Digest, Sha256};

use crate::error::{Error, Result};

pub const ALGORITHM: &str = "AES-256-GCM";
pub const KEY_LENGTH: usize = 32;

const LENIENT: GeneralPurpose = GeneralPurpose::new(
    &alphabet::STANDARD,
    GeneralPurposeConfig::new().with_decode_padding_mode(DecodePaddingMode::Indifferent),
);

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct Envelope {
    pub version: u32,
    pub algorithm: String,
    pub iv: String,
    pub ciphertext: String,
}

pub fn encode_base64(bytes: &[u8]) -> String {
    base64::engine::general_purpose::STANDARD.encode(bytes)
}

pub fn decode_base64(value: &str) -> Option<Vec<u8>> {
    let clean: String = value.chars().filter(|c| !c.is_whitespace()).collect();
    LENIENT.decode(clean).ok()
}

pub fn random_bytes(length: usize) -> Vec<u8> {
    let mut bytes = vec![0u8; length];
    OsRng.fill_bytes(&mut bytes);
    bytes
}

pub fn decode_key(value: &str) -> Result<[u8; KEY_LENGTH]> {
    let raw = decode_base64(value.trim()).ok_or_else(|| Error::new("A chave não é um base64 válido."))?;
    raw.try_into()
        .map_err(|_| Error::new("A chave precisa ter 32 bytes (AES-256) em base64."))
}

pub fn check_key(raw: &[u8]) -> Result<&[u8; KEY_LENGTH]> {
    raw.try_into()
        .map_err(|_| Error::new("A chave precisa ter 32 bytes (AES-256) em base64."))
}

pub fn fingerprint(raw: &[u8]) -> String {
    let hash = Sha256::digest(raw);
    hash[..8]
        .iter()
        .map(|byte| format!("{byte:02X}"))
        .collect::<Vec<_>>()
        .join(":")
}

pub fn encrypt(raw: &[u8], plain: &[u8], version: u32) -> Result<String> {
    let cipher = Aes256Gcm::new_from_slice(check_key(raw)?).map_err(|_| Error::new("Chave inválida."))?;
    let iv = random_bytes(12);
    let ciphertext = cipher
        .encrypt(Nonce::from_slice(&iv), plain)
        .map_err(|_| Error::new("Falha ao criptografar."))?;
    let envelope = Envelope {
        version,
        algorithm: ALGORITHM.to_string(),
        iv: encode_base64(&iv),
        ciphertext: encode_base64(&ciphertext),
    };
    serde_json::to_string(&envelope).map_err(|error| Error::new(error.to_string()))
}

pub fn decrypt(raw: &[u8], envelope_json: &str) -> Result<Vec<u8>> {
    let envelope = parse(envelope_json).ok_or_else(|| Error::new("Envelope criptografado inválido."))?;
    let mismatch = || Error::new("Não foi possível descriptografar: a chave não confere.");
    let cipher = Aes256Gcm::new_from_slice(check_key(raw)?).map_err(|_| mismatch())?;
    let iv = decode_base64(&envelope.iv).ok_or_else(mismatch)?;
    let ciphertext = decode_base64(&envelope.ciphertext).ok_or_else(mismatch)?;
    if iv.len() != 12 {
        return Err(mismatch());
    }
    cipher
        .decrypt(Nonce::from_slice(&iv), ciphertext.as_slice())
        .map_err(|_| mismatch())
}

pub fn looks_like(value: &str) -> bool {
    let text = value.trim();
    if text.is_empty() || !text.starts_with('{') || !text.ends_with('}') {
        return false;
    }
    text.contains("\"algorithm\"") && text.contains("\"iv\"") && text.contains("\"ciphertext\"")
}

pub fn parse(value: &str) -> Option<Envelope> {
    if !looks_like(value) {
        return None;
    }
    let parsed: Value = serde_json::from_str(value.trim()).ok()?;
    let object = parsed.as_object()?;
    let iv = object.get("iv")?.as_str()?.to_string();
    let ciphertext = object.get("ciphertext")?.as_str()?.to_string();
    let version = object
        .get("version")
        .and_then(Value::as_f64)
        .map(|value| value as u32)
        .unwrap_or(1);
    let algorithm = object
        .get("algorithm")
        .and_then(Value::as_str)
        .unwrap_or(ALGORITHM)
        .to_string();
    Some(Envelope { version, algorithm, iv, ciphertext })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn round_trips_and_detects_shape() {
        let key = random_bytes(32);
        let json = encrypt(&key, "olá".as_bytes(), 2).unwrap();
        assert!(looks_like(&json));
        assert_eq!(parse(&json).unwrap().version, 2);
        assert!(json.starts_with("{\"version\":2,\"algorithm\":\"AES-256-GCM\",\"iv\":"));
        assert_eq!(decrypt(&key, &json).unwrap(), "olá".as_bytes());
        assert!(decrypt(&random_bytes(32), &json).is_err());
        assert_eq!(decrypt(&key, "texto").unwrap_err().0, "Envelope criptografado inválido.");
    }

    #[test]
    fn parses_defaults() {
        let envelope = parse("{\"version\":3,\"algorithm\":null,\"iv\":\"aa\",\"ciphertext\":\"bb\"}").unwrap();
        assert_eq!(envelope.version, 3);
        assert_eq!(envelope.algorithm, ALGORITHM);
        assert!(parse("{\"algorithm\":\"X\",\"iv\":1,\"ciphertext\":\"bb\"}").is_none());
        assert!(parse("{\"algorithm\":\"X\",\"iv\":\"a\",\"ciphertext\":\"b\",}").is_none());
        assert!(!looks_like("{\"iv\":\"x\",\"ciphertext\":\"y\"}"));
    }

    #[test]
    fn validates_keys() {
        assert!(decode_key("abc").is_err());
        assert!(decode_key(&encode_base64(&[0u8; 16])).is_err());
        assert_eq!(decode_key("").unwrap_err().0, "A chave precisa ter 32 bytes (AES-256) em base64.");
        assert_eq!(decode_key("não é base64!").unwrap_err().0, "A chave não é um base64 válido.");
        assert!(decode_key(&format!(" {}\n", encode_base64(&[1u8; 32]))).is_ok());
        assert_eq!(fingerprint(&[0u8; 32]), "66:68:7A:AD:F8:62:BD:77");
    }
}
