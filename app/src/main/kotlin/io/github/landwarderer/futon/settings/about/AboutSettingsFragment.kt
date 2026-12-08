package io.github.landwarderer.futon.settings.about

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import androidx.preference.Preference
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import io.github.landwarderer.futon.BuildConfig
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.core.nav.router
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.rust.KazeNativeCore
import io.github.landwarderer.futon.core.ui.BasePreferenceFragment
import nl.dionsegijn.konfetti.core.models.Shape
import nl.dionsegijn.konfetti.xml.KonfettiView
import nl.dionsegijn.konfetti.xml.image.DrawableImage
import kotlin.random.Random

@AndroidEntryPoint
class AboutSettingsFragment : BasePreferenceFragment(R.string.about) {

	private val viewModel by viewModels<AboutSettingsViewModel>()
	private var versionClickCount = 0
	private lateinit var konfettiView: KonfettiView

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		addPreferencesFromResource(R.xml.pref_about)
		findPreference<Preference>(AppSettings.KEY_APP_VERSION)?.run {
			title = getString(R.string.app_version, BuildConfig.VERSION_NAME)
		}
		findPreference<Preference>(AppSettings.KEY_RUST_CORE_STATUS)?.run {
			val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
			summary = if (KazeNativeCore.isLoaded) {
				getString(R.string.rust_core_active_summary, KazeNativeCore.getEngineVersion(), abi)
			} else {
				getString(R.string.rust_core_fallback_summary)
			}
		}
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	): View {
		val list = super.onCreateView(inflater, container, savedInstanceState)
		konfettiView = KonfettiView(requireContext()).apply {
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT
			)
			// Ensure it doesn't consume clicks
			isClickable = false
			isFocusable = false
		}
		return FrameLayout(requireContext()).apply {
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT
			)
			addView(list)
			addView(konfettiView)
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
	}

	override fun onDestroyView() {
		(view as? ViewGroup)?.removeView(konfettiView)
		super.onDestroyView()
	}

	override fun onPreferenceTreeClick(preference: Preference): Boolean {
		return when (preference.key) {
			AppSettings.KEY_APP_VERSION -> {
				versionClickCount++
				if (versionClickCount == 8) {
					versionClickCount = 0
					triggerEasterEgg()
				}
				true
			}

			AppSettings.KEY_RUST_CORE_STATUS -> {
				val message = if (KazeNativeCore.isLoaded) {
					val t0 = System.nanoTime()
					val hash = KazeNativeCore.blake3Hex("KazeReader-Ultra-Rust-JNI".toByteArray())?.take(12) ?: "err"
					val sorted = KazeNativeCore.naturalSortOrder(arrayOf("Ch. 10", "Ch. 2", "Ch. 1"))?.joinToString(",") ?: "err"
					val elapsedUs = (System.nanoTime() - t0) / 1_000L
					"Rust JNI Verified (${elapsedUs}µs) · ${KazeNativeCore.getEngineVersion()} · BLAKE3=$hash · sort=[$sorted]"
				} else {
					"Rust native library not loaded (JVM fallback active)"
				}
				Snackbar.make(listView, message, Snackbar.LENGTH_LONG).show()
				true
			}

			AppSettings.KEY_ABOUT_ONBOARDING -> {
				router.openOnboarding()
				true
			}

			AppSettings.KEY_LINK_WEBLATE -> {
				openLink(R.string.url_weblate, preference.title)
				true
			}

			AppSettings.KEY_LINK_GITHUB -> {
				openLink(R.string.url_github, preference.title)
				true
			}

			AppSettings.KEY_LINK_MANUAL -> {
				openLink(R.string.url_user_manual, preference.title)
				true
			}

			else -> super.onPreferenceTreeClick(preference)
		}
	}

	private fun triggerEasterEgg() {
		val drawable = ContextCompat.getDrawable(requireContext(), R.drawable.unicorn)
		if (drawable == null) {
			Snackbar.make(listView, "Failed to load unicorn drawable", Snackbar.LENGTH_SHORT).show()
			return
		}

		val coreImage = DrawableImage(drawable, drawable.intrinsicWidth, drawable.intrinsicHeight)
		val drawableShape = Shape.DrawableShape(coreImage, tint = false, applyAlpha = true)

		val presets = listOf(
			Presets.festive(drawableShape),
			Presets.explode(drawableShape),
			Presets.parade(drawableShape),
			Presets.rain(drawableShape)
		)

		val randomPreset = presets[Random.nextInt(presets.size)]
		konfettiView.start(randomPreset)
	}

	private fun openLink(
		@StringRes url: Int,
		title: CharSequence?
	): Boolean = if (router.openExternalBrowser(getString(url), title)) {
		true
	} else {
		Snackbar.make(listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT).show()
		false
	}
}
