use aes::cipher::{BlockEncrypt, KeyInit, KeyIvInit, StreamCipher};
use aes::Aes256;
use ghash::universal_hash::UniversalHash;
use ghash::GHash;
use subtle::ConstantTimeEq;

use crate::envelope::{check_key, random_bytes};
use crate::error::{Error, Result};

pub const IV_LENGTH: usize = 12;
pub const TAG_LENGTH: usize = 16;
pub const OVERHEAD: usize = IV_LENGTH + TAG_LENGTH;
const BLOCK: usize = 16;

type Ctr = ctr::Ctr32BE<Aes256>;

struct Core {
    ctr: Ctr,
    hash: GHash,
    pending: Vec<u8>,
    tag_mask: [u8; BLOCK],
    processed: u64,
}

impl Core {
    fn new(raw: &[u8], iv: &[u8]) -> Result<Self> {
        let key = check_key(raw)?;
        let block_cipher = Aes256::new(key.into());
        let mut hash_key = [0u8; BLOCK].into();
        block_cipher.encrypt_block(&mut hash_key);
        let mut first = [0u8; BLOCK];
        first[..IV_LENGTH].copy_from_slice(iv);
        first[BLOCK - 1] = 1;
        let mut tag_mask = first.into();
        block_cipher.encrypt_block(&mut tag_mask);
        let mut start = first;
        start[BLOCK - 1] = 2;
        Ok(Self {
            ctr: Ctr::new(key.into(), &start.into()),
            hash: GHash::new(&hash_key),
            pending: Vec::with_capacity(BLOCK),
            tag_mask: tag_mask.into(),
            processed: 0,
        })
    }

    fn absorb(&mut self, cipher: &[u8]) {
        let mut data = cipher;
        if !self.pending.is_empty() {
            let take = (BLOCK - self.pending.len()).min(data.len());
            self.pending.extend_from_slice(&data[..take]);
            data = &data[take..];
            if self.pending.len() < BLOCK {
                return;
            }
            self.hash.update_padded(&self.pending);
            self.pending.clear();
        }
        let aligned = data.len() - data.len() % BLOCK;
        self.hash.update_padded(&data[..aligned]);
        self.pending.extend_from_slice(&data[aligned..]);
    }

    fn encrypt(&mut self, data: &mut [u8]) {
        self.ctr.apply_keystream(data);
        self.processed += data.len() as u64;
        self.absorb(data);
    }

    fn decrypt(&mut self, data: &mut [u8]) {
        self.absorb(data);
        self.ctr.apply_keystream(data);
        self.processed += data.len() as u64;
    }

    fn tag(mut self) -> [u8; TAG_LENGTH] {
        if !self.pending.is_empty() {
            let pending = std::mem::take(&mut self.pending);
            self.hash.update_padded(&pending);
        }
        let mut lengths = [0u8; BLOCK];
        lengths[8..].copy_from_slice(&(self.processed * 8).to_be_bytes());
        self.hash.update_padded(&lengths);
        let digest = self.hash.finalize();
        let mut tag = [0u8; TAG_LENGTH];
        for (index, byte) in tag.iter_mut().enumerate() {
            *byte = digest[index] ^ self.tag_mask[index];
        }
        tag
    }
}

pub struct Encryptor {
    core: Option<Core>,
    header: Option<[u8; IV_LENGTH]>,
}

impl Encryptor {
    pub fn new(raw: &[u8]) -> Result<Self> {
        let iv: [u8; IV_LENGTH] = random_bytes(IV_LENGTH).try_into().expect("iv");
        Self::with_iv(raw, &iv)
    }

    pub fn with_iv(raw: &[u8], iv: &[u8]) -> Result<Self> {
        let iv: [u8; IV_LENGTH] = iv
            .try_into()
            .map_err(|_| Error::new("O IV precisa ter 12 bytes."))?;
        Ok(Self { core: Some(Core::new(raw, &iv)?), header: Some(iv) })
    }

    pub fn update(&mut self, plain: &[u8]) -> Result<Vec<u8>> {
        let core = self.core.as_mut().ok_or_else(finished)?;
        let mut output = Vec::with_capacity(plain.len() + IV_LENGTH);
        if let Some(iv) = self.header.take() {
            output.extend_from_slice(&iv);
        }
        let start = output.len();
        output.extend_from_slice(plain);
        core.encrypt(&mut output[start..]);
        Ok(output)
    }

    pub fn finish(&mut self) -> Result<Vec<u8>> {
        let core = self.core.take().ok_or_else(finished)?;
        let mut output = Vec::with_capacity(OVERHEAD);
        if let Some(iv) = self.header.take() {
            output.extend_from_slice(&iv);
        }
        output.extend_from_slice(&core.tag());
        Ok(output)
    }
}

pub struct Decryptor {
    key: [u8; 32],
    header: Vec<u8>,
    core: Option<Core>,
    tail: Vec<u8>,
    done: bool,
}

impl Decryptor {
    pub fn new(raw: &[u8]) -> Result<Self> {
        Ok(Self { key: *check_key(raw)?, header: Vec::new(), core: None, tail: Vec::new(), done: false })
    }

