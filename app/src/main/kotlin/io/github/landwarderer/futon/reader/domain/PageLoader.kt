package io.github.landwarderer.futon.reader.domain

import android.content.Context
import android.graphics.Rect
import android.net.Uri
import androidx.annotation.AnyThread
import androidx.annotation.CheckResult
import androidx.collection.LongSparseArray
import androidx.collection.set
import androidx.core.net.toFile
import androidx.core.net.toUri
import coil3.BitmapImage
import coil3.Image
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.toBitmap
import com.davemorrissey.labs.subscaleview.ImageSource
import dagger.hilt.android.ActivityRetainedLifecycle
import dagger.hilt.android.scopes.ActivityRetainedScoped
import io.github.landwarderer.futon.core.LocalizedAppContext
import io.github.landwarderer.futon.core.exceptions.resolve.CaptchaAutoResolveCoordinator
import io.github.landwarderer.futon.core.image.BitmapDecoderCompat
import io.github.landwarderer.futon.core.network.CommonHeaders
import io.github.landwarderer.futon.core.network.MangaHttpClient
import io.github.landwarderer.futon.core.network.imageproxy.ImageProxyInterceptor
import io.github.landwarderer.futon.core.parser.CachingMangaRepository
import io.github.landwarderer.futon.core.parser.MangaRepository
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.ui.image.TrimTransformation
import io.github.landwarderer.futon.core.util.FileSize
import io.github.landwarderer.futon.core.util.MimeTypes
import io.github.landwarderer.futon.core.util.ext.URI_SCHEME_ZIP
import io.github.landwarderer.futon.core.util.ext.cancelChildrenAndJoin
import io.github.landwarderer.futon.core.util.ext.compressToPNG
import io.github.landwarderer.futon.core.util.ext.ensureRamAtLeast
import io.github.landwarderer.futon.core.util.ext.ensureSuccess
import io.github.landwarderer.futon.core.util.ext.getCompletionResultOrNull
import io.github.landwarderer.futon.core.util.ext.isFileUri
import io.github.landwarderer.futon.core.util.ext.isNotEmpty
import io.github.landwarderer.futon.core.util.ext.isPowerSaveMode
import io.github.landwarderer.futon.core.util.ext.isZipUri
import io.github.landwarderer.futon.core.util.ext.lifecycleScope
import io.github.landwarderer.futon.core.util.ext.mangaSourceExtra
import io.github.landwarderer.futon.core.util.ext.printStackTraceDebug
import io.github.landwarderer.futon.core.util.ext.ramAvailable
import io.github.landwarderer.futon.core.util.ext.toMimeType
import io.github.landwarderer.futon.core.util.ext.use
import io.github.landwarderer.futon.core.util.ext.withProgress
import io.github.landwarderer.futon.core.util.progress.ProgressDeferred
import io.github.landwarderer.futon.download.ui.worker.DownloadSlowdownDispatcher
import io.github.landwarderer.futon.local.data.LocalStorageCache
import io.github.landwarderer.futon.local.data.PageCache
import io.github.landwarderer.futon.mihon.MihonMangaRepository
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.parsers.util.requireBody
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import io.github.landwarderer.futon.reader.ui.pager.ReaderPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.use
import org.jetbrains.annotations.Blocking
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import javax.inject.Inject
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

