package com.yadro.app.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yadro.app.Graph
import com.yadro.app.R
import kotlinx.coroutines.launch

/**
 * Short, optional onboarding: welcome, how reminders work (including the
 * notification permission explanation) and privacy. Shown only once.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Whatever the answer, onboarding is finished after this page.
        scope.launch {
            Graph.get(context).prefs.setOnboardingDone(true)
            onDone()
        }
    }

    fun finish() {
        scope.launch {
            Graph.get(context).prefs.setOnboardingDone(true)
            onDone()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = { finish() }) { Text("رد کردن") }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            when (page) {
                0 -> OnboardingPage(
                    title = "به یادرو خوش آمدید",
                    body = "یادرو برنامهٔ مدیریت زمان مصرف داروهاست؛ یک بار داروهایتان را وارد کنید و بعد هر روز فقط تأیید کنید که مصرف شده است."
                )

                1 -> OnboardingPage(
                    title = "یادآوری مطمئن",
                    body = "در زمان‌هایی که خودتان تعیین کرده‌اید، صفحهٔ هشدار و اعلان واقعی اندروید دریافت می‌کنید و می‌توانید از همان‌جا مصرف را تأیید کنید. برای این کار باید اجازهٔ اعلان بدهید."
                )

                else -> OnboardingPage(
                    title = "داده‌های شما، روی دستگاه شما",
                    body = "همهٔ اطلاعات داروها فقط روی همین گوشی ذخیره می‌شود؛ نه ثبت‌نام لازم است و نه اینترنت. هر وقت خواستید می‌توانید پشتیبان بگیرید."
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            repeat(3) { index ->
                val active = pagerState.currentPage == index
                Surface(
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(if (active) 10.dp else 8.dp)
                ) {}
            }
        }
        Spacer(Modifier.height(20.dp))

        if (pagerState.currentPage == 2) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            finish()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) { Text("فعال‌سازی اعلان‌ها و شروع") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { finish() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) { Text("بعداً") }
            }
        } else {
            Button(
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) { Text("بعدی") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OnboardingPage(title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.yadro_mark),
            contentDescription = null,
            modifier = Modifier.size(120.dp)
        )
        Spacer(Modifier.height(24.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