    pub fn update(&mut self, chunk: &[u8]) -> Result<Vec<u8>> {
        if self.done {
            return Err(finished());
        }
        let mut data = chunk;
        if self.core.is_none() {
            let take = (IV_LENGTH - self.header.len()).min(data.len());
            self.header.extend_from_slice(&data[..take]);
            data = &data[take..];
            if self.header.len() < IV_LENGTH {
                return Ok(Vec::new());
            }
            self.core = Some(Core::new(&self.key, &self.header)?);
        }
        let total = self.tail.len() + data.len();
        if total <= TAG_LENGTH {
            self.tail.extend_from_slice(data);
            return Ok(Vec::new());
        }
        let release = total - TAG_LENGTH;
        let mut output = Vec::with_capacity(release);
        let from_tail = release.min(self.tail.len());
        output.extend_from_slice(&self.tail[..from_tail]);
        let from_data = release - from_tail;
        output.extend_from_slice(&data[..from_data]);
        let mut tail = Vec::with_capacity(TAG_LENGTH);
        tail.extend_from_slice(&self.tail[from_tail..]);
        tail.extend_from_slice(&data[from_data..]);
        self.tail = tail;
        self.core.as_mut().expect("core").decrypt(&mut output);
        Ok(output)
    }

    pub fn finish(&mut self) -> Result<Vec<u8>> {
        self.done = true;
        let core = match self.core.take() {
            Some(core) if self.tail.len() == TAG_LENGTH => core,
            _ => return Err(Error::new("Arquivo criptografado inválido ou incompleto.")),
        };
        let expected = core.tag();
        if !bool::from(expected.ct_eq(self.tail.as_slice())) {
            return Err(Error::new("Falha na verificação do arquivo: chave errada ou arquivo corrompido."));
        }
        Ok(Vec::new())
    }
}

fn finished() -> Error {
    Error::new("O fluxo criptografado já foi finalizado.")
}

pub fn encrypt_all(raw: &[u8], plain: &[u8]) -> Result<Vec<u8>> {
    let mut encryptor = Encryptor::new(raw)?;
    let mut output = encryptor.update(plain)?;
    output.extend(encryptor.finish()?);
    Ok(output)
}

pub fn decrypt_all(raw: &[u8], cipher: &[u8]) -> Result<Vec<u8>> {
    let mut decryptor = Decryptor::new(raw)?;
    let mut output = decryptor.update(cipher)?;
    output.extend(decryptor.finish()?);
    Ok(output)
}

#[cfg(test)]
mod tests {
    use super::*;
    use aes_gcm::aead::{Aead, Payload};
    use aes_gcm::{Aes256Gcm, Nonce};

    fn hex(value: &str) -> Vec<u8> {
        (0..value.len()).step_by(2).map(|i| u8::from_str_radix(&value[i..i + 2], 16).unwrap()).collect()
    }

    fn reference(key: &[u8], iv: &[u8], plain: &[u8]) -> Vec<u8> {
        let cipher = Aes256Gcm::new_from_slice(key).unwrap();
        let mut output = iv.to_vec();
        output.extend(cipher.encrypt(Nonce::from_slice(iv), Payload { msg: plain, aad: &[] }).unwrap());
        output
    }

    #[test]
    fn matches_nist_vector() {
        let key = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308");
        let iv = hex("cafebabefacedbaddecaf888");
        let plain = hex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b391aafd255");
        let mut encryptor = Encryptor::with_iv(&key, &iv).unwrap();
        let mut output = encryptor.update(&plain).unwrap();
        output.extend(encryptor.finish().unwrap());
        assert_eq!(
            output[IV_LENGTH..],
            hex("522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f662898015adb094dac5d93471bdec1a502270e3cc6c")[..]
        );
    }

    #[test]
    fn streams_in_any_piece_size() {
        let key = random_bytes(32);
        for size in [0usize, 1, 15, 16, 17, 31, 1000, 70_001] {
            let plain = random_bytes(size);
            for piece in [1usize, 7, 16, 4096, 100_000] {
                let mut encryptor = Encryptor::new(&key).unwrap();
                let mut cipher = Vec::new();
                for part in plain.chunks(piece.max(1)) {
                    cipher.extend(encryptor.update(part).unwrap());
                }
                cipher.extend(encryptor.finish().unwrap());
                assert_eq!(cipher.len(), size + OVERHEAD);
                assert_eq!(cipher, reference(&key, &cipher[..IV_LENGTH], &plain));
                let mut decryptor = Decryptor::new(&key).unwrap();
                let mut back = Vec::new();
                for part in cipher.chunks(piece) {
                    back.extend(decryptor.update(part).unwrap());
                }
                back.extend(decryptor.finish().unwrap());
                assert_eq!(back, plain);
            }
        }
    }

    #[test]
    fn rejects_tampering_and_truncation() {
        let key = random_bytes(32);
        let mut cipher = encrypt_all(&key, b"conteudo secreto").unwrap();
        assert!(decrypt_all(&random_bytes(32), &cipher).is_err());
        assert!(decrypt_all(&key, &cipher[..20]).is_err());
        let last = cipher.len() - 1;
        cipher[last] ^= 1;
        assert!(decrypt_all(&key, &cipher).is_err());
    }
}
