package com.phonespace.app

import android.app.Activity
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.phonespace.core.contract.TaskState
import com.phonespace.core.designsystem.PhoneSpaceTheme
import com.phonespace.core.designsystem.ThemeMode
import com.phonespace.core.impl.ExternalFilePickerCodec
import com.phonespace.feature.files.ExternalFilePickerStage3Screen
import com.phonespace.feature.files.ExternalFilePickerState

private const val PICKER_PREFS_UI = "phonespace_ui_prefs"
private const val PICKER_KEY_THEME_MODE = "theme_mode"
private const val PICKER_KEY_DYNAMIC_COLOR = "dynamic_color"

/**
 * 第三方软件选文件上传独立入口（响应 ACTION_GET_CONTENT 等系统选文件协议）：
 * - 与主大厅 MainActivity 彻底分离返回栈，选择完毕立即 setResult 并 finish() 回到发起方 App；
 * - 强制走 realContainer，通过 PublicStorageFileProvider 签发真实公共文件的只读 content:// URI。
 */
class ExternalFilePickerActivity : ComponentActivity() {

    private lateinit var actionLauncher: ActivitySystemActionLauncher

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val pickRequest = ExternalFilePickerCodec.parseIncomingPickIntent(
            intent = intent,
            callerLabel = resolveCallerAppName(),
        )
        if (pickRequest == null) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val spaceApp = application as SpaceApplication
        // 第三方选文件上传必须签发真实手机文件 URI，不能使用假数据路径
        val realContainer = spaceApp.realContainer
        actionLauncher = ActivitySystemActionLauncher(
            activity = this,
            registry = spaceApp.realActionRegistry(),
            isFakeModeProvider = { false },
        )

        val prefs = getSharedPreferences(PICKER_PREFS_UI, Context.MODE_PRIVATE)
        val themeMode = runCatching {
            ThemeMode.valueOf(
                prefs.getString(PICKER_KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
            )
        }.getOrDefault(ThemeMode.SYSTEM)
        val dynamicColorEnabled = prefs.getBoolean(PICKER_KEY_DYNAMIC_COLOR, false)

        setContent {
            val systemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(resolvedDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (resolvedDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (resolvedDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            PhoneSpaceTheme(
                darkTheme = resolvedDarkTheme,
                dynamicColor = dynamicColorEnabled,
            ) {
                val pickerState = remember { ExternalFilePickerState() }
                // 多选态按下系统返回键：先退出多选态并收起底部 OK 胶囊，再次返回才退出选文件页
                BackHandler(enabled = pickerState.isMultiSelectMode) {
                    pickerState.exitMultiSelect()
                }

                ExternalFilePickerStage3Screen(
                    pickRequest = pickRequest,
                    fileCategoryFacade = realContainer.fileCategoryFacade,
                    storageOverviewFacade = realContainer.storageOverviewFacade,
                    systemStatusFacade = realContainer.systemStatusFacade,
                    actionLauncher = actionLauncher,
                    pickerState = pickerState,
                    onSubmitSelection = { selectedPaths ->
                        when (
                            val check = realContainer.fileCategoryFacade.validateExternalPickSelection(
                                paths = selectedPaths,
                                request = pickRequest,
                            )
                        ) {
                            is TaskState.Error -> check.userMessage
                            is TaskState.Success -> {
                                val resultIntent = ExternalFilePickerCodec.buildPickResultIntent(
                                    context = this@ExternalFilePickerActivity,
                                    acceptedPaths = check.data.acceptedPaths,
                                    allowMultiple = pickRequest.allowMultiple,
                                )
                                if (resultIntent != null) {
                                    setResult(Activity.RESULT_OK, resultIntent)
                                    finish()
                                    null
                                } else {
                                    "无法生成该文件的安全读取链接，请更换文件重试。"
                                }
                            }

                            else -> "校验所选文件失败，请稍后重试。"
                        }
                    },
                    onCancel = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    /** 解析发起选文件请求的第三方应用名称，解析不到时安全回退为 null */
    @Suppress("DEPRECATION")
    private fun resolveCallerAppName(): String? {
        val pkg = callingPackage?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo)?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
