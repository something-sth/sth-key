package com.something.sthkey.data.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.something.sthkey.domain.config.defaultConfig

/**
 * 配置包 manifest 的**平台与版本**字段（2026-12-18）。
 *
 * 用户要求：「导出的版本号后面加 `-Android` 后缀，将来 Windows 端照搬」。
 * 这些测试把"后缀只出现在 manifest、不污染 VERSION_NAME"钉住。
 */
class ConfigPackageManifestTest {

    private fun encode(
        appVersion: String = ConfigPackageCodec.packageAppVersion("2.9.0"),
    ): String = ConfigPackageCodec.encodeManifest(
        config = defaultConfig(),
        appVersion = appVersion,
        exportedAt = 1_700_000_000_000,
        fontFiles = emptyList(),
        live2d = null,
    )

    @Test
    fun `包版本号带 Android 后缀`() {
        assertEquals("2.9.0-Android", ConfigPackageCodec.packageAppVersion("2.9.0"))
    }

    @Test
    fun `manifest 写入了 platform 字段`() {
        val manifest = ConfigPackageCodec.decodeManifest(encode())
        assertEquals(ConfigPackageCodec.PLATFORM_ANDROID, manifest?.platform)
        assertEquals("android", manifest?.platform)
    }

    @Test
    fun `manifest 的 appVersion 是带后缀的`() {
        val manifest = ConfigPackageCodec.decodeManifest(encode())
        assertEquals("2.9.0-Android", manifest?.appVersion)
    }

    @Test
    fun `老包没有 platform 字段时读成空串而不是崩`() {
        /*
         * ⚠️ 老版本导出的包没有 `platform`：`optString` 返回空串。
         * 读取侧必须容忍 —— 导入报告里会显示成"导出自 v2.9.0"（不带括号平台）。
         *
         * ⚠️ 用真正的 JSON 操作删字段，不要对字符串做 replace：
         * 缩进/键顺序一变就删不干净，测试会"假通过"。
         */
        val json = org.json.JSONObject(encode())
        json.remove("platform")
        val manifest = ConfigPackageCodec.decodeManifest(json.toString())
        assertEquals("", manifest?.platform)
        /* 其它字段不受影响 */
        assertEquals("2.9.0-Android", manifest?.appVersion)
    }

    @Test
    fun `format 校验仍然生效`() {
        /* platform 是附加字段，不该影响原有校验 */
        val raw = encode().replace(ConfigPackageCodec.FORMAT_ID, "other-app")
        assertNull(ConfigPackageCodec.decodeManifest(raw))
    }

    @Test
    fun `VERSION_NAME 不带平台后缀`() {
        /*
         * ⚠️ 这条是"反例守卫"：`BuildConfig.VERSION_NAME` 要拿去做
         * 公告已读比对与版本比较，必须保持裸版本号。
         * 判据是"不含短横线"（版本号本身不会有）。
         */
        assertFalse(
            com.something.sthkey.BuildConfig.VERSION_NAME.contains("-Android"),
        )
        assertTrue(com.something.sthkey.BuildConfig.VERSION_NAME.isNotBlank())
    }
}
