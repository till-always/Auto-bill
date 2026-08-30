package com.autoledger.app.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.autoledger.app.AutoLedgerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 交易通知监听：只处理微信/支付宝的通知，解析成功后自动落库。
 * 需要用户在系统设置中授予「通知使用权」。
 */
class LedgerNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg != NotificationParser.PKG_WECHAT && pkg != NotificationParser.PKG_ALIPAY) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = if (big.length > text.length) big else text
        if (body.isBlank()) return

        val parsed = NotificationParser.parse(pkg, title, body)
        if (parsed == null) {
            Log.v("AutoLedger", "通知未解析: pkg=$pkg title=$title text=${body.take(60)}")
            return
        }
        Log.i("AutoLedger", "通知解析成功: ${parsed.direction} ${parsed.amountCents}分 商户=${parsed.merchant}")
        val ts = if (sbn.postTime in 1..System.currentTimeMillis()) sbn.postTime else System.currentTimeMillis()

        scope.launch {
            runCatching { (application as AutoLedgerApp).repo.recordAutoCapture(parsed, ts) }
                .onFailure { Log.e("AutoLedger", "通知落库失败", it) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
