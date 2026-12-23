package com.yadro.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.OfflineDialog
import com.yadro.app.ui.components.ScreenHeader
import com.yadro.app.ui.components.SectionHeader
import com.yadro.app.util.ReleaseNotes
import com.yadro.app.util.ReleaseNotesLoader
import com.yadro.app.util.openTelegramChannel

/**
 * Updates & release notes. The content comes from the local assets file for
 * the *installed* version only — no invented "update available" state. The
 * Telegram channel is the official destination for new versions.
 */
@Composable
fun UpdatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var showOfflineDialog by remember { mutableStateOf(false) }
    val notes: ReleaseNotes? = remember { ReleaseNotesLoader.load(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        ScreenHeader(title = "به‌روزرسانی‌ها", onBack = onBack)

        if (notes == null) {
            EmptyState(
                icon = Icons.Outlined.History,
                title = "اطلاعات نسخه‌ها در دسترس نیست",
                subtitle = "برای اطلاع از نسخه‌های جدید و تغییرات، به کانال رسمی تلگرام مراجعه کنید."
            )
        } else {
            SectionHeader("نسخهٔ نصب‌شده")
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "نسخهٔ ${notes.version}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (notes.dateJalali.isNotBlank()) {
                        Text(
                            notes.dateJalali,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (notes.features.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("امکانات و تغییرات", style = MaterialTheme.typography.titleSmall)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            notes.features.forEach { feature ->
                                Row {
                                    Text("• ", style = MaterialTheme.typography.bodyMedium)
                                    Text(feature, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if (notes.fixes.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("رفع اشکال", style = MaterialTheme.typography.titleSmall)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            notes.fixes.forEach { fix ->
                                Row {
                                    Text("• ", style = MaterialTheme.typography.bodyMedium)
                                    Text(fix, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if (notes.announcement.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            notes.announcement,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "نسخه‌های بعدی کجا اعلام می‌شوند؟",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "اعلان نسخه‌های جدید و تاریخچهٔ تغییرات از طریق کانال رسمی تلگرام یادرو (@YadroApplication) منتشر می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            when (openTelegramChannel(context)) {
                                com.yadro.app.util.TelegramResult.Offline -> showOfflineDialog = true
                                else -> Unit
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Send,
                            contentDescription = null,
                            modifier = Modifier.width(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("ورود به کانال تلگرام")
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }

    if (showOfflineDialog) {
        OfflineDialog(onDismiss = { showOfflineDialog = false })
    }
}
