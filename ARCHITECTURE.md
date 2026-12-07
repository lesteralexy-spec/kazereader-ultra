# KazeReader Ultra — Kotlin + Rust Core (JNI) Architecture

**KazeReader Ultra** (`io.github.kazereader.ultra`, `v11.0-ultra-rust`) is a hybrid **Kotlin + Rust native (`libkaze_core.so`)** Android manga & light novel reader combining the strongest engineering components of **Futon** (`AppFuton/Futon`, Kotatsu fork) and **Mihon** (`mihonapp/mihon`, Tachiyomi successor).

---

## Why Kotlin + Rust Core (Direct JNI) Wins for Maximum Speed

| Layer | Language / Runtime | Responsibilities | Why It's Optimal |
|---|---|---|---|
| **Native Performance Core (`rust/kaze-core` → `libkaze_core.so`)** | **Rust** (`opt-level = 3`, thin LTO, 16 KB ELF alignment, stripped, zero-GC) | Zero-copy image border trimming (`AndroidBitmap_lockPixels` + SIMD file decode), single-syscall MIME + dimension probing, LRU-cached CBZ/ZIP archive indexing, Tokio + Reqwest (Rustls HTTP/2 + Brotli) direct-to-disk image streaming, Mihon rolling-chunk priority planning, native EMA source speed ranking, pruned Levenshtein title matching, SIMD BLAKE3 hashing | Zero JVM garbage collection pauses, LLVM NEON/AVX2 vectorization, direct OS socket-to-disk streaming, O(1) archive metadata lookups, zero JNA reflection overhead |
| **Android Shell & Unified Source Host (`app/`)** | **Kotlin** (R8 Full Mode, ART Profile, Material 3, Room, Hilt) | 1,200+ built-in `kotatsu-parsers-redo` sources, Mihon / Keiyoushi `.apk` extension runtime (`ChildFirstPathClassLoader`, `MihonInjektBridge`, native `HttpSource.client`), WebView Cloudflare solver, hardware-accelerated SSIV tile viewer, light novel & PDF readers | 100% native compatibility with both Futon/Kotatsu parsers and Mihon extensions with zero IPC/bridge penalty |

---

## Rust Native Engine (`rust/kaze-core/`) Modules

Compiled for all 4 Android ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) via `rust/kaze-core/build-android.sh` (Android NDK r28c, API 23+, 16 KB ELF page alignment) and exposed through [`KazeNativeCore`](app/src/main/kotlin/io/github/landwarderer/futon/core/rust/KazeNativeCore.kt):

1. **Zero-Copy Border Trimming & Single-Syscall Probing** ([`image_ops.rs`](rust/kaze-core/src/image_ops.rs), [`android_bitmap.rs`](rust/kaze-core/src/android_bitmap.rs))
   - Direct Rust SIMD file decoding (`zune-jpeg` / `image`) for cached JPEG/PNG/WebP/BMP/GIF files in [`EdgeDetector`](app/src/main/kotlin/io/github/landwarderer/futon/reader/domain/EdgeDetector.kt) — zero JVM `Bitmap` allocation.
   - Zero-copy `AndroidBitmap_lockPixels` (`libjnigraphics`) scanning for `RGBA_8888` & `RGB_565` bitmaps (covering AVIF, JXL, and ZIP entries), supporting both white and dark manga margins.
   - Single-syscall magic-byte MIME & zero-decode dimension probing wired into [`BitmapDecoderCompat`](app/src/main/kotlin/io/github/landwarderer/futon/core/image/BitmapDecoderCompat.kt) (replaces 3 sequential file opens + `BitmapFactory` bounds decoding).
2. **Zero-GC Rust HTTP/2 + Rustls Direct-to-Disk Image Streamer** ([`http_fastpath.rs`](rust/kaze-core/src/http_fastpath.rs))
   - Persistent multi-threaded Tokio runtime + `reqwest::Client` (`rustls-tls-webpki-roots`, HTTP/2 adaptive window, Brotli/Gzip, TCP `nodelay`, 16 idle connections/host).
   - Wired safely into [`PageLoader`](app/src/main/kotlin/io/github/landwarderer/futon/reader/domain/PageLoader.kt) (`tryRustHttpFetch`) + [`LocalStorageCache`](app/src/main/kotlin/io/github/landwarderer/futon/local/data/LocalStorageCache.kt) (`setWithNativeFetch`) for direct non-intercepted parser requests, with automatic seamless fallback to OkHttp for proxies, custom `ParserMangaRepository.intercept()` descramblers, or Cloudflare challenges.
