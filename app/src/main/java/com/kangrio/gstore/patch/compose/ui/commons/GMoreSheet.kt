/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.commons

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.compose.ui.dialog.LogcatAlertDialog

/** Settings UI additions delegated from the existing Settings screen. */
object GMoreSheet {
    @Composable
    fun LogcatItem() {
        var showLogcat by remember { mutableStateOf(false) }

        NavigationDrawerItem(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_file_copy),
                    contentDescription = null
                )
            },
            label = { Text(stringResource(R.string.title_logcat)) },
            selected = false,
            onClick = {
                showLogcat = true
            }
        )

        if (showLogcat) {
            LogcatAlertDialog.Dialog(onDismiss = { showLogcat = false })
        }
    }
}