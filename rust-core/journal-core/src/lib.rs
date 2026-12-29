//! Backup compression and encryption for KlearJournal.
//! Layout: [MAGIC 6B "KJBAK1"][SALT 16B][XNONCE 24B][XChaCha20-Poly1305(gzip(plaintext))]

use argon2::{Algorithm, Argon2, Params, Version};
use chacha20poly1305::aead::{Aead, KeyInit};
use chacha20poly1305::{XChaCha20Poly1305, XNonce};
use flate2::read::GzDecoder;
use flate2::write::GzEncoder;
use flate2::Compression;
use rand_core::{OsRng, RngCore};
use std::fs;
use std::io::{Read, Write};

uniffi::setup_scaffolding!();

const MAGIC: &[u8; 6] = b"KJBAK1";
const SALT_LEN: usize = 16;
const NONCE_LEN: usize = 24;
const HEADER_LEN: usize = MAGIC.len() + SALT_LEN + NONCE_LEN;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum JournalCryptoError {
    #[error("Passphrase must not be empty")]
    EmptyPassphrase,
    #[error("Invalid or corrupted backup header")]
    InvalidFormat,
    #[error("Wrong passphrase or tampered backup data")]
    DecryptionFailed,
    #[error("Compression error: {reason}")]
    CompressionError { reason: String },
    #[error("IO error: {reason}")]
    IoError { reason: String },
}

#[uniffi::export]
pub fn engine_version() -> String {
    format!("rust-journal-core/{}", env!("CARGO_PKG_VERSION"))
}

fn derive_key(passphrase: &str, salt: &[u8]) -> Result<[u8; 32], JournalCryptoError> {
    if passphrase.is_empty() {
        return Err(JournalCryptoError::EmptyPassphrase);
    }
    // Mobile-friendly Argon2id parameters (16 MiB RAM, 2 iterations, 1 lane).
    let params = Params::new(16 * 1024, 2, 1, Some(32))
        .map_err(|e| JournalCryptoError::CompressionError { reason: e.to_string() })?;
    let argon2 = Argon2::new(Algorithm::Argon2id, Version::V0x13, params);
    let mut key = [0u8; 32];
    argon2
        .hash_password_into(passphrase.as_bytes(), salt, &mut key)
        .map_err(|e| JournalCryptoError::CompressionError { reason: e.to_string() })?;
    Ok(key)
}

#[uniffi::export]
pub fn encrypt_backup_bytes(
    plaintext: Vec<u8>,
    passphrase: String,
) -> Result<Vec<u8>, JournalCryptoError> {
    let mut encoder = GzEncoder::new(Vec::new(), Compression::default());
    encoder
        .write_all(&plaintext)
        .map_err(|e| JournalCryptoError::CompressionError { reason: e.to_string() })?;
    let compressed = encoder
        .finish()
        .map_err(|e| JournalCryptoError::CompressionError { reason: e.to_string() })?;

    let mut salt = [0u8; SALT_LEN];
    let mut nonce_bytes = [0u8; NONCE_LEN];
    OsRng.fill_bytes(&mut salt);
    OsRng.fill_bytes(&mut nonce_bytes);

    let key = derive_key(&passphrase, &salt)?;
    let cipher = XChaCha20Poly1305::new((&key).into());
    let ciphertext = cipher
        .encrypt(XNonce::from_slice(&nonce_bytes), compressed.as_ref())
        .map_err(|_| JournalCryptoError::DecryptionFailed)?;

    let mut out = Vec::with_capacity(HEADER_LEN + ciphertext.len());
    out.extend_from_slice(MAGIC);
    out.extend_from_slice(&salt);
    out.extend_from_slice(&nonce_bytes);
    out.extend_from_slice(&ciphertext);
    Ok(out)
}

