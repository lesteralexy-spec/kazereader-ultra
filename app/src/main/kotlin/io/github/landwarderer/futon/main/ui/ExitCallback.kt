package io.github.landwarderer.futon.main.ui

import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.prefs.observeAsFlow
import io.github.landwarderer.futon.main.ui.owners.BottomNavOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

class ExitCallback(
	private val activity: MainActivity,
	private val snackbarHost: View,
) : OnBackPressedCallback(false) {

	private var job: Job? = null
	private val isSearchOpen = MutableStateFlow(false)
	private val isDisabledByTimeout = MutableStateFlow(false)

	init {
		activity.lifecycleScope.launch {
			combine(
				observeSettings(),
				isSearchOpen,
				isDisabledByTimeout,
			) { enabledInSettings, searchOpen, disabledTemporary ->
				enabledInSettings && !searchOpen && !disabledTemporary
			}.collect {
				isEnabled = it
			}
		}
	}

	fun setSearchOpen(isOpen: Boolean) {
		isSearchOpen.value = isOpen
	}

	override fun handleOnBackPressed() {
		job?.cancel()
		job = activity.lifecycleScope.launch {
			resetExitConfirmation()
		}
	}

	private suspend fun resetExitConfirmation() {
		isDisabledByTimeout.value = true
		val snackbar = Snackbar.make(snackbarHost, R.string.confirm_exit, Snackbar.LENGTH_INDEFINITE)
		snackbar.anchorView = (activity as? BottomNavOwner)?.bottomNav
		snackbar.show()
		delay(2000)
		snackbar.dismiss()
		isDisabledByTimeout.value = false
	}

	private fun observeSettings(): Flow<Boolean> = activity.settings
		.observeAsFlow(AppSettings.KEY_EXIT_CONFIRM) { isExitConfirmationEnabled }
		.flowOn(Dispatchers.IO)
}
