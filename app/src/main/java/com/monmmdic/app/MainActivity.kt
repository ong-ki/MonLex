package com.monmmdic.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monmmdic.app.data.DictionaryRepository
import com.monmmdic.app.ui.DictionaryTab
import com.monmmdic.app.ui.DictionaryViewModel
import com.monmmdic.app.ui.screens.DictionaryAppScreen
import com.monmmdic.app.ui.theme.MonMMDicTheme

class MainActivity : ComponentActivity() {

    private val repository: DictionaryRepository by lazy {
        DictionaryRepository(applicationContext)
    }

    private val viewModel: DictionaryViewModel by viewModels {
        DictionaryViewModel.Factory(repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // Opening the app always starts on a clean Home. Screen state is only restored when Android
        // recreates a running screen (rotation, theme change), not after the app was closed.
        val isRecreatedWhileRunning = lastNonConfigurationInstance != null
        super.onCreate(savedInstanceState.takeIf { isRecreatedWhileRunning })

        // Reopening from the recent apps list delivers the old intent again, with its old query.
        val isFromRecentApps = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !isFromRecentApps) {
            handleQueryIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            MonMMDicTheme(darkTheme = uiState.themeMode.isDark(isSystemInDarkTheme())) {
                DictionaryAppScreen(
                    uiState = uiState,
                    onQueryChange = viewModel::onQueryChange,
                    onClearQuery = viewModel::onClearQuery,
                    onApplyNormalizedQuery = viewModel::onApplyNormalizedQuery,
                    onSelectTheme = viewModel::onSelectTheme,
                    onSelectCategory = viewModel::onSelectCategory,
                    onSelectLetter = viewModel::onSelectLetter,
                    onSelectVowel = viewModel::onSelectVowel,
                    onSelectAllLetters = viewModel::onSelectAllLetters,
                    onResetFilters = viewModel::onResetFilters,
                    onSelectTab = viewModel::onSelectTab,
                    onOpenEntry = viewModel::onOpenEntry,
                    onGoHome = viewModel::onGoHome,
                    onCloseEntry = viewModel::onCloseEntry,
                    onToggleFavorite = viewModel::onToggleFavorite,
                    onClearRecents = viewModel::onClearRecents,
                    onOpenAddWord = viewModel::onOpenAddWord,
                    onCloseAddWord = viewModel::onCloseAddWord,
                    onSaveWord = viewModel::onSaveWord
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQueryIntent(intent)
    }

    private fun handleQueryIntent(intent: Intent?) {
        val incomingQuery = intent?.getStringExtra("query") ?: return
        viewModel.onCloseEntry()
        viewModel.onSelectTab(DictionaryTab.SEARCH)
        viewModel.onResetFilters()
        if (incomingQuery.isNotBlank()) {
            viewModel.onIncomingQuery(incomingQuery)
        }
    }
}
