# KazeReader Ultra — Architecture & Performance Engineering

**KazeReader Ultra** (`io.github.kazereader.ultra`) combines the strongest engineering components of **Futon** (`AppFuton/Futon`, Kotatsu fork) and **Mihon** (`mihonapp/mihon`, Tachiyomi successor) into a single, unified, ultra-fast Android manga & light novel reader.

---

## Why This Hybrid Architecture Wins for Maximum Performance

When unifying both ecosystems (1,200+ built-in Kotatsu-Redo parsers + Mihon/Keiyoushi extension APKs + fast parallel global search), three architectural options exist:

| Architecture Option | Pros | Bottlenecks / Trade-offs | Verdict |
|---|---|---|---|
| **Futon Base + Mihon Performance Engine (Chosen)** | Already ships both `kotatsu-parsers-redo` (1,200+ built-in sources) and a full `mihon/` extension runtime (`ChildFirstPathClassLoader`, `MihonInjektBridge`, `MihonMangaRepository`), plus light novels, PDF, Room DB, Hilt DI, Material 3. | Upstream Futon had major hot-path bottlenecks (3-slot shared page semaphore, stalling `onIdle()` prefetch, 4-slot global search with 60s stalls, N+1 DB queries in search, sequential Mihon details/chapters, bypassed Mihon image clients). | **Best choice** — eliminating Futon's hot-path bottlenecks and porting Mihon's rolling-chunk scheduler yields native dual-ecosystem coverage + maximum speed. |
| **Mihon Base + Ported Kotatsu Parsers** | Clean multi-module Compose + SQLDelight + Metro DI + Baseline Profile + `HttpPageLoader`. | Does not include Kotatsu's parser runtime (`MangaLoaderContext`, domain mirrors, captcha/CloudFlare WebView flow, novels, PDF). Re-implementing the entire Kotatsu host bridge from scratch adds high risk and maintenance overhead. | Strong for Mihon-only, high friction for unified sources. |
| **Brand-New Compose App from Scratch** | Minimal APK size, zero legacy XML views. | Rebuilding battle-tested readers (SSIV tiled zooming, webtoon, double-page, EPUB/novel/PDF, CloudFlare solver, backups, trackers, extension sandboxing) loses years of edge-case hardening. | Lower real-world source/reader compatibility. |

---

## Key Performance & Unified-Source Upgrades Engineered

### 1. Mihon-Inspired Dual-Lane Rolling-Chunk Page Engine
- **[`RollingPrefetchPlanner`](app/src/main/kotlin/io/github/landwarderer/futon/reader/domain/RollingPrefetchPlanner.kt)**: Adapted from Mihon's `HttpPageLoader.rollingChunked` scheduler. Prioritizes pages strictly by reading urgency (`next -> prev -> ahead window -> behind buffer`) and ramps concurrency progressively (`1 -> 2 -> 3 -> ... -> 6`) while returning the active window ID set for instant stale-job cancellation.
- **[`PageLoader`](app/src/main/kotlin/io/github/landwarderer/futon/reader/domain/PageLoader.kt)**:
  - **Dual-lane concurrency**: Separate `activeSemaphore(4)` and `prefetchSemaphore(6)` ensure visible pages **never** wait behind background prefetches (eliminating priority inversion).
  - **Continuous pipelining & stale cancellation**: Replaced Futon's `counter == 0` idle stall with `planRollingPrefetch(pages, centerPos)` that cancels out-of-window speculative jobs when scrubbing fast.
  - **Adaptive RAM-aware window**: Dynamically scales prefetch depth (`6 / 12 / 16` pages) based on available device RAM.
  - **Native Mihon `HttpSource` image routing**: Routes `MihonMangaRepository` image requests directly through `httpSource.client` + `imageRequest()` (unlocking custom auth headers and image-descrambling interceptors) in `PageLoader`, `DownloadWorker`, and `MangaPageFetcher`.
