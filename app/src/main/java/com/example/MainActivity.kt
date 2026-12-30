package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.ui.MainUiState
import com.example.ui.TradingViewModel
import com.example.ui.screens.ChartsScreen
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.TradeScreen
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TradePulseTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: TradingViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()

            TradePulseTheme(darkTheme = state.settings.darkTheme) {
                TradePulseApp(state = state, vm = vm)
            }
        }
    }
}

@Composable
private fun TradePulseApp(
    state: MainUiState,
    vm: TradingViewModel,
) {
    val semantic = LocalTradingColors.current

    // Auto-dismiss transient execution notices
    LaunchedEffect(state.notice?.id) {
        if (state.notice != null) {
            delay(3600L)
            vm.dismissNotice()
        }
    }

    // Back press on secondary tabs returns to Home
    BackHandler(enabled = state.isConnected && state.currentTab != AppTab.HOME) {
        vm.selectTab(AppTab.HOME)
    }

    if (!state.isConnected) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                ConnectScreen(
                    settings = state.settings,
                    isConnecting = state.isConnecting,
                    errorMessage = state.connectError,
                    onToggleTheme = vm::toggleTheme,
                    onQuickDemo = vm::quickStartDemo,
                    onConnect = vm::connect,
                    onClearError = vm::clearConnectError,
                    hasConfiguredSecrets = state.hasConfiguredSecrets,
                    secretsLoadedSummary = state.secretsLoadedSummary,
                    secretsHasToken = state.secretsHasToken,
                    secretsHasPassword = state.secretsHasPassword,
                    secretsCanAutoLogin = state.secretsCanAutoLogin,
                    onConnectFromSecrets = vm::connectFromSecrets,
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = state.currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        openCount = state.positions.size,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = state.currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { vm.selectTab(tab) },
                                        icon = {
                                            TabIconWithBadge(
                                                tab = tab,
                                                selected = selected,
                                                openCount = state.positions.size,
                                            )
                                        },
                                        label = { Text(tab.label) },
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (state.currentTab) {
                            AppTab.HOME -> DashboardScreen(
                                account = state.account,
                                mode = state.settings.mode,
                                rules = state.settings.rules,
                                positions = state.positions,
                                quotes = state.quotes,
                                equityCurve = state.equityCurve,
                                isPollingPaused = state.isPollingPaused,
                                darkTheme = state.settings.darkTheme,
                                onTogglePause = vm::togglePollingPaused,
                                onToggleTheme = vm::toggleTheme,
                                onDisconnect = vm::disconnect,
                                onOpenChart = vm::openChartForSymbol,
                                onOpenTrade = vm::openTradeForSymbol,
                                onClosePosition = vm::closePosition,
                                onViewPositions = { vm.selectTab(AppTab.POSITIONS) },
                                bridgeAccounts = state.bridgeAccounts,
                                bridgeTotalCount = state.bridgeTotalCount,
                                bridgeOnlineCount = state.bridgeOnlineCount,
                                bridgeSearchResults = state.bridgeSearchResults,
                                selectedBridgeKey = state.selectedBridgeAccountKey,
                                onSelectBridgeAccount = vm::selectBridgeAccount,
                                onSearchBridgeAccounts = vm::searchBridgeAccounts,
                            )

                            AppTab.CHARTS -> ChartsScreen(
                                config = state.chartConfig,
                                candles = state.candles,
                                isLiveChartFeed = state.isLiveChartFeed,
                                quotes = state.quotes,
                                positions = state.positions,
                                presets = state.presets,
                                priceLines = state.priceLines,
                                isSubmittingOrder = state.isSubmittingOrder,
                                onUpdateConfig = vm::updateChartConfig,
                                onSavePreset = vm::saveChartPreset,
                                onApplyPreset = vm::applyChartPreset,
                                onDeletePreset = vm::deleteChartPreset,
                                onAddPriceLine = vm::addPriceLine,
                                onRemovePriceLine = vm::removePriceLine,
                                onQuickTrade = { symbol, side, vol ->
                                    vm.placeOrder(symbol, side, vol, null, null)
                                },
                            )

                            AppTab.TRADE -> TradeScreen(
                                initialSymbol = state.chartConfig.symbol,
                                quotes = state.quotes,
                                account = state.account,
                                rules = state.settings.rules,
                                isSubmitting = state.isSubmittingOrder,
                                onPlaceOrder = vm::placeOrder,
                                onOpenChart = vm::openChartForSymbol,
                                bridgeAccounts = state.bridgeAccounts,
                                bridgeTotalCount = state.bridgeTotalCount,
                                bridgeOnlineCount = state.bridgeOnlineCount,
                                bridgeSearchResults = state.bridgeSearchResults,
                                selectedBridgeKey = state.selectedBridgeAccountKey,
                                onSelectBridgeAccount = vm::selectBridgeAccount,
                                onSearchBridgeAccounts = vm::searchBridgeAccounts,
                                onPlaceOrderAllOnline = vm::placeOrderAllOnlineBridge,
                            )

                            AppTab.POSITIONS -> PositionsScreen(
                                positions = state.positions,
                                closedTrades = state.closedTrades,
                                currency = state.account?.currency ?: "USD",
                                onClosePosition = vm::closePosition,
                                onCloseAll = vm::closeAllPositions,
                                onModifySlTp = vm::modifySlTp,
                                onOpenChart = vm::openChartForSymbol,
                            )

                            AppTab.SETUP -> SetupScreen(
                                settings = state.settings,
                                checklist = state.checklist,
                                onToggleChecklist = vm::toggleChecklist,
                                onUpdateSettings = vm::updateSettingsDraft,
                                onDisconnect = vm::disconnect,
                            )
                        }
                    }
                }

                // Floating Execution Notice Toast
                AnimatedVisibility(
                    visible = state.notice != null,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    state.notice?.let { notice ->
                        val accent = if (notice.isError) semantic.loss else semantic.profit
                        val bg = if (notice.isError) semantic.lossContainer else semantic.profitContainer
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                            onClick = vm::dismissNotice,
                        ) {
                            Text(
                                text = notice.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: AppTab,
    selected: Boolean,
    openCount: Int,
) {
    val icon: ImageVector = when (tab) {
        AppTab.HOME -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
        AppTab.CHARTS -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
        AppTab.TRADE -> if (selected) Icons.Filled.SwapVert else Icons.Outlined.SwapVert
        AppTab.POSITIONS -> if (selected) Icons.Filled.Layers else Icons.Outlined.Layers
        AppTab.SETUP -> if (selected) Icons.Filled.Checklist else Icons.Outlined.Checklist
    }
    if (tab == AppTab.POSITIONS && openCount > 0) {
        BadgedBox(badge = { Badge { Text(openCount.toString()) } }) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
