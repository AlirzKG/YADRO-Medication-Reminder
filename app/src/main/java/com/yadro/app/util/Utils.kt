package com.yadro.app.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.yadro.app.data.model.DoseStatus

sealed interface TelegramResult {
    data object Opened : TelegramResult
    data object Offline : TelegramResult
    data object Failed : TelegramResult
}

object YADRO {
    const val TELEGRAM_URL = "https://t.me/YadroApplication"
    const val TELEGRAM_USERNAME = "@YadroApplication"
}

/** Official Telegram destination: Telegram app first, browser as fallback. */
fun openTelegramChannel(context: Context): TelegramResult {
    if (!isOnline(context)) return TelegramResult.Offline
    val tgIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("tg://resolve?domain=YadroApplication")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(tgIntent)
        TelegramResult.Opened
    } catch (_: Exception) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(YADRO.TELEGRAM_URL))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            TelegramResult.Opened
        } catch (_: Exception) {
            TelegramResult.Failed
        }
    }
}

fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** Persian label of a dose status. */
fun doseStatusFa(status: DoseStatus): String = when (status) {
    DoseStatus.SCHEDULED -> "در انتظار"
    DoseStatus.TAKEN -> "مصرف شد"
    DoseStatus.SKIPPED -> "رد شد"
    DoseStatus.UNCONFIRMED -> "تأیید نشده"
}

fun greetingFor(hour: Int): String = when (hour) {
    in 5..11 -> "صبح بخیر"
    in 12..16 -> "وقت بخیر"
    in 17..20 -> "عصر بخیر"
    else -> "شب بخیر"
}
