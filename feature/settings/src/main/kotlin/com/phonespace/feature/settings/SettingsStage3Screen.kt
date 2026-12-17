package com.phonespace.feature.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phonespace.core.common.StorageSizeFormatter
import com.phonespace.core.contract.OfflinePrivacyReport
import com.phonespace.core.contract.PermissionState
import com.phonespace.core.contract.SystemActionKind
import com.phonespace.core.contract.SystemActionLauncher
import com.phonespace.core.contract.SystemStatusFacade
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.CollapsibleHeaderContainer
import com.phonespace.core.designsystem.FrostedCapsuleSegmentedControl
import com.phonespace.core.designsystem.LocalPhoneSpaceColors
import com.phonespace.core.designsystem.PageHeaderBar
import com.phonespace.core.designsystem.PhoneSpaceCornerRadius
import com.phonespace.core.designsystem.PhoneSpaceMotion
import com.phonespace.core.designsystem.PhoneSpaceSpacing
import com.phonespace.core.designsystem.PremiumCardSurface
import com.phonespace.core.designsystem.StatusPillBadge
import com.phonespace.core.designsystem.ThemeMode
import com.phonespace.core.designsystem.rememberPhoneSpaceHaptics
import com.phonespace.core.designsystem.tactilePressScale
import kotlinx.coroutines.launch