@ActivityRetainedScoped
class PageLoader @Inject constructor(
	@LocalizedAppContext private val context: Context,
	lifecycle: ActivityRetainedLifecycle,
	@MangaHttpClient private val okHttp: OkHttpClient,
	@PageCache private val cache: LocalStorageCache,
	private val coil: ImageLoader,
	private val settings: AppSettings,
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val imageProxyInterceptor: ImageProxyInterceptor,
	private val downloadSlowdownDispatcher: DownloadSlowdownDispatcher,
	private val captchaAutoResolveCoordinator: CaptchaAutoResolveCoordinator,
) {

	val loaderScope = lifecycle.lifecycleScope + InternalErrorHandler() + Dispatchers.IO

	private val tasks = ConcurrentHashMap<Long, ProgressDeferred<Uri, Float>>()
	private val prefetchJobs = ConcurrentHashMap<Long, Job>()

	// Dual-lane concurrency: user-visible pages NEVER wait behind speculative background prefetches.
	private val activeSemaphore = Semaphore(ACTIVE_LOAD_CONCURRENCY)
	private val prefetchSemaphore = Semaphore(PREFETCH_CONCURRENCY)

	private val convertLock = Mutex()
	private val planLock = Any()

	@Volatile
	private var rollingPrefetchJob: Job? = null

	@Volatile
	private var repository: MangaRepository? = null
	private val edgeDetector = EdgeDetector(context)

	fun isPrefetchApplicable(): Boolean {
		return repository is CachingMangaRepository
			&& settings.isPagesPreloadEnabled
			&& !context.isPowerSaveMode()
			&& !isLowRam()
	}

	/**
	 * Plans a Mihon-style rolling-chunk prefetch around [selectedIndex] and cancels stale
	 * speculative prefetches outside the active reading window.
	 */
	@AnyThread
	fun planRollingPrefetch(pages: List<ReaderPage>, selectedIndex: Int) {
		if (pages.isEmpty() || selectedIndex !in pages.indices) return
		val ahead = adaptivePrefetchWindow()
		val plan = RollingPrefetchPlanner.plan(
			items = pages,
			selectedIndex = selectedIndex,
			aheadCount = ahead,
			behindCount = PREFETCH_BEHIND_COUNT,
			startChunkSize = 1,
			maxChunkSize = PREFETCH_CONCURRENCY,
			includeSelected = false,
			idSelector = ReaderPage::id,
		)
		synchronized(planLock) {
			// Cancel speculative prefetch jobs outside the new reading window so bandwidth stays focused.
			val iterator = prefetchJobs.entries.iterator()
			while (iterator.hasNext()) {
				val (pageId, job) = iterator.next()
				if (pageId !in plan.windowIds) {
					job.cancel()
					iterator.remove()
					tasks[pageId]?.let { deferred ->
						if (deferred.isCancelled) {
							tasks.remove(pageId, deferred)
						}
					}
				}
			}
			rollingPrefetchJob?.cancel()
			rollingPrefetchJob = loaderScope.launch {
				for (chunk in plan.chunks) {
					coroutineScope {
						chunk.mapNotNull { readerPage ->
							val existing = tasks[readerPage.id]
							if (existing != null && !existing.isCancelled) {
								return@mapNotNull null
							}
							val mangaPage = readerPage.toMangaPage()
							val task = loadPageAsyncImpl(mangaPage, skipCache = false, isPrefetch = true)
							if (tasks.putIfAbsent(readerPage.id, task) == null) {
								prefetchJobs[readerPage.id] = task
								task.invokeOnCompletion { prefetchJobs.remove(readerPage.id, task) }
								task
							} else {
								task.cancel()
								null
							}
						}.joinAll()
					}
				}
			}
		}
	}

	@AnyThread
	fun prefetch(pages: List<ReaderPage>) = loaderScope.launch {
		if (pages.isEmpty()) return@launch
		val chunks = RollingPrefetchPlanner.rollingChunked(
			items = pages.take(adaptivePrefetchWindow()),
			startSize = 2,
			endSize = PREFETCH_CONCURRENCY,
		)
		for (chunk in chunks) {
			coroutineScope {
				chunk.mapNotNull { readerPage ->
					val existing = tasks[readerPage.id]
					if (existing != null && !existing.isCancelled) {
						return@mapNotNull null
					}
					val task = loadPageAsyncImpl(readerPage.toMangaPage(), skipCache = false, isPrefetch = true)
					if (tasks.putIfAbsent(readerPage.id, task) == null) {
						prefetchJobs[readerPage.id] = task
						task.invokeOnCompletion { prefetchJobs.remove(readerPage.id, task) }
						task
					} else {
						task.cancel()
						null
					}
				}.joinAll()
			}
		}
	}

	suspend fun loadPreview(page: MangaPage): ImageSource? {
		val preview = page.preview
		if (preview.isNullOrEmpty()) {
			return null
		}
		val request = ImageRequest.Builder(context)
			.data(preview)
			.mangaSourceExtra(page.source)
			.transformations(TrimTransformation())
			.build()
		return coil.execute(request).image?.toImageSource()
	}

	fun peekPreviewSource(preview: String?): ImageSource? {
		if (preview.isNullOrEmpty()) {
			return null
		}
		coil.memoryCache?.let { cache ->
			val key = MemoryCache.Key(preview)
			cache[key]?.image?.let {
				return if (it is BitmapImage) {
					ImageSource.cachedBitmap(it.toBitmap())
				} else {
					ImageSource.bitmap(it.toBitmap())
				}
			}
		}
		coil.diskCache?.let { cache ->
			cache.openSnapshot(preview)?.use { snapshot ->
				return ImageSource.file(snapshot.data.toFile())
			}
		}
		return null
	}

	fun loadPageAsync(page: MangaPage, force: Boolean): ProgressDeferred<Uri, Float> {
		var task = tasks[page.id]?.takeIf { it.isValid() }
		if (force) {
			task?.cancel()
			prefetchJobs.remove(page.id)?.cancel()
		} else if (task?.isCancelled == false) {
			// Promote from speculative prefetch to protected active task so window moves won't cancel it.
			prefetchJobs.remove(page.id)
			return task
		}
		task = loadPageAsyncImpl(page, skipCache = force, isPrefetch = false)
		tasks[page.id] = task
		return task
	}

	suspend fun updateCache(page: MangaPage) {
		val progress = MutableStateFlow(PROGRESS_UNDEFINED)
		// Runs when the reader is left, so it must never start a captcha solver.
		loadPageImpl(page, progress, isPrefetch = false, skipCache = true, mayStartVerification = false)
	}

	suspend fun loadPage(page: MangaPage, force: Boolean): Uri {
		return loadPageAsync(page, force).await()
	}

	@CheckResult
	suspend fun convertBimap(uri: Uri): Uri = convertLock.withLock {
		if (uri.isZipUri()) {
			runInterruptible(Dispatchers.IO) {
				ZipFile(uri.schemeSpecificPart).use { zip ->
					val entry = zip.getEntry(uri.fragment)
					context.ensureRamAtLeast(entry.size * 2)
					zip.getInputStream(entry).use {
						BitmapDecoderCompat.decode(it, MimeTypes.getMimeTypeFromExtension(entry.name))
					}
				}
			}.use { image ->
				cache.set(uri.toString(), image).toUri()
			}
		} else {
			val file = uri.toFile()
			runInterruptible(Dispatchers.IO) {
				context.ensureRamAtLeast(BitmapDecoderCompat.estimateDecodedSize(file))
				BitmapDecoderCompat.decode(file)
			}.use { image ->
				image.compressToPNG(file)
			}
			uri
		}
	}

	suspend fun getTrimmedBounds(uri: Uri): Rect? = runCatchingCancellable {
		edgeDetector.getBounds(ImageSource.uri(uri))
	}.onFailure { error ->
		error.printStackTraceDebug("PageLoader::getTrimmedBounds")
	}.getOrNull()

	suspend fun getPageUrl(page: MangaPage): String {
		return getRepository(page.source).getPageUrl(page)
	}

	suspend fun invalidate(clearCache: Boolean) {
		synchronized(planLock) {
			rollingPrefetchJob?.cancel()
			rollingPrefetchJob = null
		}
		prefetchJobs.clear()
		tasks.clear()
		loaderScope.cancelChildrenAndJoin()
		if (clearCache) {
			cache.clear()
		}
	}

	private fun loadPageAsyncImpl(
		page: MangaPage,
		skipCache: Boolean,
		isPrefetch: Boolean,
	): ProgressDeferred<Uri, Float> {
		val progress = MutableStateFlow(PROGRESS_UNDEFINED)
		val deferred = loaderScope.async {
			try {
				loadPageImpl(
					page = page,
					progress = progress,
					isPrefetch = isPrefetch,
					skipCache = skipCache,
				)
			} catch (e: CancellationException) {
				throw e
			}
		}
		return ProgressDeferred(deferred, progress)
	}

	@Synchronized
	private fun getRepository(source: MangaSource): MangaRepository {
		val result = repository
		return if (result != null && result.source == source) {
			result
		} else {
			mangaRepositoryFactory.create(source).also { repository = it }
		}
	}

	private suspend fun loadPageImpl(
		page: MangaPage,
		progress: MutableStateFlow<Float>,
		isPrefetch: Boolean,
		skipCache: Boolean,
		mayStartVerification: Boolean = !isPrefetch,
	): Uri {
		val laneSemaphore = if (isPrefetch) prefetchSemaphore else activeSemaphore
		return laneSemaphore.withPermit {
			captchaAutoResolveCoordinator.runWithVerification(mayStartVerification) {
				loadPageAttempt(page, progress, isPrefetch, skipCache)
			}
		}
	}

	private suspend fun loadPageAttempt(
		page: MangaPage,
		progress: MutableStateFlow<Float>,
		isPrefetch: Boolean,
		skipCache: Boolean,
	): Uri {
		val repo = getRepository(page.source)
		val pageUrl = repo.getPageUrl(page)
		check(pageUrl.isNotBlank()) { "Cannot obtain full image url for $page" }
		if (!skipCache) {
			cache[pageUrl]?.let { return it.toUri() }
		}
		val uri = pageUrl.toUri()
		return when {
			uri.isZipUri() -> if (uri.scheme == URI_SCHEME_ZIP) {
				uri
			} else { // legacy uri
				uri.buildUpon().scheme(URI_SCHEME_ZIP).build()
			}

			uri.isFileUri() -> uri
			else -> {
				if (isPrefetch) {
					downloadSlowdownDispatcher.delay(page.source)
				}
				val cachedFile = tryRustHttpFetch(repo, pageUrl) ?: executeImageRequest(repo, page, pageUrl)
					.ensureSuccess()
					.use { response ->
						response.requireBody().withProgress(progress).use {
							cache.set(pageUrl, it.source(), it.contentType()?.toMimeType())
						}
					}
				val fileUri = cachedFile.toUri()
				// Android BitmapRegionDecoder (SSIV) cannot natively decode AVIF tiles on most devices;
				// convert AVIF pages to PNG immediately so Hitomi.La & modern AVIF sources open with zero errors.
				if (BitmapDecoderCompat.probeMimeType(cachedFile)?.subtype.equals("avif", ignoreCase = true)) {
					runCatchingCancellable { convertBimap(fileUri) }.getOrDefault(fileUri)
				} else {
					fileUri
				}
			}
		}
	}

	/**
	 * Zero-GC Rust HTTP/2 + Rustls direct-to-disk streaming fast path for standard parsers
	 * that do not override OkHttp `intercept()`, with direct network routing and no image proxy.
	 * Any non-2xx / Cloudflare / HTML response returns `null` so OkHttp fallback handles it seamlessly.
	 */
	private suspend fun tryRustHttpFetch(
		repo: MangaRepository,
		pageUrl: String,
	): File? {
		if (!io.github.landwarderer.futon.core.rust.KazeNativeCore.isLoaded) return null
		if (settings.imagesProxy != -1 || settings.isSSLBypassEnabled) return null
		val parserRepo = repo as? io.github.landwarderer.futon.core.parser.ParserMangaRepository ?: return null
		if (parserRepo.hasCustomInterceptor) return null

		val httpUrl = pageUrl.toHttpUrlOrNull() ?: return null
		val proxies = runCatching { okHttp.proxySelector.select(httpUrl.toUri()) }.getOrNull()
		if (proxies != null && proxies.any { it.type() != java.net.Proxy.Type.DIRECT }) return null

		val headers = LinkedHashMap<String, String>()
		headers[CommonHeaders.ACCEPT] = "image/avif,image/webp,image/png;q=0.9,image/jpeg,*/*;q=0.8"
		parserRepo.getRequestHeaders().let { h ->
			for (i in 0 until h.size) {
				headers[h.name(i)] = h.value(i)
			}
		}
		parserRepo.getConfig().cloudFlareUserAgent?.let {
			headers[CommonHeaders.USER_AGENT] = it
		}
		if (CommonHeaders.USER_AGENT !in headers) {
			headers[CommonHeaders.USER_AGENT] = org.koitharu.kotatsu.parsers.network.UserAgents.CHROME_MOBILE
		}
		if (CommonHeaders.REFERER !in headers) {
			if (httpUrl.host.endsWith("gold-usergeneratedcontent.net", ignoreCase = true)) {
				headers[CommonHeaders.REFERER] = "https://hitomi.la/"
			} else {
				runCatching { java.net.IDN.toASCII(parserRepo.domain) }.getOrNull()?.let { idn ->
					headers[CommonHeaders.REFERER] = "https://$idn/"
				}
			}
		}
		val cookies = okHttp.cookieJar.loadForRequest(httpUrl)
		if (cookies.isNotEmpty()) {
			headers["Cookie"] = cookies.joinToString("; ") { "${it.name}=${it.value}" }
		}

		return runCatchingCancellable {
			cache.setWithNativeFetch(pageUrl) { destFile ->
				io.github.landwarderer.futon.core.rust.KazeNativeCore.fetchUrlToFile(
					url = pageUrl,
					headers = headers,
					destFile = destFile,
					timeoutMs = RUST_FETCH_TIMEOUT_MS,
				)
			}
		}.getOrNull()
	}

	/**
	 * Routes Mihon extensions through their native OkHttpClient + imageRequest() so extension-level
	 * auth headers and image descrambling interceptors execute cleanly at full speed.
	 */
	private suspend fun executeImageRequest(
		repo: MangaRepository,
		page: MangaPage,
		pageUrl: String,
	): Response {
		if (repo is MihonMangaRepository) {
			val mihonClient = repo.getImageClient()
			if (mihonClient != null) {
				val mihonRequest = repo.createPageRequest(pageUrl, page)
				return mihonClient.newCall(mihonRequest).await()
			}
		}
		val request = createPageRequest(pageUrl, page.source)
		return imageProxyInterceptor.interceptPageRequest(request, okHttp)
	}

	private fun adaptivePrefetchWindow(): Int {
		val ramMb = context.ramAvailable / FileSize.MEGABYTES.convert(1L, FileSize.BYTES)
		return when {
			ramMb >= PREFETCH_HIGH_RAM_MB -> PREFETCH_LIMIT_HIGH_RAM
			ramMb >= PREFETCH_MEDIUM_RAM_MB -> PREFETCH_LIMIT_DEFAULT
			else -> PREFETCH_LIMIT_LOW_RAM
		}
	}

	private fun isLowRam(): Boolean {
		return context.ramAvailable <= FileSize.MEGABYTES.convert(PREFETCH_MIN_RAM_MB, FileSize.BYTES)
	}

	private fun Image.toImageSource(): ImageSource = if (this is BitmapImage) {
		ImageSource.cachedBitmap(toBitmap())
	} else {
		ImageSource.bitmap(toBitmap())
	}

	private fun Deferred<Uri>.isValid(): Boolean {
		return getCompletionResultOrNull()?.map { uri ->
			uri.exists() && uri.isTargetNotEmpty()
		}?.getOrDefault(false) != false
	}

	private class InternalErrorHandler : AbstractCoroutineContextElement(CoroutineExceptionHandler),
		CoroutineExceptionHandler {

		override fun handleException(context: CoroutineContext, exception: Throwable) {
			exception.printStackTraceDebug("PageLoader::handleException")
		}
	}

	companion object {

		private const val PROGRESS_UNDEFINED = -1f
		private const val ACTIVE_LOAD_CONCURRENCY = 4
		private const val PREFETCH_CONCURRENCY = 6
		private const val PREFETCH_BEHIND_COUNT = 2
		private const val PREFETCH_LIMIT_LOW_RAM = 6
		private const val PREFETCH_LIMIT_DEFAULT = 12
		private const val PREFETCH_LIMIT_HIGH_RAM = 16
		private const val PREFETCH_MIN_RAM_MB = 80L
		private const val PREFETCH_MEDIUM_RAM_MB = 256L
		private const val PREFETCH_HIGH_RAM_MB = 768L
		private const val RUST_FETCH_TIMEOUT_MS = 20_000L

		fun createPageRequest(pageUrl: String, mangaSource: MangaSource) = Request.Builder()
			.url(pageUrl)
			.get()
			.header(CommonHeaders.ACCEPT, "image/avif,image/webp,image/png;q=0.9,image/jpeg,*/*;q=0.8")
			.cacheControl(CommonHeaders.CACHE_CONTROL_NO_STORE)
			.tag(MangaSource::class.java, mangaSource)
			.build()


		@Blocking
		private fun Uri.exists(): Boolean = when {
			isFileUri() -> toFile().exists()
			isZipUri() -> {
				val file = File(requireNotNull(schemeSpecificPart))
				val entry = fragment
				if (!file.exists() || entry.isNullOrEmpty()) {
					false
				} else {
					val nativeSize = io.github.landwarderer.futon.core.rust.KazeNativeCore.zipEntrySizeOrNull(file, entry)
					if (nativeSize != null) {
						nativeSize >= 0L
					} else {
						ZipFile(file).use { it.getEntry(entry) != null }
					}
				}
			}

			else -> false
		}

		@Blocking
		private fun Uri.isTargetNotEmpty(): Boolean = when {
			isFileUri() -> toFile().isNotEmpty()
			isZipUri() -> {
				val file = File(requireNotNull(schemeSpecificPart))
				val entry = fragment
				if (!file.exists() || entry.isNullOrEmpty()) {
					false
				} else {
					val nativeSize = io.github.landwarderer.futon.core.rust.KazeNativeCore.zipEntrySizeOrNull(file, entry)
					if (nativeSize != null) {
						nativeSize > 0L
					} else {
						ZipFile(file).use { (it.getEntry(entry)?.size ?: 0L) != 0L }
					}
				}
			}

			else -> false
		}
	}
}
