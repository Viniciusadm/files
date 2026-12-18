use sha2::Sha256;

pub fn pbkdf2_sha256(password: &[u8], salt: &[u8], iterations: u32) -> [u8; 32] {
    let mut output = [0u8; 32];
    pbkdf2::pbkdf2_hmac::<Sha256>(password, salt, iterations.max(1), &mut output);
    output
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matches_rfc_vector() {
        let derived = pbkdf2_sha256(b"password", b"salt", 4096);
        let expected = "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a";
        let hex: String = derived.iter().map(|b| format!("{b:02x}")).collect();
        assert_eq!(hex, expected);
    }
}