/**
 * 阶段 3 精修版设置、隐私与排障次级页面（Material 3 原生 Tonal 层级，完整支持明暗主题与外观设置）：
 * - Tier 1 零联网信任卡：突出“本 App 没有联网权限”离线核验；
 * - Tier 2 外观与显示卡：支持「跟随系统 / 浅色 / 深色」切换与 Android 12+ Material You 动态取色；
 * - Tier 3 分步权限向导卡：单张分层白/暗卡，通过细分割线串联 3 步授权；
 * - Tier 4 排障工具卡：OutlinedButton 导出本地脱敏日志，配合浮层 SnackbarHost 提示无跳动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsStage3Screen(
    systemStatusFacade: SystemStatusFacade,
    actionLauncher: SystemActionLauncher,
    onShareExportedLog: (filePath: String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    isFakeMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: ((ThemeMode) -> Unit)? = null,
    dynamicColorEnabled: Boolean = false,
    onDynamicColorChange: ((Boolean) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val permissions by systemStatusFacade.permissionsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var privacyReport by remember { mutableStateOf<OfflinePrivacyReport?>(null) }

    LaunchedEffect(systemStatusFacade, isFakeMode) {
        systemStatusFacade.refreshPermissions()
        privacyReport = systemStatusFacade.getOfflinePrivacyReport()
    }

    val coreGrantedCount = listOf(
        permissions.allFilesAccess == PermissionState.GRANTED,
        permissions.usageStatsAccess == PermissionState.GRANTED,
    ).count { it }
    // 控制上层标题栏是否随下滑向上隐去，滑回最顶部或点击顶部倒三角自动拉回
    var isHeaderCollapsed by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CollapsibleHeaderContainer(
            isCollapsed = isHeaderCollapsed,
            onCollapsedChange = { isHeaderCollapsed = it },
            isContentAtTop = isAtTop,
            modifier = Modifier.padding(horizontal = PhoneSpaceSpacing.screenHorizontal),
            headerContent = {
                PageHeaderBar(
                    title = "设置与隐私证明",
                    subtitle = "纯本地离线运行 · Android API ${permissions.androidApiLevel}",
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    navigationIcon = if (onBack != null) {
                        {
                            IconButton(
                                onClick = {
                                    haptics.tapTick()
                                    onBack()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
            },
            content = { contentModifier ->
                LazyColumn(
                    state = listState,
                    modifier = contentModifier,
                    contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Tier 1：素瓷零联网信任卡（正常态采用干净瓷白光学卡片 + 淡染松绿徽章；仅核验异常时切入警报底色）
                    item(key = "offline_proof") {
                        val report = privacyReport
                        val isOfflineSafe = report != null && !report.hasInternetPermission
                        // 使用 EffectsFast（临界阻尼 1.0f，0% 过冲）平滑过渡核验中到安全态的卡片配色，避免闪烁突兀
                        val cardBg by animateColorAsState(
                            targetValue = if (isOfflineSafe) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "offlineProofCardBg",
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isOfflineSafe) {
                                extColors.cardBorderHairline
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
                            },
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "offlineProofBorder",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isOfflineSafe) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "offlineProofFg",
                        )
                        val noteColor by animateColorAsState(
                            targetValue = if (isOfflineSafe) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                            },
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "offlineProofNoteColor",
                        )
                        val dividerColor by animateColorAsState(
                            targetValue = if (isOfflineSafe) {
                                extColors.dividerHairline
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                            },
                            animationSpec = PhoneSpaceMotion.effectsFast(),
                            label = "offlineProofDividerColor",
                        )

                        PremiumCardSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            containerColor = cardBg,
                            borderColor = borderColor,
                        ) {
                            Column(
                                modifier = Modifier.padding(PhoneSpaceSpacing.heroPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = if (isOfflineSafe) extColors.success else fg,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = "本 App 没有联网权限",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = fg,
                                        )
                                    }
                                    StatusPillBadge(
                                        text = if (isOfflineSafe) "100% 离线核验" else "核验中",
                                        containerColor = if (isOfflineSafe) {
                                            extColors.success.copy(alpha = 0.12f)
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        contentColor = if (isOfflineSafe) {
                                            extColors.success
                                        } else {
                                            MaterialTheme.colorScheme.onError
                                        },
                                        borderColor = if (isOfflineSafe) {
                                            extColors.success.copy(alpha = 0.24f)
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        leadingIcon = if (isOfflineSafe) Icons.Rounded.Check else Icons.Rounded.Lock,
                                        pillShape = true,
                                    )
                                }

                                HorizontalDivider(color = dividerColor)

                                if (report != null) {
                                    Text(
                                        text = report.summaryHeadline,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fg,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        report.detailNotes.forEach { note ->
                                            Text(
                                                text = "• $note",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = noteColor,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "正在实时核验应用清单权限…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = noteColor,
                                    )
                                }
                            }
                        }
                    }

                    // Tier 2：外观与显示偏好卡（支持深浅切换与 Android 12+ 动态取色）
                    if (onThemeModeChange != null) {
                        item(key = "appearance_settings") {
                            val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            // 内含 42dp 胶囊分段控件（R_inner=21dp），外卡提升为 24dp 以防止逆同心挤压感
                            PremiumCardSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.extraLarge,
                            ) {
                                Column(
                                    modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("外观与显示", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "切换界面主题明暗，夜间模式采用低眩光暖炭表面",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    val modeOptions = listOf(
                                        ThemeMode.SYSTEM to "跟随系统",
                                        ThemeMode.LIGHT to "浅色",
                                        ThemeMode.DARK to "深色",
                                    )
                                    // FrostedCapsuleSegmentedControl 内部已统一集成 tapTick/segmentTick/confirm 触觉反馈
                                    FrostedCapsuleSegmentedControl(
                                        options = modeOptions.map { it.second },
                                        selectedIndex = modeOptions.indexOfFirst { it.first == themeMode }.coerceAtLeast(0),
                                        onSelect = { idx -> onThemeModeChange(modeOptions[idx].first) },
                                        height = 42.dp,
                                    )

                                    if (onDynamicColorChange != null) {
                                        HorizontalDivider(color = extColors.dividerHairline)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = PhoneSpaceSpacing.minTouchTarget),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "Material You 动态取色",
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                Text(
                                                    text = if (supportsDynamicColor) {
                                                        "跟随系统壁纸自动生成按钮与容器配色"
                                                    } else {
                                                        "当前系统低于 Android 12，将保持去芜素瓷配色"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Switch(
                                                checked = dynamicColorEnabled && supportsDynamicColor,
                                                onCheckedChange = { enabled ->
                                                    // 切换动态取色开关时给出轻触震动反馈
                                                    haptics.tapTick()
                                                    onDynamicColorChange(enabled)
                                                },
                                                enabled = supportsDynamicColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Tier 3：合并式分步权限清单分组卡
                    item(key = "permission_checklist") {
                        PremiumCardSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(
                                modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("分步权限向导", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "核心扫描权限已开启 $coreGrantedCount/2 项（不强迫一次性全开）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.tapTick()
                                            scope.launch { systemStatusFacade.refreshPermissions() }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "刷新权限状态",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }

                                // 权限进度条采用 SpatialDefault 弹簧平滑推进，避免授权归来后进度条生硬跳变
                                val animatedPermProgress by animateFloatAsState(
                                    targetValue = coreGrantedCount / 2f,
                                    animationSpec = PhoneSpaceMotion.spatialDefault(),
                                    label = "permProgress",
                                )
                                LinearProgressIndicator(
                                    progress = { animatedPermProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(PhoneSpaceCornerRadius.full)),
                                )

                                HorizontalDivider(color = extColors.dividerHairline)

                                PermissionChecklistRow(
                                    stepNumber = 1,
                                    title = "所有文件访问权限（推荐开启）",
                                    purpose = "用于后台精确校准公共目录大小，找出大视频、旧安装包和重复文件。绝不读取其他 App 私有目录。",
                                    state = permissions.allFilesAccess,
                                    onRequest = {
                                        scope.launch {
                                            val action = systemStatusFacade.createPermissionRequestAction(
                                                SystemActionKind.REQUEST_ALL_FILES_ACCESS
                                            )
                                            val granted = actionLauncher.launch(action)
                                            systemStatusFacade.onSystemActionResult(action.id, granted)
                                        }
                                    },
                                )

                                HorizontalDivider(color = extColors.dividerHairline)

                                PermissionChecklistRow(
                                    stepNumber = 2,
                                    title = "使用情况访问权限（推荐开启）",
                                    purpose = "用于按系统口径读取总容量，以及各 App 本体/私有数据/缓存三笔账（按 UID 去重对齐系统设置）。",
                                    state = permissions.usageStatsAccess,
                                    onRequest = {
                                        scope.launch {
                                            val action = systemStatusFacade.createPermissionRequestAction(
                                                SystemActionKind.REQUEST_USAGE_STATS
                                            )
                                            val granted = actionLauncher.launch(action)
                                            systemStatusFacade.onSystemActionResult(action.id, granted)
                                        }
                                    },
                                )

                                HorizontalDivider(color = extColors.dividerHairline)

                                PermissionChecklistRow(
                                    stepNumber = 3,
                                    title = "媒体管理权限（可选 · Android 12+）",
                                    purpose = "开启后滑卡点“移入回收站”可免弹二次确认框；不开启也能用（提交时仅弹 1 次确认框）。",
                                    state = permissions.manageMediaAccess,
                                    onRequest = {
                                        scope.launch {
                                            val action = systemStatusFacade.createPermissionRequestAction(
                                                SystemActionKind.REQUEST_MANAGE_MEDIA
                                            )
                                            val granted = actionLauncher.launch(action)
                                            systemStatusFacade.onSystemActionResult(action.id, granted)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Tier 4：低调本地排障日志工具卡
                    item(key = "log_export") {
                        val exportInteraction = remember { MutableInteractionSource() }
                        PremiumCardSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(
                                modifier = Modifier.padding(PhoneSpaceSpacing.cardPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("本地排障日志导出", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "日志仅保存在手机私有目录（双文件轮转上限 5 MB），自动脱敏用户名与隐私文件名，绝不包含照片名称或聊天记录。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(color = extColors.dividerHairline)
                                OutlinedButton(
                                    onClick = {
                                        // 点击导出按钮立即响应轻触，导出成功后再给予确认触觉反馈
                                        haptics.tapTick()
                                        scope.launch {
                                            when (val result = systemStatusFacade.prepareLogExport()) {
                                                is TaskState.Success -> {
                                                    haptics.confirm()
                                                    val sizeLabel = StorageSizeFormatter.format(result.data.sizeBytes)
                                                    snackbarHostState.showSnackbar(
                                                        "已准备日志 ${result.data.fileName}（$sizeLabel）"
                                                    )
                                                    onShareExportedLog(result.data.logFilePath)
                                                }

                                                is TaskState.Error -> {
                                                    haptics.reject()
                                                    snackbarHostState.showSnackbar(result.userMessage)
                                                }
                                                else -> Unit
                                            }
                                        }
                                    },
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, extColors.cardBorderHairline),
                                    interactionSource = exportInteraction,
                                    modifier = Modifier
                                        .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                                        .tactilePressScale(interactionSource = exportInteraction),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("导出脱敏排障日志")
                                }
                            }
                        }
                    }
                }
            },
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun PermissionChecklistRow(
    stepNumber: Int,
    title: String,
    purpose: String,
    state: PermissionState,
    onRequest: () -> Unit,
) {
    val extColors = LocalPhoneSpaceColors.current
    val haptics = rememberPhoneSpaceHaptics()
    val isGranted = state == PermissionState.GRANTED
    // 权限状态切换时颜色采用 EffectsFast（0% 过冲）柔和过渡
    val stepBadgeBg by animateColorAsState(
        targetValue = if (isGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "permStepBg",
    )
    val pillBg by animateColorAsState(
        targetValue = if (isGranted) {
            extColors.success.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "permPillBg",
    )
    val pillContentColor by animateColorAsState(
        targetValue = if (isGranted) extColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "permPillContent",
    )
    val pillBorderColor by animateColorAsState(
        targetValue = if (isGranted) {
            extColors.success.copy(alpha = 0.24f)
        } else {
            extColors.dividerHairline
        },
        animationSpec = PhoneSpaceMotion.effectsFast(),
        label = "permPillBorder",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(stepBadgeBg),
            contentAlignment = Alignment.Center,
        ) {
            if (isGranted) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已授予",
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(15.dp),
                )
            } else {
                Text(
                    text = stepNumber.toString(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = purpose,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val statusLabel = when (state) {
                    PermissionState.GRANTED -> "已开启"
                    PermissionState.DENIED -> "暂未开启"
                    PermissionState.NOT_APPLICABLE -> "当前系统版本无需此项"
                }
                // 已开启使用淡染松绿胶囊+勾选图标，未开启使用极淡瓷灰胶囊+发丝描边
                StatusPillBadge(
                    text = statusLabel,
                    containerColor = pillBg,
                    contentColor = pillContentColor,
                    borderColor = pillBorderColor,
                    leadingIcon = if (isGranted) Icons.Rounded.Check else null,
                )

                // 权限授予后「去开启」按钮以非对称快速退场节奏收起（SpatialFast + EffectsFast）
                AnimatedVisibility(
                    visible = state == PermissionState.DENIED,
                    enter = fadeIn(PhoneSpaceMotion.effectsDefault()) +
                        expandHorizontally(
                            expandFrom = Alignment.End,
                            animationSpec = PhoneSpaceMotion.spatialDefault(),
                        ),
                    exit = fadeOut(PhoneSpaceMotion.effectsFast()) +
                        shrinkHorizontally(
                            shrinkTowards = Alignment.End,
                            animationSpec = PhoneSpaceMotion.spatialFast(),
                        ),
                ) {
                    val requestInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            // 触发权限申请前先给出轻触震动
                            haptics.tapTick()
                            onRequest()
                        },
                        shape = MaterialTheme.shapes.medium,
                        interactionSource = requestInteraction,
                        modifier = Modifier
                            .heightIn(min = PhoneSpaceSpacing.minTouchTarget)
                            .tactilePressScale(interactionSource = requestInteraction),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Text("去开启")
                    }
                }
            }
        }
    }
}
