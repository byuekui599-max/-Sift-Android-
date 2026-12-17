package com.phonespace.core.impl

import android.content.Intent
import android.content.IntentSender
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 底层真实的系统交互载体（仅存在于 :core:impl 与 :app，绝不泄漏到 :core:contract）。
 */
sealed interface AndroidActionPayload {
    /** 跳转系统设置页或系统应用信息页 */
    data class IntentAction(val intent: Intent) : AndroidActionPayload

    /** 弹出 Android 11+ MediaStore 批量回收站/删除系统确认弹窗 */
    data class IntentSenderAction(val intentSender: IntentSender) : AndroidActionPayload
}

/**
 * 凭证注册表：用纯字符串 actionId 换取真正的 Android 系统弹窗载体。
 * 这样契约层只需要传递 actionId，就能实现跨层解耦。
 */
class AndroidSystemActionRegistry {
    private val pendingPayloads = ConcurrentHashMap<String, AndroidActionPayload>()

    /**
     * 注册一个 Intent 动作并生成唯一凭证 ID。
     */
    fun registerIntent(intent: Intent): String {
        val id = UUID.randomUUID().toString()
        pendingPayloads[id] = AndroidActionPayload.IntentAction(intent)
        return id
    }

    /**
     * 注册一个 IntentSender 动作并生成唯一凭证 ID。
     */
    fun registerIntentSender(intentSender: IntentSender): String {
        val id = UUID.randomUUID().toString()
        pendingPayloads[id] = AndroidActionPayload.IntentSenderAction(intentSender)
        return id
    }

    /**
     * 取出并消费凭证对应的真实载体（取走即移除，避免长期持有过期弹窗句柄造成内存泄漏）。
     */
    fun consume(actionId: String): AndroidActionPayload? = pendingPayloads.remove(actionId)
}