- **[`ReaderViewModel`](app/src/main/kotlin/io/github/landwarderer/futon/reader/ui/ReaderViewModel.kt)**: Widened `BOUNDS_PAGE_OFFSET` (`2 -> 4`) and `PREFETCH_LIMIT` (`10 -> 14`) for seamless zero-wait chapter transitions.

### 2. Unified Ultrafast Parallel Global Search
- **[`SourceSpeedTracker`](app/src/main/kotlin/io/github/landwarderer/futon/search/domain/SourceSpeedTracker.kt)**: Tracks exponential moving average (EMA) latency and consecutive failures per source across both built-in parsers and Mihon extensions, applying a soft circuit-breaker cooldown (`3 min` after 3 consecutive failures) so fast, healthy sources always execute first.
- **[`SearchViewModel`](app/src/main/kotlin/io/github/landwarderer/futon/search/ui/multi/SearchViewModel.kt)**:
  - **3x concurrency**: Increased `MAX_PARALLELISM` from `4 -> 12`.
  - **12s per-source timeout isolation**: Uses `withTimeoutOrNull(12_000L)` so hung/dead sites cannot occupy search permits for 60s.
  - **Concurrent local + online start**: History, Favorites, and Local searches run in parallel with online sources instead of blocking online search start.
  - **Eliminated N+1 SQLite query bug**: Short-circuits `filterBlacklistedTags()` immediately when `tagsBlacklist` is empty (removing hundreds of sequential DB queries per global search).
- **[`SearchSourceScope`](app/src/main/kotlin/io/github/landwarderer/futon/search/domain/SearchSourceScope.kt)**: One-tap unified search filtering between **All sources (Unified)**, **Built-in sources only**, and **Mihon extensions only**.

### 3. High-Throughput Network & Caching DNS Stack
- **[`CachingDns`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/CachingDns.kt)** + **[`DoHManager`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/DoHManager.kt)**: Lock-free 5-minute TTL DNS cache (auto-invalidated on DoH provider changes) eliminates repeated DNS/DoH round-trips across parallel search and page bursts.
- **[`NetworkModule`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/NetworkModule.kt)**: Shared by both Kotatsu parsers and Mihon extensions (`MihonNetworkHelper` inherits the pool/dispatcher):
  - OkHttp `Dispatcher(maxRequests = 128, maxRequestsPerHost = 16)`
  - Warm `ConnectionPool(32, 5 min)` + HTTP/2 `pingInterval(20s)`
  - Tighter timeouts (`connect = 12s`, `read = 30s`)
- **[`CommonHeadersInterceptor`](app/src/main/kotlin/io/github/landwarderer/futon/core/network/CommonHeadersInterceptor.kt)**: Injects `MihonMangaRepository` headers for Mihon cover/fallback requests.

### 4. Turbocharged Mihon Extension Bridge, Downloads & Library Updates
- **[`MihonMangaRepository`](app/src/main/kotlin/io/github/landwarderer/futon/mihon/MihonMangaRepository.kt)**: Runs `getMangaDetails()` and `getChapterList()` **concurrently** (`coroutineScope { async }`) — cutting manga detail load latency in half; caches resolved `mihon://resolve` page URLs; removes hot-loop `Log.d` spam.
- **[`DownloadWorker`](app/src/main/kotlin/io/github/landwarderer/futon/download/ui/worker/DownloadWorker.kt)**: Doubled concurrent page downloads (`MAX_PAGES_PARALLELISM`: `4 -> 8`) + native Mihon image client support.
- **[`TrackWorker`](app/src/main/kotlin/io/github/landwarderer/futon/tracker/work/TrackWorker.kt)**: Boosted parallel library update checks (`MAX_PARALLELISM`: `6 -> 10`) while preserving per-source rate fairness.

---

## Attribution & Licensing

- Built on **[Futon](https://github.com/AppFuton/Futon)** (fork of [Kotatsu](https://github.com/KotatsuApp/Kotatsu)), licensed under GPL-3.0.
- Rolling-chunk priority prefetch planner adapted from **[Mihon](https://github.com/mihonapp/mihon)** (`HttpPageLoader`), Copyright Mihon Open Source Project, licensed under Apache-2.0.