3. **LRU-Cached CBZ/ZIP Archive Engine** ([`zip_index.rs`](rust/kaze-core/src/zip_index.rs))
   - Maintains an `mtime`-validated native LRU cache (64 archives) of ZIP central directories so `PageLoader.exists()` / `isTargetNotEmpty()` checks run in O(1) native RAM instead of re-opening `java.util.zip.ZipFile` on every page turn.
4. **Native Mihon Rolling-Chunk Priority Planner & EMA Source Speed Ranker** ([`prefetch_engine.rs`](rust/kaze-core/src/prefetch_engine.rs))
   - Packs Mihon-inspired `next → prev → ahead → behind` rolling-chunk (`1 → 6`) schedules and active keep windows into flat primitive `LongArray`s for [`RollingPrefetchPlanner`](app/src/main/kotlin/io/github/landwarderer/futon/reader/domain/RollingPrefetchPlanner.kt).
   - Tracks EMA latency + 3-minute soft circuit-breaker penalties inside a native `parking_lot::RwLock<HashMap>` and ranks 1,200+ unified sources in a single JNI call for [`SourceSpeedTracker`](app/src/main/kotlin/io/github/landwarderer/futon/search/domain/SourceSpeedTracker.kt) and [`SearchViewModel`](app/src/main/kotlin/io/github/landwarderer/futon/search/ui/multi/SearchViewModel.kt).
5. **Pruned Levenshtein Title Matching & Zero-Allocation Natural Sorting** ([`text_ops.rs`](rust/kaze-core/src/text_ops.rs))
   - Two-row O(min(m, n)) Unicode Levenshtein engine with length-bound pruning wired into [`SourceReplacementMatching`](app/src/main/kotlin/io/github/landwarderer/futon/alternatives/domain/SourceReplacementMatching.kt), plus zero-allocation [`AlphanumComparator`](app/src/main/kotlin/io/github/landwarderer/futon/core/util/AlphanumComparator.kt).
6. **Hardware-Accelerated BLAKE3 Hashing** ([`hash_ops.rs`](rust/kaze-core/src/hash_ops.rs))
   - NEON/AVX2 SIMD 256-bit byte and streaming file hashing.

---

## Kotlin-Side Unified Engine Upgrades (Carried Forward from v10.0-ultra)

- **Dual-Lane `PageLoader`**: Separate `activeSemaphore(4)` vs `prefetchSemaphore(6)` so visible pages never wait behind background prefetches, adaptive `6/12/16`-page RAM window, and native Mihon `httpSource.client` + `imageRequest()` routing across `PageLoader`, `DownloadWorker`, and `MangaPageFetcher`.
- **12× Parallel Unified Global Search**: `12s` per-source timeout isolation (`withTimeoutOrNull`), concurrent local + online search, one-tap **All (Unified) / Built-in Only / Mihon Only** scope filter, and fixed N+1 SQLite tag-blacklist query bug.
- **High-Throughput Network Stack**: Lock-free 5-min TTL [`CachingDns`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/CachingDns.kt) + [`DoHManager`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/DoHManager.kt), `Dispatcher(128 / 16 per host)`, `ConnectionPool(32, 5 min)`, HTTP/2 keep-alive.
- **Turbo Mihon Bridge, Downloads & Library Updates**: Parallel `getMangaDetails()` + `getChapterList()` in [`MihonMangaRepository`](app/src/main/kotlin/io/github/landwarderer/futon/mihon/MihonMangaRepository.kt), 8× concurrent page downloads in [`DownloadWorker`](app/src/main/kotlin/io/github/landwarderer/futon/download/ui/worker/DownloadWorker.kt), 10× parallel update checks in [`TrackWorker`](app/src/main/kotlin/io/github/landwarderer/futon/tracker/work/TrackWorker.kt).

---

## Rebuilding the Rust Core

```bash
# 1. Run Rust unit tests on host
cargo test --manifest-path rust/kaze-core/Cargo.toml

# 2. Cross-compile libkaze_core.so for arm64-v8a, armeabi-v7a, x86_64, x86
./rust/kaze-core/build-android.sh

# 3. Run Android unit tests + build R8-optimized Release APK
./gradlew testDebugUnitTest assembleRelease
```

---

## Attribution & Licensing

- Built on **[Futon](https://github.com/AppFuton/Futon)** (fork of [Kotatsu](https://github.com/KotatsuApp/Kotatsu)), licensed under GPL-3.0.
- Rolling-chunk priority prefetch planner adapted from **[Mihon](https://github.com/mihonapp/mihon)** (`HttpPageLoader`), Copyright Mihon Open Source Project, licensed under Apache-2.0.
