package com.something.sthkey.core.system

import android.content.pm.ApplicationInfo
import android.os.Build
import com.something.sthkey.core.log.AppLog

/**
 * **预测性返回**（Android 14+）的运行时开关。
 *
 * ============================================================
 * ⚠️ 这不是 miuix 的功能 —— 它是 Android 平台的 `OnBackInvokedCallback` 机制
 * ============================================================
 * 我一开始以为它来自 miuix，查了 SukiSU 才发现它在它的 `KernelSUApplication` 里：
 *
 * ```kotlin
 * if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
 *     val enable = SettingsRepositoryImpl().enablePredictiveBack
 *     HiddenApiBypass.addHiddenApiExemptions(
 *         "Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback"
 *     )
 *     setEnableOnBackInvokedCallback(applicationInfo, enable)
 * }
 * ```
 *
 * ===
 *
 * ## 为什么走隐藏 API
 *
 * `android:enableOnBackInvokedCallback` 是 <application> 上的**静态属性**
 * （清单里写死）。要**运行时**开关它，只能调 `ApplicationInfo` 上的
 * 隐藏方法 `setEnableOnBackInvokedCallback(Boolean)`。
 *
 * ⚠️ 这需要 `HiddenApiBypass`（项目本来就引了它，libadb 也要用）。
 *
 * ===
 *
 * ## 生效条件
 *
 * | 条件 | 说明 |
 * |---|---|
 * | Android **14+**（UPSIDE_DOWN_CAKE） | 系统 API 从 14 才有 |
 * | 清单里 `android:enableOnBackInvokedCallback` | **必须**设 true，否则系统直接不启用 |
 * | `hiddenapibypass` 调用成功 | 失败只记日志，不影响功能（退回非预测性） |
 */
object PredictiveBack {

    private const val TAG = "PredictiveBack"

    /** 这个设备支持预测性返回吗（Android 14+） */
    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * 应用预测性返回开关。
     *
     * ⚠️ 必须在 **`Application.onCreate` 之前或之中**调用 —— 系统读的是
     * `ApplicationInfo` 上的标记，太晚改不会生效。
     *
     * ⚠️ 隐藏 API 调用失败**不抛异常**（`runCatching`）—— 最差情况是
     * 退回系统默认（非预测性），游戏功能不受影响。
     *
     * @param appInfo 应用的 `ApplicationInfo`（`packageManager.getApplicationInfo(...)`
     *   或 `applicationInfo`）
     * @param enable 是否启用
     * @return 是否调用成功（诊断用）
     */
    fun apply(appInfo: ApplicationInfo, enable: Boolean): Boolean {
        if (!isSupported) {
            AppLog.i(TAG, "预测性返回：Android ${Build.VERSION.SDK_INT} 不支持（需要 14+）")
            return false
        }
        /*
         * ⚠️ 豁免全类路径（"L"）已经在 `SthKeyApplication.attachBaseContext`
         * 里做过了（libadb 需要）—— 所以这里**不用再加**豁免。
         *
         * 但为了不依赖"别处恰好加过"，这里还是显式补一次具体方法签名 ——
         * 幂等，成本几乎为零。
         */
        runCatching {
            org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback",
            )
        }
        return runCatching {
            val method = ApplicationInfo::class.java.getDeclaredMethod(
                "setEnableOnBackInvokedCallback",
                Boolean::class.javaPrimitiveType,
            )
            method.isAccessible = true
            method.invoke(appInfo, enable)
            AppLog.i(TAG, "预测性返回已${if (enable) "开启" else "关闭"}")
            true
        }.getOrElse { e ->
            AppLog.w(TAG, "预测性返回设置失败：${e.javaClass.simpleName}")
            false
        }
    }
}
