package com.phonespace.core.impl.provider

import android.content.Context
import androidx.core.content.FileProvider

/**
 * 公共文件只读分享 / 打开 / 第三方选择专用 FileProvider。
 *
 * 工程隔离设计：
 * 与 AndroidManifest 中日志导出的 `logprovider` 彻底分开，
 * 避免两个 FileProvider 的 `<paths>` 配置相互污染。
 */
class PublicStorageFileProvider : FileProvider() {
    companion object {
        /** 清单中注册的 Authority 后缀 */
        const val AUTHORITY_SUFFIX: String = ".fileprovider"

        /** 根据应用包名拼接完整的 FileProvider Authority */
        fun authority(context: Context): String = "${context.packageName}$AUTHORITY_SUFFIX"
    }
}
