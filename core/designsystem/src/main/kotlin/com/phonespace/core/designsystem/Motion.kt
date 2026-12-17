package com.phonespace.core.designsystem

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import kotlin.math.tanh

/**
 * PhoneSpace 统一物理弹簧动效令牌（Spatial vs. Effects 严格解耦）：
 *
 * 1. **空间位移弹簧（Spatial）**：用于位移动画、缩放、宽高展开与容器形变。
 *    - Standard（标准克制）：dampingRatio = 0.9f（轻微阻尼，稳重不拖沓）
 *    - Expressive（灵动表达）：dampingRatio = 0.6f ~ 0.8f（带细腻Q弹过冲，赋予胶囊/图标物理生命力）
 * 2. **效果过渡弹簧（Effects）**：用于透明度（Alpha）、淡入淡出、颜色渐变、遮罩与模糊度。
 *    - 严格使用 dampingRatio = 1.0f（0% 过冲 / 临界阻尼），杜绝透明度或颜色闪烁越界！
 * 3. **非对称进出场节奏**：入场使用 Default 档，退场统一升一档刚度（Fast），使退出比进入快 20%-30%。
 * 4. **系统动画缩放适配**：全部交由 Compose 原生 MotionDurationScale 自动处理，禁止手动读取 Settings.Global。
 */
object PhoneSpaceMotion {

    // -------------------------------------------------------------------------
    // Spatial（标准空间位移弹簧：dampingRatio = 0.9f）
    // -------------------------------------------------------------------------

    /** 快速标准空间弹簧：用于退场、快速归位或微交互收尾 */
    val SpatialFast: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 1400f)

    /** 默认标准空间弹簧：用于常规页面切换、顶栏展开等入场位移动效 */
    val SpatialDefault: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 700f)

    /** 舒缓标准空间弹簧：用于大面积容器缓慢平滑过渡 */
    val SpatialSlow: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 300f)

    /** 泛型快速标准空间弹簧工厂（适用于 Dp、IntOffset、IntSize 等类型） */
    fun <T> spatialFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = 1400f, visibilityThreshold = visibilityThreshold)

    /** 泛型默认标准空间弹簧工厂（适用于 Dp、IntOffset、IntSize 等类型） */
    fun <T> spatialDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = 700f, visibilityThreshold = visibilityThreshold)

    /** 泛型舒缓标准空间弹簧工厂（适用于 Dp、IntOffset、IntSize 等类型） */
    fun <T> spatialSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = 300f, visibilityThreshold = visibilityThreshold)

    // -------------------------------------------------------------------------
    // Spatial（灵动表达空间弹簧：带适度 Q 弹回弹，适用于胶囊滑块与图标交互）
    // -------------------------------------------------------------------------

    /** 快速灵动弹簧：用于按压缩放、点击脉冲与导航图标微动效 */
    val ExpressiveFast: SpringSpec<Float> = spring(dampingRatio = 0.6f, stiffness = 800f)

    /** 默认灵动弹簧：用于拖拽胶囊松手吸附与切换回弹 */
    val ExpressiveDefault: SpringSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 380f)

    /** 舒缓灵动弹簧：用于大幅度卡片或大尺寸面板弹性呈现 */
    val ExpressiveSlow: SpringSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 200f)

    /** 泛型快速灵动弹簧工厂 */
    fun <T> expressiveFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = 800f, visibilityThreshold = visibilityThreshold)

    /** 泛型默认灵动弹簧工厂 */
    fun <T> expressiveDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = visibilityThreshold)

    /** 泛型舒缓灵动弹簧工厂 */
    fun <T> expressiveSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 200f, visibilityThreshold = visibilityThreshold)

    // -------------------------------------------------------------------------
    // Effects（效果过渡弹簧：严格 dampingRatio = 1.0f，保证 0% 过冲）
    // -------------------------------------------------------------------------

    /** 快速效果弹簧：用于退场淡出、按压变色与高频状态切换 */
    val EffectsFast: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 3800f)

    /** 默认效果弹簧：用于常规淡入、顶栏模糊渐变与主题/选中色过渡 */
    val EffectsDefault: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 1600f)

    /** 舒缓效果弹簧：用于大背景氛围渐隐与柔和遮罩过渡 */
    val EffectsSlow: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 800f)

    /** 泛型快速效果弹簧工厂（适用于 Color、Float、Dp 等） */
    fun <T> effectsFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 3800f, visibilityThreshold = visibilityThreshold)

    /** 泛型默认效果弹簧工厂（适用于 Color、Float、Dp 等） */
    fun <T> effectsDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 1600f, visibilityThreshold = visibilityThreshold)

    /** 泛型舒缓效果弹簧工厂（适用于 Color、Float、Dp 等） */
    fun <T> effectsSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 800f, visibilityThreshold = visibilityThreshold)

    /**
     * 双曲正切橡皮筋越界阻尼函数：
     * 当手指拖拽超出轨道边界时，位移增长平滑衰减并渐近趋近于 [maxOverscroll]，避免生硬撞墙感。
     */
    fun rubberBandOffset(rawDelta: Float, maxOverscroll: Float): Float {
        if (maxOverscroll <= 0f) return 0f
        return maxOverscroll * tanh((rawDelta / maxOverscroll.coerceAtLeast(1f)).toDouble()).toFloat()
    }
}

/**
 * 统一触觉反馈控制器（基于 View.performHapticFeedback，无需 VIBRATE 权限）：
 * - 在 Android 14 (API 34+) 上优先采用更细腻的分段刻度（SEGMENT_TICK / SEGMENT_FREQUENT_TICK）与手势阈值反馈；
 * - 对连续滑动刻度震动内置节流保护（默认最小间隔 35ms），防止快速搓动时马达拥塞发糊。
 */
@Stable
class PhoneSpaceHaptics(private val view: View) {

    // 记录上一次分段刻度震动的时间戳（uptimeMillis），用于节流
    private var lastSegmentTickMs: Long = 0L

    /**
     * 连续拖拽跨越槽位刻度时的轻快震动（带最小时间间隔节流）。
     */
    fun segmentTick(minIntervalMs: Long = 35L) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSegmentTickMs < minIntervalMs) return
        lastSegmentTickMs = now
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(constant)
    }

    /**
     * 普通点击或按下胶囊时的清脆微震动。
     */
    fun tapTick() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(constant)
    }

    /**
     * 长按触发多选或拖拽跨越阈值时的激活反馈。
     */
    fun thresholdActivate() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(constant)
    }

    /**
     * 确认切换、完成操作时的肯定触觉反馈（minSdk = 30，可直接调用）。
     */
    fun confirm() {
        perform(HapticFeedbackConstants.CONFIRM)
    }

    /**
     * 操作被拒绝或无效边界时的否定触觉反馈。
     */
    fun reject() {
        perform(HapticFeedbackConstants.REJECT)
    }

    private fun perform(feedbackConstant: Int) {
        runCatching {
            view.performHapticFeedback(feedbackConstant)
        }
    }
}

/**
 * 在 Compose 中记住与当前 [View] 绑定的触觉反馈控制器 [PhoneSpaceHaptics]。
 */
@Composable
fun rememberPhoneSpaceHaptics(): PhoneSpaceHaptics {
    val view = LocalView.current
    return remember(view) { PhoneSpaceHaptics(view) }
}
