package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.BridgeAccountSummary
import com.example.model.formatMoney
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TabularNumStyle

import androidx.compose.runtime.LaunchedEffect

@Composable
fun PropAccountSwitcher(
    accounts: List<BridgeAccountSummary>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    totalCount: Int = accounts.size,
    onlineCount: Int = accounts.count { it.online },
    searchResults: List<BridgeAccountSummary>? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
) {
    if (accounts.isEmpty()) return
    val semantic = LocalTradingColors.current
    var showSearchDialog by remember { mutableStateOf(false) }
    val displayTotal = maxOf(totalCount, accounts.size)
    val displayOnline = if (totalCount > 0) onlineCount else accounts.count { it.online }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "PROP TERMINALS ($displayOnline/$displayTotal ONLINE)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { showSearchDialog = true }) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(4.dp))
                Text("Search All ($displayTotal)", style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            accounts.take(15).forEach { acc ->
                val isSelected = acc.accountKey == selectedKey
                val borderCol = if (isSelected) semantic.profit else semantic.borderSubtle
                val bgCol = if (isSelected) {
                    semantic.profitContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bgCol,
                    modifier = Modifier
                        .border(if (isSelected) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(acc.accountKey) }
                        .testTag("bridge_account_${acc.accountKey}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (acc.online) semantic.profit else semantic.loss)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = acc.tag,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${formatMoney(acc.equity, acc.currency)} • ${acc.openCount} open",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        var query by remember { mutableStateOf("") }
        LaunchedEffect(showSearchDialog, query) {
            onSearchQueryChange?.invoke(query)
        }
        val baseList = searchResults ?: accounts
        val filtered = remember(baseList, query) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) baseList
            else baseList.filter {
                it.tag.lowercase().contains(q) ||
                    it.login.lowercase().contains(q) ||
                    it.server.lowercase().contains(q)
            }
        }

        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Select MT5 Account ($displayTotal)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search tag, login, or server...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.accountKey }) { acc ->
                            val isSel = acc.accountKey == selectedKey
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) semantic.profitContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(acc.accountKey)
                                        showSearchDialog = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (acc.online) semantic.profit else semantic.loss)
                                        )
                                        Column {
                                            Text(acc.tag, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${acc.login} @ ${acc.server}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatMoney(acc.equity, acc.currency),
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text("Close") }
            },
        )
    }
}
