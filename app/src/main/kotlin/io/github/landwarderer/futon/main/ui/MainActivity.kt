package io.github.landwarderer.futon.main.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import dagger.hilt.android.AndroidEntryPoint
import io.github.landwarderer.futon.backups.ui.periodical.PeriodicalBackupService
import io.github.landwarderer.futon.browser.AdListUpdateService
import io.github.landwarderer.futon.cinema.ui.KazeCinemaRootScreen
import io.github.landwarderer.futon.cinema.ui.KazeCinemaViewModel
import io.github.landwarderer.futon.core.exceptions.resolve.SnackbarErrorObserver
import io.github.landwarderer.futon.core.model.LocalMangaSource
import io.github.landwarderer.futon.core.model.LocalNovelSource
import io.github.landwarderer.futon.core.model.getTitle
import io.github.landwarderer.futon.core.nav.router
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.ui.BaseActivity
import io.github.landwarderer.futon.core.util.ext.observeEvent
import io.github.landwarderer.futon.core.util.ext.printStackTraceDebug
import io.github.landwarderer.futon.databinding.ActivityMainBinding
import io.github.landwarderer.futon.details.service.MangaPrefetchService
import io.github.landwarderer.futon.local.ui.LocalIndexUpdateService
import io.github.landwarderer.futon.local.ui.LocalStorageCleanupWorker
import io.github.landwarderer.futon.onboarding.ui.OnboardingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.parsers.model.Manga
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : BaseActivity<ActivityMainBinding>() {

	@Inject
	lateinit var settings: AppSettings

	private val mainViewModel by viewModels<MainViewModel>()
	private val cinemaViewModel by viewModels<KazeCinemaViewModel>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(ActivityMainBinding.inflate(layoutInflater))

		val exitCallback = ExitCallback(this, viewBinding.container)
		onBackPressedDispatcher.addCallback(exitCallback)

		updateSystemBarAppearance(isPaperLight = settings.isCinemaPaperMode)

		viewBinding.composeRoot.apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				KazeCinemaRootScreen(
					viewModel = cinemaViewModel,
					onPaperModeChanged = ::updateSystemBarAppearance,
					onSearchOpenChanged = exitCallback::setSearchOpen,
					onOpenDetails = { manga -> router.openDetails(manga) },
					onOpenReader = { manga -> router.openReader(manga) },
					onOpenSourceFullList = { source ->
						router.openList(source, null, null, source.getTitle(this@MainActivity))
					},
					onOpenSearchEverywhere = { query -> router.openSearch(query) },
					onOpenSearchInSource = { source, query -> router.openSearch(source, query) },
					onOpenCatalog = { router.openSourcesCatalog() },
					onOpenExtensions = { router.openExtensionDownloader() },
					onOpenDownloads = { router.openDownloads() },
					onOpenHistory = { router.openHistory() },
					onOpenBookmarks = { router.openBookmarks() },
					onOpenLocal = { isNovel ->
						router.openList(if (isNovel) LocalNovelSource else LocalMangaSource, null, null)
					},
					onOpenSettings = { router.openSettings() },
					onOpenAbout = { router.openAboutSettings() },
					onShowFavoriteDialog = { mangas -> router.showFavoriteDialog(mangas) },
					onShowDownloadDialog = { mangas -> router.showDownloadDialog(mangas, viewBinding.container) },
				)
			}
		}

		if (savedInstanceState == null) {
			onFirstStart()
		}

		lifecycleScope.launch {
			lifecycle.withResumed {
				mainViewModel.onOpenReader.observeEvent(this@MainActivity, ::onOpenReader)
				mainViewModel.onError.observeEvent(this@MainActivity, SnackbarErrorObserver(viewBinding.container, null))
				mainViewModel.onShowOnboarding.observeEvent(this@MainActivity) {
					startActivity(Intent(this@MainActivity, OnboardingActivity::class.java))
				}
			}
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		// Compose handles all edge-to-edge WindowInsets directly (statusBars, navigationBars, ime)
		return insets
	}

	private fun updateSystemBarAppearance(isPaperLight: Boolean) {
		val controller = WindowCompat.getInsetsController(window, window.decorView)
		controller.isAppearanceLightStatusBars = isPaperLight
		controller.isAppearanceLightNavigationBars = isPaperLight
	}

	private fun onOpenReader(manga: Manga) {
		router.openReader(manga)
	}

	private fun onFirstStart() = try {
		lifecycleScope.launch(Dispatchers.Main) {
			withContext(Dispatchers.IO) {
				LocalStorageCleanupWorker.enqueue(applicationContext)
			}
			withResumed {
				MangaPrefetchService.prefetchLast(this@MainActivity)
				requestNotificationsPermission()
				startService(Intent(this@MainActivity, LocalIndexUpdateService::class.java))
				startService(Intent(this@MainActivity, PeriodicalBackupService::class.java))
				if (settings.isAdBlockEnabled) {
					startService(Intent(this@MainActivity, AdListUpdateService::class.java))
				}
			}
		}
	} catch (e: IllegalStateException) {
		e.printStackTraceDebug("MainActivity::onFirstStart")
	}

	private fun requestNotificationsPermission() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
				this,
				Manifest.permission.POST_NOTIFICATIONS,
			) != PERMISSION_GRANTED
		) {
			ActivityCompat.requestPermissions(
				this,
				arrayOf(Manifest.permission.POST_NOTIFICATIONS),
				1,
			)
		}
	}
}