#[uniffi::export]
pub fn decrypt_backup_bytes(
    data: Vec<u8>,
    passphrase: String,
) -> Result<Vec<u8>, JournalCryptoError> {
    if data.len() <= HEADER_LEN || &data[0..MAGIC.len()] != MAGIC {
        return Err(JournalCryptoError::InvalidFormat);
    }

    let salt = &data[MAGIC.len()..MAGIC.len() + SALT_LEN];
    let nonce_bytes = &data[MAGIC.len() + SALT_LEN..HEADER_LEN];
    let ciphertext = &data[HEADER_LEN..];

    let key = derive_key(&passphrase, salt)?;
    let cipher = XChaCha20Poly1305::new((&key).into());
    let compressed = cipher
        .decrypt(XNonce::from_slice(nonce_bytes), ciphertext)
        .map_err(|_| JournalCryptoError::DecryptionFailed)?;

    let mut decoder = GzDecoder::new(compressed.as_slice());
    let mut plaintext = Vec::new();
    decoder
        .read_to_end(&mut plaintext)
        .map_err(|e| JournalCryptoError::CompressionError { reason: e.to_string() })?;
    Ok(plaintext)
}

#[uniffi::export]
pub fn encrypt_backup_file(
    input_path: String,
    output_path: String,
    passphrase: String,
) -> Result<i64, JournalCryptoError> {
    let plaintext = fs::read(&input_path)
        .map_err(|e| JournalCryptoError::IoError { reason: e.to_string() })?;
    let encrypted = encrypt_backup_bytes(plaintext, passphrase)?;
    fs::write(&output_path, &encrypted)
        .map_err(|e| JournalCryptoError::IoError { reason: e.to_string() })?;
    Ok(encrypted.len() as i64)
}

#[uniffi::export]
pub fn decrypt_backup_file(
    input_path: String,
    output_path: String,
    passphrase: String,
) -> Result<i64, JournalCryptoError> {
    let data = fs::read(&input_path)
        .map_err(|e| JournalCryptoError::IoError { reason: e.to_string() })?;
    let plaintext = decrypt_backup_bytes(data, passphrase)?;
    fs::write(&output_path, &plaintext)
        .map_err(|e| JournalCryptoError::IoError { reason: e.to_string() })?;
    Ok(plaintext.len() as i64)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roundtrip_encrypt_and_decrypt_backup() {
        let payload = b"Hello KlearJournal! Today was a great day with 100 photos.".to_vec();
        let encrypted = encrypt_backup_bytes(payload.clone(), "my-secret-pass".to_string()).unwrap();
        assert_eq!(&encrypted[0..6], b"KJBAK1");
        let decrypted = decrypt_backup_bytes(encrypted, "my-secret-pass".to_string()).unwrap();
        assert_eq!(decrypted, payload);
    }

    #[test]
    fn wrong_passphrase_fails_cleanly() {
        let payload = b"Private journal entry".to_vec();
        let encrypted = encrypt_backup_bytes(payload, "correct-pass".to_string()).unwrap();
        let err = decrypt_backup_bytes(encrypted, "wrong-pass".to_string()).unwrap_err();
        assert!(matches!(err, JournalCryptoError::DecryptionFailed));
    }

    #[test]
    fn empty_passphrase_and_corrupted_header_are_rejected() {
        let err_empty = encrypt_backup_bytes(b"data".to_vec(), String::new()).unwrap_err();
        assert!(matches!(err_empty, JournalCryptoError::EmptyPassphrase));

        let err_fmt = decrypt_backup_bytes(b"BADHDR1234567890".to_vec(), "pass".to_string()).unwrap_err();
        assert!(matches!(err_fmt, JournalCryptoError::InvalidFormat));
    }

    #[test]
    fn large_payload_compresses_and_roundtrips() {
        let payload = "KlearJournal entry line with repeated text and Thai สวัสดีวันใหม่\n".repeat(4000).into_bytes();
        let encrypted = encrypt_backup_bytes(payload.clone(), "strong-passphrase".to_string()).unwrap();
        // Compressed ciphertext should be far smaller than raw repeated plaintext.
        assert!(encrypted.len() < payload.len() / 5);
        let decrypted = decrypt_backup_bytes(encrypted, "strong-passphrase".to_string()).unwrap();
        assert_eq!(decrypted, payload);
    }
}
