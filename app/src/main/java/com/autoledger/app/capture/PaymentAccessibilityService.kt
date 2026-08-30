package com.autoledger.app.capture

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.autoledger.app.AutoLedgerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 无障碍服务：在微信/支付宝内监控窗口变化，
 * 识别「支付成功页/账单详情页」的金额、支付方式与商户，回填/创建账单。
 *
 * 说明：
 *  - 仅在这两个包名内工作（accessibility_config.xml 已限定），带 350ms 防抖；
 *  - 不做点击、不修改任何内容，仅读取屏幕文本。
 */
class PaymentAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != NotificationParser.PKG_WECHAT && pkg != NotificationParser.PKG_ALIPAY) return
        // 防抖：窗口内容连续变化时只在静默 350ms 后分析一次
        pending?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { analyze(pkg) }
        pending = runnable
        handler.postDelayed(runnable, DEBOUNCE_MS)
    }

    private fun analyze(pkg: String) {
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val texts = ArrayList<String>(128)
        collectTexts(root, texts, 0)
        val snapshot = PageRecognizer.recognize(texts)
        if (snapshot == null) {
            Log.v(TAG, "页面不匹配: pkg=$pkg 文本=${texts.take(25)}")
            return
        }
        Log.i(TAG, "识别到支付页: pkg=$pkg 金额=${snapshot.amountCents} 方式=${snapshot.payMethod} 商户=${snapshot.merchant} 成功页=${snapshot.isSuccessPage} 账单页=${snapshot.isBillDetail}")
        val ts = System.currentTimeMillis()
        scope.launch {
            runCatching {
                (application as AutoLedgerApp).repo.enrichFromPage(
                    pkg, snapshot.amountCents, snapshot.payMethod, snapshot.merchant, ts,
                    snapshot.isSuccessPage,
                )
            }.onFailure { Log.e(TAG, "回填失败", it) }
        }
    }

    private fun collectTexts(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (out.size > MAX_TEXTS || depth > MAX_DEPTH) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child ->
                collectTexts(child, out, depth + 1)
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AutoLedger"
        private const val DEBOUNCE_MS = 350L
        private const val MAX_TEXTS = 400
        private const val MAX_DEPTH = 40
    }
}
