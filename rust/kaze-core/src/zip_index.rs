use crate::text_ops::natural_cmp;
use lru::LruCache;
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use std::collections::HashMap;
use std::fs::File;
use std::io::Read;
use std::num::NonZeroUsize;
use std::path::Path;
use std::time::UNIX_EPOCH;
use zip::ZipArchive;

#[derive(Debug, Clone, PartialEq, Eq, Hash)]
struct ArchiveKey {
    path: String,
    file_len: u64,
    mtime_nanos: u128,
}

#[derive(Debug, Clone)]
struct ArchiveEntryMap {
    sizes: HashMap<String, u64>,
    image_entries_sorted: Vec<String>,
}

static ZIP_INDEX_CACHE: Lazy<Mutex<LruCache<ArchiveKey, ArchiveEntryMap>>> =
    Lazy::new(|| Mutex::new(LruCache::new(NonZeroUsize::new(64).unwrap())));

fn archive_key(path: &Path) -> Option<ArchiveKey> {
    let meta = std::fs::metadata(path).ok()?;
    let mtime_nanos = meta
        .modified()
        .ok()
        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    Some(ArchiveKey {
        path: path.to_string_lossy().into_owned(),
        file_len: meta.len(),
        mtime_nanos,
    })
}

fn is_image_entry(name: &str) -> bool {
    if name.ends_with('/') || name.starts_with("__MACOSX/") {
        return false;
    }
    let ext = match name.rsplit('.').next() {
        Some(e) => e,
        None => return false,
    };
    matches!(
        ext.to_ascii_lowercase().as_str(),
        "jpg" | "jpeg" | "png" | "webp" | "gif" | "avif" | "jxl" | "bmp" | "heic" | "heif"
    )
}

fn load_or_get_index(path: &Path) -> Option<ArchiveEntryMap> {
    let key = archive_key(path)?;
    {
        let mut guard = ZIP_INDEX_CACHE.lock();
        if let Some(hit) = guard.get(&key) {
            return Some(hit.clone());
        }
    }

    let file = File::open(path).ok()?;
    let mut archive = ZipArchive::new(file).ok()?;
    let count = archive.len();
    let mut sizes = HashMap::with_capacity(count);
    let mut image_entries = Vec::with_capacity(count);

    for i in 0..count {
        if let Ok(entry) = archive.by_index_raw(i) {
            let name = entry.name().to_string();
            let size = entry.size();
            if is_image_entry(&name) {
                image_entries.push(name.clone());
            }
            sizes.insert(name, size);
        }
    }
    image_entries.sort_by(|a, b| natural_cmp(a, b));

    let map = ArchiveEntryMap {
        sizes,
        image_entries_sorted: image_entries,
    };
    let mut guard = ZIP_INDEX_CACHE.lock();
    guard.put(key, map.clone());
    Some(map)
}

/// Returns uncompressed byte size of `entry_name` in `zip_path`, or `-1` if missing / unreadable.
/// Backed by an mtime-validated LRU cache so repeated checks during reading are O(1) in RAM.
pub fn zip_entry_size(zip_path: &Path, entry_name: &str) -> i64 {
    let index = match load_or_get_index(zip_path) {
        Some(idx) => idx,
        None => return -1,
    };
    match index.sizes.get(entry_name) {
        Some(&size) => size as i64,
        None => -1,
    }
}

/// Returns all image entries inside a CBZ/ZIP archive sorted in natural page order.
pub fn zip_list_images_sorted(zip_path: &Path) -> Option<Vec<String>> {
    load_or_get_index(zip_path).map(|idx| idx.image_entries_sorted)
}

/// Extracts a single entry from a CBZ/ZIP archive directly into a byte buffer.
pub fn zip_extract_entry(zip_path: &Path, entry_name: &str) -> Option<Vec<u8>> {
    let file = File::open(zip_path).ok()?;
    let mut archive = ZipArchive::new(file).ok()?;
    let mut entry = archive.by_name(entry_name).ok()?;
    let capacity = (entry.size() as usize).min(64 * 1024 * 1024);
    let mut out = Vec::with_capacity(capacity);
    entry.read_to_end(&mut out).ok()?;
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;
    use zip::write::SimpleFileOptions;

    #[test]
    fn caches_zip_entries_and_sorts_naturally() {
        let dir = std::env::temp_dir();
        let path = dir.join("kaze_core_zip_test.cbz");
        {
            let file = File::create(&path).unwrap();
            let mut writer = zip::ZipWriter::new(file);
            let opts = SimpleFileOptions::default();
            writer.start_file("page_10.jpg", opts).unwrap();
            writer.write_all(b"0123456789").unwrap();
            writer.start_file("page_2.jpg", opts).unwrap();
            writer.write_all(b"hello").unwrap();
            writer.start_file("ComicInfo.xml", opts).unwrap();
            writer.write_all(b"<ComicInfo/>").unwrap();
            writer.finish().unwrap();
        }

        assert_eq!(zip_entry_size(&path, "page_2.jpg"), 5);
        assert_eq!(zip_entry_size(&path, "page_10.jpg"), 10);
        assert_eq!(zip_entry_size(&path, "missing.jpg"), -1);

        let images = zip_list_images_sorted(&path).unwrap();
        assert_eq!(images, vec!["page_2.jpg", "page_10.jpg"]);

        let extracted = zip_extract_entry(&path, "page_2.jpg").unwrap();
        assert_eq!(extracted, b"hello");

        let _ = std::fs::remove_file(&path);
    }
}
