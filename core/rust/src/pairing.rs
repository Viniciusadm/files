use p256::elliptic_curve::sec1::ToEncodedPoint;
use p256::{PublicKey, SecretKey};
use rand_core::OsRng;
use sha2::{Digest, Sha256};

use crate::error::{Error, Result};

const CROCKFORD: &[u8; 32] = b"0123456789ABCDEFGHJKMNPQRSTVWXYZ";

pub struct KeyPair {
    secret: SecretKey,
}

impl KeyPair {
    pub fn generate() -> Self {
        Self { secret: SecretKey::random(&mut OsRng) }
    }

    pub fn from_secret(secret: SecretKey) -> Self {
        Self { secret }
    }

    pub fn public_key(&self) -> Vec<u8> {
        self.secret.public_key().to_encoded_point(false).as_bytes().to_vec()
    }

    pub fn shared_key(&self, peer: &[u8]) -> Result<[u8; 32]> {
        let peer = PublicKey::from_sec1_bytes(peer).map_err(|_| Error::new("Chave pública do outro aparelho inválida."))?;
        let shared = p256::ecdh::diffie_hellman(self.secret.to_nonzero_scalar(), peer.as_affine());
        Ok(Sha256::digest(shared.raw_secret_bytes()).into())
    }
}

pub fn code(public_key: &[u8]) -> String {
    let hash = Sha256::digest(public_key);
    let mut bits = 0u32;
    let mut value = 0u32;
    let mut code = String::with_capacity(11);
    for byte in hash {
        value = (value << 8) | u32::from(byte);
        bits += 8;
        while bits >= 5 && code.len() < 10 {
            code.push(CROCKFORD[((value >> (bits - 5)) & 31) as usize] as char);
            bits -= 5;
        }
        value &= (1 << bits) - 1;
        if code.len() >= 10 {
            break;
        }
    }
    format!("{}-{}", &code[..5], &code[5..])
}

pub fn normalize_code(value: &str) -> String {
    let clean: String = value
        .to_uppercase()
        .chars()
        .filter(|c| c.is_ascii_alphanumeric())
        .map(|c| match c {
            'O' => '0',
            'I' | 'L' => '1',
            other => other,
        })
        .collect();
    if clean.len() == 10 {
        format!("{}-{}", &clean[..5], &clean[5..])
    } else {
        clean
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use p256::pkcs8::DecodePrivateKey;

    fn hex(value: &str) -> Vec<u8> {
        (0..value.len()).step_by(2).map(|i| u8::from_str_radix(&value[i..i + 2], 16).unwrap()).collect()
    }

    const DESKTOP: &str = "04e71ab56bfa2a4cb246264724c5b860db87bcbb6984d53be890d3d9d108df69346e5d0a5a9065a6823528fce913763d0a49449e23e5d0817e98c4a16b86e0e356";
    const PHONE: &str = "308187020100301306072a8648ce3d020106082a8648ce3d030107046d306b0201010420020c18136a6a3a10a9270b4984bfca4f657dcd3169b3b24b4d219885f232b849a14403420004a965d90ae3f8508d26d2105acef4f289b907c2036a5ba67a92aa368302ed8bc21a4e8ae5d59c450ee562d37b2c1069b48d27df2b4086eaccccc72ec2ccbe95a4";

    #[test]
    fn matches_android_codes() {
        assert_eq!(code(&hex(DESKTOP)), "D4JAA-TWZHC");
        assert_eq!(code(&[7u8; 65]), "5YKYX-EG9QB");
    }

    #[test]
    fn derives_the_phone_shared_key() {
        let phone = KeyPair::from_secret(SecretKey::from_pkcs8_der(&hex(PHONE)).unwrap());
        let shared = phone.shared_key(&hex(DESKTOP)).unwrap();
        assert_eq!(shared.to_vec(), hex("3e163afc1677cc18f4bc1ed502205c2f74b0e7f506e8babebf11df0d53d03a62"));
    }

    #[test]
    fn agrees_both_ways() {
        let a = KeyPair::generate();
        let b = KeyPair::generate();
        assert_eq!(a.public_key().len(), 65);
        assert_eq!(a.shared_key(&b.public_key()).unwrap(), b.shared_key(&a.public_key()).unwrap());
        assert!(a.shared_key(&[1, 2, 3]).is_err());
    }

    #[test]
    fn normalizes_typing() {
        assert_eq!(normalize_code("ab1o2 il3x9"), "AB102-113X9");
        assert_eq!(normalize_code("oOiIl-LxXxX"), "00111-1XXXX");
        assert_eq!(normalize_code("ABCDE-FGHJKM"), "ABCDEFGHJKM");
        assert_eq!(normalize_code(""), "");
    }
}
