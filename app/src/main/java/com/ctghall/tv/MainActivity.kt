package com.ctghall.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ctghall.tv.ui.PlayerScreen
import com.ctghall.tv.ui.TvHomeScreen
import com.ctghall.tv.ui.TvViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: TvViewModel = viewModel()
            val state by vm.uiState.collectAsState()

            androidx.compose.runtime.DisposableEffect(vm) {
                val callback = object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() {
                        val current = vm.uiState.value
                        when {
                            current.playingItem != null -> vm.stopPlayback()
                            current.showSettings -> vm.toggleSettings(false)
                            vm.navigateUpFolder() -> Unit
                            else -> {
                                isEnabled = false
                                onBackPressedDispatcher.onBackPressed()
                                isEnabled = true
                            }
                        }
                    }
                }
                onBackPressedDispatcher.addCallback(callback)
                onDispose { callback.remove() }
            }

            val playing = state.playingItem
            if (playing != null) {
                PlayerScreen(
                    item = playing,
                    onBack = { vm.stopPlayback() }
                )
            } else {
                TvHomeScreen(
                    state = state,
                    onSelectCategory = { vm.selectCategory(it) },
                    onOpenFolder = { vm.openFolder(it) },
                    onPlayItem = { vm.playItem(it) },
                    onItemFocused = { vm.onItemFocused(it) },
                    onNavigateUp = { vm.navigateUpFolder() },
                    onRefresh = { vm.refreshCurrent() },
                    onSearchChange = { vm.updateSearch(it) },
                    onToggleSettings = { vm.toggleSettings(it) },
                    onSaveApiKey = { vm.saveTmdbApiKey(it) }
                )
            }
        }
    }
}
