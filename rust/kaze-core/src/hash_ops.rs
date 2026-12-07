use std::fs::File;
use std::io::Read;
use std::path::Path;

/// Hardware-accelerated (NEON/AVX2) BLAKE3 256-bit hex hash of an in-memory byte slice.
pub fn blake3_hex_bytes(data: &[u8]) -> String {
    blake3::hash(data).to_hex().to_string()
}

/// Streaming BLAKE3 256-bit hex hash of a file on disk using a 64 KiB stack buffer.
pub fn blake3_hex_file(path: &Path) -> Option<String> {
    let mut file = File::open(path).ok()?;
    let mut hasher = blake3::Hasher::new();
    let mut buf = [0u8; 64 * 1024];
    loop {
        let n = file.read(&mut buf).ok()?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Some(hasher.finalize().to_hex().to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn blake3_hash_is_deterministic_64_hex_chars() {
        let h1 = blake3_hex_bytes(b"kazereader-ultra");
        let h2 = blake3_hex_bytes(b"kazereader-ultra");
        assert_eq!(h1, h2);
        assert_eq!(h1.len(), 64);
    }
}
