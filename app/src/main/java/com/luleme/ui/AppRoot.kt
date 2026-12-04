package com.quleme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.quleme.ui.navigation.NavGraph
import com.quleme.ui.navigation.Screen

sealed class AppEntryState {
    object Loading : AppEntryState()
    object Home : AppEntryState()
    object Locked : AppEntryState()
}

@Composable
fun AppRoot(
    viewModel: AppRootViewModel = hiltViewModel()
) {
    val entryState by viewModel.entryState.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.lockIfEnabled()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    key(entryState) {
        when (entryState) {
            AppEntryState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            }
            AppEntryState.Home -> NavGraph(startDestination = Screen.Home.route)
            AppEntryState.Locked -> NavGraph(startDestination = Screen.Lock.route)
        }
    }
}
