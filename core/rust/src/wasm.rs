use wasm_bindgen::prelude::*;

use crate::error::Error;
use crate::{envelope, kind, pairing, secure, stream};

fn js(error: Error) -> JsError {
    JsError::new(&error.0)
}

#[wasm_bindgen(js_name = decodeKey)]
pub fn decode_key(value: &str) -> Result<Vec<u8>, JsError> {
    envelope::decode_key(value).map(|key| key.to_vec()).map_err(js)
}

#[wasm_bindgen(js_name = randomBytes)]
pub fn random_bytes(length: usize) -> Vec<u8> {
    envelope::random_bytes(length)
}

#[wasm_bindgen]
pub fn fingerprint(raw: &[u8]) -> String {
    envelope::fingerprint(raw)
}

#[wasm_bindgen(js_name = encryptEnvelope)]
pub fn encrypt_envelope(raw: &[u8], plain: &[u8], version: u32) -> Result<String, JsError> {
    envelope::encrypt(raw, plain, version).map_err(js)
}

#[wasm_bindgen(js_name = decryptEnvelope)]
pub fn decrypt_envelope(raw: &[u8], json: &str) -> Result<Vec<u8>, JsError> {
    envelope::decrypt(raw, json).map_err(js)
}

#[wasm_bindgen(js_name = looksLikeEnvelope)]
pub fn looks_like_envelope(value: &str) -> bool {
    envelope::looks_like(value)
}

#[wasm_bindgen(js_name = parseEnvelope)]
pub fn parse_envelope(value: &str) -> Option<String> {
    envelope::parse(value).and_then(|parsed| serde_json::to_string(&parsed).ok())
}

#[wasm_bindgen]
pub struct GcmEncryptor(stream::Encryptor);

#[wasm_bindgen]
impl GcmEncryptor {
    #[wasm_bindgen(constructor)]
    pub fn new(raw: &[u8], iv: Option<Vec<u8>>) -> Result<GcmEncryptor, JsError> {
        let inner = match iv {
            Some(iv) => stream::Encryptor::with_iv(raw, &iv),
            None => stream::Encryptor::new(raw),
        };
        inner.map(GcmEncryptor).map_err(js)
    }

    pub fn update(&mut self, plain: &[u8]) -> Result<Vec<u8>, JsError> {
        self.0.update(plain).map_err(js)
    }

    pub fn finish(&mut self) -> Result<Vec<u8>, JsError> {
        self.0.finish().map_err(js)
    }
}

#[wasm_bindgen]
pub struct GcmDecryptor(stream::Decryptor);

#[wasm_bindgen]
impl GcmDecryptor {
    #[wasm_bindgen(constructor)]
    pub fn new(raw: &[u8]) -> Result<GcmDecryptor, JsError> {
        stream::Decryptor::new(raw).map(GcmDecryptor).map_err(js)
    }

    pub fn update(&mut self, chunk: &[u8]) -> Result<Vec<u8>, JsError> {
        self.0.update(chunk).map_err(js)
    }

    pub fn finish(&mut self) -> Result<Vec<u8>, JsError> {
        self.0.finish().map_err(js)
    }
}

#[wasm_bindgen]
pub struct PairingKeyPair(pairing::KeyPair);

#[wasm_bindgen]
impl PairingKeyPair {
    #[wasm_bindgen(constructor)]
    pub fn new() -> PairingKeyPair {
        PairingKeyPair(pairing::KeyPair::generate())
    }

    #[wasm_bindgen(js_name = publicKey)]
    pub fn public_key(&self) -> Vec<u8> {
        self.0.public_key()
    }

    #[wasm_bindgen(js_name = sharedKey)]
    pub fn shared_key(&self, peer: &[u8]) -> Result<Vec<u8>, JsError> {
        self.0.shared_key(peer).map(|key| key.to_vec()).map_err(js)
    }
}

impl Default for PairingKeyPair {
    fn default() -> Self {
        Self::new()
    }
}

#[wasm_bindgen(js_name = pairingCode)]
pub fn pairing_code(public_key: &[u8]) -> String {
    pairing::code(public_key)
}

#[wasm_bindgen(js_name = normalizePairingCode)]
pub fn normalize_pairing_code(value: &str) -> String {
    pairing::normalize_code(value)
}

#[wasm_bindgen(js_name = pbkdf2Sha256)]
pub fn pbkdf2_sha256(password: &[u8], salt: &[u8], iterations: u32) -> Vec<u8> {
    secure::pbkdf2_sha256(password, salt, iterations).to_vec()
}

#[wasm_bindgen(js_name = extensionOf)]
pub fn extension_of(file_name: &str) -> String {
    kind::extension_of(file_name)
}

#[wasm_bindgen(js_name = guessMimeType)]
pub fn guess_mime_type(file_name: &str, hint: Option<String>) -> String {
    kind::guess_mime_type(file_name, hint.as_deref())
}

#[wasm_bindgen(js_name = classifyFile)]
pub fn classify_file(file_name: &str, mime_type: Option<String>) -> String {
    kind::classify_file(file_name, mime_type.as_deref()).to_string()
}

#[wasm_bindgen(js_name = normalizeKind)]
pub fn normalize_kind(value: Option<String>, file_name: &str, mime_type: Option<String>) -> String {
    kind::normalize_kind(value.as_deref(), file_name, mime_type.as_deref())
}

#[wasm_bindgen(js_name = formatBytes)]
pub fn format_bytes(bytes: f64) -> String {
    kind::format_bytes(bytes)
}
