/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.search

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kangrio.gstore.R
import com.kangrio.gstore.util.Preferences

object GSearchScreen {

    private const val PREFERENCE_RECENT_SEARCHES = "PREFERENCE_RECENT_SEARCHES"
    private const val MAX_RECENT_SEARCHES = 5

    fun getRecentQueries(context: Context): List<String> =
        Preferences.getString(context, PREFERENCE_RECENT_SEARCHES)
            .split('\n')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .take(MAX_RECENT_SEARCHES)

    fun addRecentQuery(context: Context?, query: String) {
        if (context == null) return

        val normalizedQuery = query.trim()
        if (normalizedQuery.isEmpty()) return

        val updatedQueries = buildList {
            add(normalizedQuery)
            getRecentQueries(context).forEach { recentQuery ->
                if (!recentQuery.equals(normalizedQuery, ignoreCase = true)) {
                    add(recentQuery)
                }
            }
        }.take(MAX_RECENT_SEARCHES)

        Preferences.putString(
            context,
            PREFERENCE_RECENT_SEARCHES,
            updatedQueries.joinToString("\n")
        )
    }

    fun clearRecentQueries(context: Context) {
        Preferences.remove(context, PREFERENCE_RECENT_SEARCHES)
    }

    @Composable
    fun RecentSearches(
        textFieldState: TextFieldState,
        onSearch: (String) -> Unit
    ) {
        if (textFieldState.text.isNotEmpty()) return

        val context = LocalContext.current
        var recentQueries by remember {
            mutableStateOf(getRecentQueries(context))
        }

        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.search_recent),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall
                )
                TextButton(
                    onClick = {
                        clearRecentQueries(context)
                        recentQueries = emptyList()
                    }
                ) {
                    Text(text = stringResource(R.string.action_clear))
                }
            }
            recentQueries.forEach { query ->
                DropdownMenuItem(
                    text = { Text(query) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_round_search),
                            contentDescription = null
                        )
                    },
                    onClick = {
                        onSearch(query)
                    }
                )
            }
        }
    }
}
