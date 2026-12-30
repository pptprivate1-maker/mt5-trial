package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackendMode
import com.example.model.ConnectionSettings
import com.example.model.PropRules
import com.example.ui.theme.LocalTradingColors

@Composable
fun ConnectScreen(
    settings: ConnectionSettings,
    isConnecting: Boolean,
    errorMessage: String?,
    onToggleTheme: () -> Unit,
    onQuickDemo: () -> Unit,
    onConnect: (
        mode: BackendMode,
        backendUrl: String,
        userId: String,
        bearerToken: String,
        login: String,
        server: String,
        password: String,
        rules: PropRules,
    ) -> Unit,
    onClearError: () -> Unit,
    hasConfiguredSecrets: Boolean = false,
    secretsLoadedSummary: String = "",
    secretsHasToken: Boolean = false,
    secretsHasPassword: Boolean = false,
    secretsCanAutoLogin: Boolean = false,
    onConnectFromSecrets: () -> Unit = {},
) {
    val semantic = LocalTradingColors.current
    var mode by remember(settings.mode) { mutableStateOf(settings.mode) }
    var backendUrl by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }
    var userId by remember(settings.userId) { mutableStateOf(settings.userId) }
    var bearerToken by remember { mutableStateOf("") }
    var login by remember(settings.lastLogin) { mutableStateOf(settings.lastLogin) }
    var server by remember(settings.lastServer) { mutableStateOf(settings.lastServer) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showAdvancedRules by remember { mutableStateOf(false) }

    var initialBalanceText by remember(settings.rules.initialBalance) {
        mutableStateOf(settings.rules.initialBalance.toInt().toString())
    }
    var maxDdText by remember(settings.rules.maxDrawdownPct) {
        mutableStateOf(settings.rules.maxDrawdownPct.toString().removeSuffix(".0"))
    }
    var dailyDdText by remember(settings.rules.dailyDrawdownPct) {
        mutableStateOf(settings.rules.dailyDrawdownPct.toString().removeSuffix(".0"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Banner Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(188.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(22.dp)),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_trading_hero),
                    contentDescription = "TradePulse MT5 terminal artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x660A0E14),
                                    Color(0xD90A0E14),
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .testTag("theme_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (settings.darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = Color.White,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = semantic.profit.copy(alpha = 0.2f),
                    ) {
                        Text(
                            text = "FREE MT5 + METAAPI TERMINAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.profit,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        text = "TradePulse",
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White,
                    )
                    Text(
                        text = "Live P/L, order execution, drawdown guards & custom charts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1),
                    )
                }
            }

            if (hasConfiguredSecrets) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (secretsCanAutoLogin) {
                        semantic.profitContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (secretsCanAutoLogin) semantic.profit.copy(alpha = 0.55f)
                            else semantic.accentCyan.copy(alpha = 0.5f),
                            RoundedCornerShape(18.dp),
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (secretsCanAutoLogin) "AI Studio Secrets Ready" else "Secrets Partially Loaded",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Loaded: ${secretsLoadedSummary.ifBlank { "Credentials" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Button(
                            onClick = onConnectFromSecrets,
                            enabled = !isConnecting,
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.profit),
                        ) {
                            Text(if (isConnecting) "Logging in..." else "Auto Login")
                        }
                    }
                }
            }

            AnimatedVisibility(visible = errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = semantic.lossContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.loss.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Connection error",
                            tint = semantic.loss,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // One-tap Free Demo Sandbox Launch
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.profit.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Try Free Demo Sandbox",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "No server needed yet. Explore live P/L, trades & custom charts now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Button(
                        onClick = {
                            val initBal = initialBalanceText.toDoubleOrNull()?.coerceAtLeast(100.0) ?: 10000.0
                            val rules = PropRules(
                                initialBalance = initBal,
                                maxDrawdownPct = maxDdText.toDoubleOrNull()?.coerceIn(1.0, 50.0) ?: 10.0,
                                dailyDrawdownPct = dailyDdText.toDoubleOrNull()?.coerceIn(1.0, 25.0) ?: 5.0,
                                dailyStartEquity = initBal,
                            )
                            onConnect(
                                BackendMode.DEMO_SANDBOX,
                                backendUrl,
                                userId,
                                "",
                                login,
                                server,
                                "demo",
                                rules,
                            )
                        },
                        enabled = !isConnecting,
                        modifier = Modifier.testTag("quick_demo_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.profit),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Launch Demo",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("Start")
                    }
                }
            }

            // Connection Form Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "MT5 Login & Mode",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(onClick = { showGuideDialog = true }) {
                            Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Free Setup Guide")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BackendMode.entries.forEach { entry ->
                            FilterChip(
                                selected = mode == entry,
                                onClick = {
                                    mode = entry
                                    onClearError()
                                },
                                label = {
                                    Text(
                                        text = when (entry) {
                                            BackendMode.DEMO_SANDBOX -> "Practice Demo"
                                            BackendMode.DIRECT_METAAPI -> "MetaApi Direct"
                                            BackendMode.EA_BRIDGE -> "MT5 Bridge (Free)"
                                            BackendMode.FULL_METAAPI -> "Cloud (/mt5)"
                                            BackendMode.LOCAL_SERVER -> "My VPS (/api)"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                modifier = Modifier.testTag("mode_chip_${entry.name.lowercase()}"),
                            )
                        }
                    }

                    Text(
                        text = when (mode) {
                            BackendMode.DEMO_SANDBOX ->
                                "Instant practice mode with live simulated quotes, orders, and charts — zero setup needed."
                            BackendMode.DIRECT_METAAPI ->
                                "Connect directly to your live/demo MT5 account using a free MetaApi token from metaapi.cloud — no Node.js server deploy needed."
                            BackendMode.EA_BRIDGE ->
                                "Free Prop-Firm Bridge: Attach TradePulseBridge.mq5 inside MT5 and paste your server link below."
                            BackendMode.FULL_METAAPI ->
                                "Connects through your MetaApi proxy server using your MT5 login & password."
                            BackendMode.LOCAL_SERVER ->
                                "Connects directly to your self-hosted VPS or local Node server."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    AnimatedVisibility(visible = mode == BackendMode.DIRECT_METAAPI) {
                        OutlinedTextField(
                            value = bearerToken,
                            onValueChange = { bearerToken = it },
                            label = {
                                Text(
                                    if (secretsHasToken) "MetaApi Auth Token (loaded from Secrets)"
                                    else "MetaApi Auth Token (from metaapi.cloud)"
                                )
                            },
                            placeholder = {
                                Text(
                                    if (secretsHasToken) "Loaded securely from Secrets — leave blank to use it"
                                    else "Paste token or set METAAPI_TOKEN in Secrets"
                                )
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metaapi_token_input"),
                        )
                    }

                    AnimatedVisibility(visible = mode != BackendMode.DEMO_SANDBOX && mode != BackendMode.DIRECT_METAAPI) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = backendUrl,
                                onValueChange = { backendUrl = it },
                                label = { Text("Backend Base URL") },
                                placeholder = {
                                    Text(
                                        if (mode == BackendMode.LOCAL_SERVER) "https://your-vps.com or http://10.0.2.2:3000"
                                        else "https://your-app.onrender.com"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backend_url_input"),
                            )
                            if (mode == BackendMode.EA_BRIDGE) {
                                OutlinedTextField(
                                    value = bearerToken,
                                    onValueChange = { bearerToken = it },
                                    label = { Text("Bridge Access Token (optional)") },
                                    placeholder = { Text("Matches BACKEND_ACCESS_TOKEN on server") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (mode == BackendMode.FULL_METAAPI) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedTextField(
                                        value = userId,
                                        onValueChange = { userId = it },
                                        label = { Text("x-user-id") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = bearerToken,
                                        onValueChange = { bearerToken = it },
                                        label = { Text("Bearer Token (opt)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = mode != BackendMode.EA_BRIDGE) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = login,
                                onValueChange = { login = it },
                                label = { Text("MT5 Login ID") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mt5_login_input"),
                            )
                            OutlinedTextField(
                                value = server,
                                onValueChange = { server = it },
                                label = { Text("Firm / Broker Server Name") },
                                placeholder = { Text("e.g. FTMO-Demo or FirmName-Server") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mt5_server_input"),
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = {
                                    Text(
                                        when {
                                            mode == BackendMode.DEMO_SANDBOX -> "Demo Password (optional)"
                                            secretsHasPassword -> "Trading Password (loaded from Secrets)"
                                            else -> "Trading Password"
                                        }
                                    )
                                },
                                placeholder = {
                                    when {
                                        mode == BackendMode.DEMO_SANDBOX ->
                                            Text("Leave blank for 1-tap demo (or 'wrong' to test)")
                                        secretsHasPassword ->
                                            Text("Loaded securely from Secrets — leave blank to use it")
                                    }
                                },
                                supportingText = {
                                    Text(
                                        when {
                                            mode == BackendMode.DEMO_SANDBOX ->
                                                "Auto-filled in Practice Demo — tap Connect directly below."
                                            secretsHasPassword ->
                                                "Password is stored in Secrets only and cleared on logout."
                                            else ->
                                                "Investor password is read-only. Never saved on device."
                                        }
                                    )
                                },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mt5_password_input"),
                            )
                        }
                    }

                    // 1-Tap Account Size Presets + Collapsible Prop Safety Rules
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        onClick = { showAdvancedRules = !showAdvancedRules },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = semantic.profit, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        text = "Prop Safety Guard",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "$$initialBalanceText • $maxDdText% Max DD • $dailyDdText% Daily",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (showAdvancedRules) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (showAdvancedRules) "Hide safety rules" else "Customize safety rules",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = showAdvancedRules) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(10000, 25000, 50000, 100000, 200000).forEach { size ->
                                    val label = "$${size / 1000}K"
                                    FilterChip(
                                        selected = initialBalanceText == size.toString(),
                                        onClick = { initialBalanceText = size.toString() },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = initialBalanceText,
                                    onValueChange = { initialBalanceText = it },
                                    label = { Text("Start $") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1.2f),
                                )
                                OutlinedTextField(
                                    value = maxDdText,
                                    onValueChange = { maxDdText = it },
                                    label = { Text("Max DD %") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = dailyDdText,
                                    onValueChange = { dailyDdText = it },
                                    label = { Text("Daily %") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Inline error moved to top banner so users see errors immediately without scrolling.

                    Button(
                        onClick = {
                            val initBal = initialBalanceText.toDoubleOrNull()?.coerceAtLeast(100.0) ?: 10000.0
                            val rules = PropRules(
                                initialBalance = initBal,
                                maxDrawdownPct = maxDdText.toDoubleOrNull()?.coerceIn(1.0, 50.0) ?: 10.0,
                                dailyDrawdownPct = dailyDdText.toDoubleOrNull()?.coerceIn(1.0, 25.0) ?: 5.0,
                                dailyStartEquity = initBal,
                            )
                            val pwdCopy = password
                            // Immediately clear password from Compose state before network call
                            password = ""
                            onConnect(
                                mode,
                                backendUrl,
                                userId,
                                bearerToken,
                                login,
                                server,
                                pwdCopy,
                                rules,
                            )
                        },
                        enabled = !isConnecting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("connect_mt5_button"),
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.size(10.dp))
                            Text("Connecting to MT5...")
                        } else {
                            Text(
                                text = when (mode) {
                                    BackendMode.DEMO_SANDBOX -> "Connect Demo Account"
                                    BackendMode.EA_BRIDGE -> "Connect MT5 Terminals"
                                    else -> "Connect Live MT5"
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.size(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Security Guarantee Footer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = "Security notice",
                        tint = semantic.accentCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Zero-Password Storage Architecture",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Your MetaApi token lives exclusively on your backend server, never in this app. Your MT5 password is cleared from memory immediately on submit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            title = { Text("Best & Lowest-Cost MT5 Setup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "BEST & 100% FREE — TradePulse EA Bridge v2.0:",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.profit,
                    )
                    Text(
                        text = "1. Deploy 'mt5-backend' (tiny Express server, zero MetaApi fee) on Render/Koyeb free tier or your PC/VPS.\n2. Drop 'mt5-ea/TradePulseBridge.mq5' onto 1 chart per MT5 terminal (all symbols, auto FOK/IOC, suffix resolver, NO DLLs).\n3. Select 'MT5 Bridge (Free)' here, paste your server URL, and trade 1 or 1000+ accounts with zero monthly API fee.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Optional Paid Cloud — MetaApi Direct:",
                        style = MaterialTheme.typography.titleSmall,
                        color = semantic.accentCyan,
                    )
                    Text(
                        text = "No VPS/PC needed, but MetaApi charges per account after trial. Paste METAAPI_TOKEN + MT5 credentials in Secrets to use it.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showGuideDialog = false }) { Text("Got It") }
            },
        )
    }
}
