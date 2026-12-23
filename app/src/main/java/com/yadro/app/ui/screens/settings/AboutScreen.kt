package com.yadro.app.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yadro.app.BuildConfig
import com.yadro.app.R
import com.yadro.app.ui.components.OfflineDialog
import com.yadro.app.ui.components.ScreenHeader
import com.yadro.app.util.openTelegramChannel

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var showOfflineDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        ScreenHeader(title = "دربارهٔ یادرو", onBack = onBack)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.yadro_mark),
                contentDescription = "لوگوی یادرو",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(120.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("یادرو", style = MaterialTheme.typography.headlineMedium)
            Text(
                "YADRO — Never miss a dose",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "نسخهٔ ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "یادرو یک ابزار زمان‌بندی و پیگیری مصرف دارو است: برنامهٔ داروهایتان را یک بار وارد می‌کنید و یادرو در زمان‌های مشخص با اعلان اندروید یادتان می‌آورد و تاریخچهٔ مصرف را دقیق نگه می‌دارد. یادرو هیچ توصیهٔ پزشکی نمی‌کند؛ همهٔ داروها، دوزها و ساعت‌ها را باید طبق دستور پزشک خودتان وارد کنید.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start
        )

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                when (openTelegramChannel(context)) {
                    com.yadro.app.util.TelegramResult.Offline -> showOfflineDialog = true
                    else -> Unit
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.Send,
                contentDescription = null,
                modifier = Modifier.width(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("کانال رسمی تلگرام: @YadroApplication")
        }

        Spacer(Modifier.height(26.dp))
        Text(
            "© ۱۴۰۵ یادرو — تمام حقوق محفوظ است.\nداده‌های شما فقط روی همین دستگاه ذخیره می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(40.dp))
    }

    if (showOfflineDialog) {
        OfflineDialog(onDismiss = { showOfflineDialog = false })
    }
}
