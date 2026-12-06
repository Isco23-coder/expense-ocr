package app.expensetracker.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.expensetracker.data.AppDb
import app.expensetracker.data.Pending
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads notifications from the payment apps only (see [PaymentParser.appName]) and keeps
 * each outgoing payment as a [Pending] item. Nothing is saved as an expense until the
 * person confirms it in the app. All other notifications are ignored and never stored.
 */
class PaymentListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val app = PaymentParser.appName(sbn.packageName) ?: return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        val text = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n")
        val currency = PaymentParser.currencyOf(app)
        val payment = PaymentParser.parse(text, currency) ?: return
        val day = Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault()).toLocalDate()
        // The same text re-posted within a minute is the same payment.
        val key = "${sbn.packageName}|${text.hashCode()}|${sbn.postTime / 60_000}"
        scope.launch {
            AppDb.get(applicationContext).pending().insert(
                Pending(
                    sourceKey = key,
                    app = app,
                    amountSatang = payment.amountSatang,
                    epochDay = day.toEpochDay(),
                    merchant = payment.merchant,
                    category = payment.category?.name,
                    text = text.take(300),
                    postedAt = sbn.postTime,
                    profile = currency.code,
                )
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
