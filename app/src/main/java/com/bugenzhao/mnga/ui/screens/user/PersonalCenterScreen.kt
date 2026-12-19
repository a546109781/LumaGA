package com.bugenzhao.mnga.ui.screens.user

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.PersonRemoveAlt1
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bugenzhao.mnga.App
import com.bugenzhao.mnga.model.PlusFeature
import com.bugenzhao.mnga.protos.datamodel.AuthInfo
import com.bugenzhao.mnga.storage.BlockWordsStorage
import com.bugenzhao.mnga.ui.nav.Navigator
import com.bugenzhao.mnga.ui.nav.Route
import com.bugenzhao.mnga.ui.screens.prefs.PreferencesContent
import com.bugenzhao.mnga.util.L

/**
 * Settings page: the former account bottom sheet (`UserMenuSheet`) plus the
 * inlined app preferences. Current accounts, sign in/out and the preference
 * sections all live in one scrollable page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalCenterScreen(navigator: Navigator) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        L.str(context, "Settings"),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        PersonalCenterContent(
            navigator = navigator,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
}

@Composable
private fun PersonalCenterContent(
    navigator: Navigator,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val authInfo by App.authStorage.authInfo.collectAsState()
    val allAuthInfos by App.authStorage.allAuthInfos.collectAsState()
    val blockWords by App.blockWords.words.collectAsState()
    val blockedUserCount = blockWords.count { it.word.startsWith(BlockWordsStorage.userPrefix) }

    val signedIn = authInfo.token.isNotEmpty()

    LazyColumn(
        modifier.padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (signedIn) {
            item(key = "section-quick") {
                MenuCard {
                    MenuRow(
                        icon = Icons.Outlined.Shield,
                        title = L.str(context, "Block Management"),
                        trailing = if (blockedUserCount > 0) {
                            {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        blockedUserCount.toString(),
                                        Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else null,
                    ) {
                        navigator.push(Route.BlockedUsers)
                    }
                }
            }
        }

        // Account switcher.
        item(key = "section-accounts") {
            MenuCard {
                SectionLabel(L.str(context, "Accounts"))
                val accounts = allAuthInfos.sortedBy { it.uid }
                accounts.forEach { info ->
                    key("acc-${info.uid}") {
                        AccountRow(
                            info = info,
                            selected = info.uid == authInfo.uid,
                        ) {
                            if (checkPlusFeature(PlusFeature.MULTI_ACCOUNT)) {
                                App.authStorage.setCurrentAuth(info)
                            }
                        }
                    }
                }
                // 实验室功能「启用签到」：账号分区里的签到入口（点击进签到页）。
                if (App.prefs.clockInEnabled.value) {
                    val clockedIn by App.currentUser.todayClockedIn.collectAsState()
                    LaunchedEffect(Unit) {
                        App.currentUser.refreshTodayClockIn()
                        App.currentUser.queryClockInStats()
                    }
                    MenuRow(
                        icon = Icons.Filled.CheckCircle,
                        title = L.str(context, "Clock In"),
                        trailing = if (clockedIn) {
                            {
                                Text(
                                    L.str(context, "Clocked In"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else null,
                    ) {
                        navigator.push(Route.ClockIn)
                    }
                }
                MenuRow(
                    icon = Icons.Filled.PersonAddAlt1,
                    title = L.str(context, "Add Account"),
                ) {
                    if (checkPlusFeature(PlusFeature.MULTI_ACCOUNT)) {
                        App.authStorage.setIsSigning(true)
                    }
                }
                if (signedIn) {
                    MenuRow(
                        icon = Icons.Filled.PersonRemoveAlt1,
                        title = L.str(context, "Sign Out"),
                        tint = MaterialTheme.colorScheme.error,
                    ) {
                        App.authStorage.clearCurrentAuth()
                    }
                }
            }
        }

        // App preferences, directly below the accounts card / sign out.
        item(key = "preferences") {
            PreferencesContent(
                navigator = navigator,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        item(key = "footer-spacing") {
            Box(Modifier.size(12.dp))
        }
    }
}

@Composable
private fun MenuCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) { Column { content() } }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) trailing()
        if (trailingIcon != null) Icon(trailingIcon, contentDescription = null, tint = tint)
    }
}

@Composable
private fun AccountRow(
    info: AuthInfo,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (selected) Icons.Filled.Person else Icons.Outlined.Badge,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            info.cachedName.ifEmpty { info.uid.ifEmpty { L.str(context, "Unknown") } },
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Text(
                L.str(context, "Current Version"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
