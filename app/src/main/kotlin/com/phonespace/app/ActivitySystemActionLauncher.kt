package com.phonespace.app

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.phonespace.core.contract.PendingSystemAction
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.impl.AndroidActionPayload
import com.phonespace.core.impl.AndroidSystemActionRegistry
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * Activity 层系统弹窗/设置跳转执行器。
 *
 * 作用：当底层核心返回纯 Kotlin 凭证 PendingSystemAction 时，
 * 由它用凭证 id 去注册表取出真正的 Intent 或 IntentSender 并拉起系统页面，
 * 用户操作完返回后再把结果挂起恢复交回调用方。
 */
class ActivitySystemActionLauncher(
    activity: ComponentActivity,
    private val registry: AndroidSystemActionRegistry,
    private val isFakeModeProvider: () -> Boolean,
) : SystemActionLauncher {

    private val mutex = Mutex()
    private var pendingContinuation: CancellableContinuation<Boolean>? = null

    private val intentLauncher: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            // 跳转系统设置页时很多 ROM 不固定返回 RESULT_OK，只要回到 App 就返回 true 交由核心层重新核查真实权限
            completePending(result.resultCode == Activity.RESULT_OK || result.resultCode == Activity.RESULT_CANCELED)
        }

    private val intentSenderLauncher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            completePending(result.resultCode == Activity.RESULT_OK)
        }

    override suspend fun launch(action: PendingSystemAction): Boolean {
        // 如果当前处于假数据模拟模式，直接模拟授权成功，不拉起真实系统设置页
        if (isFakeModeProvider()) {
            return true
        }

        val payload = registry.consume(action.id) ?: return false

        return mutex.withLock {
            suspendCancellableCoroutine { continuation ->
                pendingContinuation = continuation
                continuation.invokeOnCancellation {
                    if (pendingContinuation === continuation) {
                        pendingContinuation = null
                    }
                }
                when (payload) {
                    is AndroidActionPayload.IntentAction -> {
                        // 用 runCatching 兜底：防止个别定制系统缺少目标组件或抛出 ActivityNotFoundException 导致协程永远挂起
                        runCatching { intentLauncher.launch(payload.intent) }
                            .onFailure { completePending(false) }
                    }

                    is AndroidActionPayload.IntentSenderAction -> {
                        val request = IntentSenderRequest.Builder(payload.intentSender).build()
                        runCatching { intentSenderLauncher.launch(request) }
                            .onFailure { completePending(false) }
                    }
                }
            }
        }
    }

    private fun completePending(granted: Boolean) {
        val cont = pendingContinuation
        pendingContinuation = null
        if (cont != null && cont.isActive) {
            cont.resume(granted)
        }
    }
}
