package com.something.sthkey.data.config

import com.something.sthkey.domain.config.KeyStrokesConfig
import com.something.sthkey.domain.font.bitmap.BitmapFontSpec
import com.something.sthkey.core.log.AppLog
import org.json.JSONObject

/**
 * 一份配置包（`.sthkey`）的读写。
 *
 * ============================================================
 * 包结构
 * ============================================================
 * ```
 * 我的配置.sthkey          （本质是 zip）
 * ├── manifest.json        元信息：格式标识、版本、名称、描述、样式
 * ├── params.json          全部功能参数（就是配置页能改的那些）
 * └── assets/
 *     └── fonts/           这个配置用到的**导入字体**（导出时按需复制）
 *         └── xxx.ttf
 * ```
 *
 * ============================================================
 * 只有"导入字体"会进包
 * ============================================================
 * 字体有三种来源（见 `FontRegistry.FontKind`），但需要跟着包走的**只有一种**：
 *
 * | 来源 | 进包？ | 为什么 |
 * |---|---|---|
 * | 系统字体 `system:*` | ❌ | 每台设备都有 |
 * | 内置字体 `builtin:*` | ❌ | **装了本应用就有** —— 见下 |
 * | 导入字体 `imported:*` | ✅ | 只存在于导出方的设备上 |
 *
 * 内置字体当年是跟着包一起导出的，那是**多此一举**：它随应用打包，
 * 每个用户手上都有一份（从加入自定义字体的那个版本起就有）。
 * 现在和系统字体同一套处理：**只存 id**，导入方直接用自己那份。
 * 一份包因此能小好几 MB。
 *
 * ============================================================
 * 为什么 manifest 与 params 分开
 * ============================================================
 * manifest 是"给人看、给列表用"的轻量元信息，params 是完整的参数集合。
 * 分开之后：
 * - 未来做"配置分享预览"只需要读 manifest，不必解析全部参数；
 * - 参数结构大改时，manifest 的结构可以保持稳定。
 *
 * 代价是两个文件可能出现"只有一半能读"的中间态（例如解压中断），
 * 因此导入时 **manifest 读不出来就直接报错**，不做半份入库。
 *
 * ============================================================
 * 后缀
 * ============================================================
 * 导出用 `.sthkey`：它是**只有本应用能读的配置包**，用 `.zip` 会让人
 * 误以为"解压出来就能用"，也容易和同类项目的产物混淆。
 * 导入时同时接受 `.zip`，兼容手滑改名的文件。
 * 与此同时 manifest 里写了 [FORMAT_ID]，导入时会校验 —— 随便一个 zip 不会被误读。
 */
object ConfigPackageCodec {

    /** 包格式标识；导入时校验，防止把任意 zip 当成配置 */
    const val FORMAT_ID = "sthkey-config"

    /** 当前包格式版本 */
    const val FORMAT_VERSION = 1

    /**
     * 导出平台标识（写入 manifest 的 `platform`）。
     *
     * ⚠️ **不要**把它拼进 `BuildConfig.VERSION_NAME` —— 那个值要拿去做
     * 公告已读比对与版本大小比较，加后缀会把逻辑搞坏（见 `packageAppVersion`）。
     */
    const val PLATFORM_ANDROID = "android"

    /** 导出后缀 */
    const val EXTENSION = ".sthkey"

    /** 导入时也接受的后缀（用户可能手动改成 .zip） */
    val ACCEPTED_EXTENSIONS = listOf(".sthkey", ".zip")

    /** 包内路径常量 */
    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_PARAMS = "params.json"

    /**
     * 包内字体目录（**复数**）。
     *
     * ============================================================
     * 与 [LEGACY_DIR_FONT]（单数）刻意分开
     * ============================================================
     * 老的 `.sthkey` 包是**为 Key 样式设计的**，一份配置只有一个字体，
     * 所以当年用的是单数 `assets/font/`。自定义 Key 不一样：
     * 每个组件都能有自己的字体，于是一份配置可能带**多个**字体文件 ——
     * 单数那个名字就不合适了。
     *
     * 两个前缀长度不同、`assets/font/` 也不是 `assets/fonts/` 的前缀
     * （第 13 个字符是 `/` 与 `s`），所以**不会互相误匹配**：
     * 读条目时按各自的前缀找就行，不需要任何迁移。
     */
    const val DIR_FONTS = "assets/fonts/"

    /**
     * 旧包的字体目录（**单数**），只用于**读**。
     *
     * 老的 Key 样式配置包用的是这个前缀。新包一律写 [DIR_FONTS]。
     */
    const val LEGACY_DIR_FONT = "assets/font/"

    /**
     * Live2D 模型在包内的目录。
     *
     * 与 [DIR_FONT] 平级、**一个模型一个子目录**，里面放模型的原始文件
     * （`moc3` / 贴图 / 皮肤包资源），导入时生成的 `index.html` 与
     * `modeldata.js` **不进包**（那是本机生成物，且会污染内容摘要）。
     */
    const val DIR_LIVE2D = "assets/live2d/"

    /**
     * 自定义 Key 媒体资源在包内的目录。
     *
     * ⚠️ 收一层 `media/` 再按类型分（用户建议 `assets/images` 等平铺）:
     * 多这一层是为了**命名空间** —— 以后可能加音频/图层等其它资源，
     * 平铺的话 `assets/` 下会越来越乱，导入端还得逐个前缀判断。
     * 目录名只给人看，真正的类型以 manifest 里的 `kind` 为准。
     */
    const val DIR_MEDIA = "assets/media/"

    /** params.json 里存字体的路径前缀：`sthkey-font://<包内相对路径>` */
    const val FONT_URI_PREFIX = "sthkey-font://"

    /** params.json 里存 Live2D 模型的路径前缀：`sthkey-live2d://<包内目录相对路径>` */
    const val LIVE2D_URI_PREFIX = "sthkey-live2d://"

    /**
     * 写进 manifest 的应用版本号：`2.9.0-Android`。
     *
     * ============================================================
     * ⚠️ 为什么**不直接改 `BuildConfig.VERSION_NAME`**
     * ============================================================
     * 那个值有 13 处引用，其中两处是**逻辑比较**：
     * - 公告已读判断（`announcementVersion != VERSION_NAME`）
     * - 检查更新（`info.isNewerThan(versionCode, versionName)`）
     *
     * 给它加后缀，等于让"版本号"这个语义在比较时变成 `2.9.0-Android`，
     * 与 `version.json` 里的 `2.9.0` 对不上，换平台后更乱。
     *
     * 所以**只在包 manifest 这一处**拼平台后缀 —— 它的用途就是
     * "让导入方知道这份包从哪个平台的哪个版本导出来的"，
     * 而跨平台（将来有 Windows 端）时这个信息正是必需的。
     *
     * ⚠️ 将来 Windows 端写 `2.9.0-Windows` 即可，函数不用改。
     */
    fun packageAppVersion(versionName: String): String = "$versionName-Android"

    /**
     * 元信息。
     *
     * @param format 固定为 [FORMAT_ID]，导入时校验
     * @param formatVersion 包结构版本
     * @param appVersion 导出时的应用版本，便于排查"哪个版本导出的"
     * @param exportedAt 导出时间（Unix 毫秒）
     * @param fontFiles 包内字体：包内相对路径 → 字体元信息
     * @param live2d 包内携带的 Live2D 模型；不携带（内置模型或按键样式）时为 null
     */
    data class Manifest(
        val format: String,
        val formatVersion: Int,
        val appVersion: String,
        /**
         * 导出平台（[PLATFORM_ANDROID] 等）。
         *
         * ⚠️ 与 [appVersion] 的后缀是冗余的，但**不该只靠字符串解析**：
         * 将来版本号里若出现连字符（预发布 `2.9.0-rc1`），
         * 靠 split('-') 取平台就会分错。字段明确、字符串给人看。
         *
         * 老包没有这个字段 → 空串，按 Android 处理（没有别的平台过）。
         */
        val platform: String = "",
        val exportedAt: Long,
        val name: String,
        val description: String,
        val styleId: String,
        val fontFiles: List<FontFileInfo>,
        val live2d: Live2DFileInfo? = null,
        /** 包内媒体资源（图片/动图/视频），见 [MediaFileInfo] */
        val mediaFiles: List<MediaFileInfo> = emptyList(),
    )

    /**
     * 包内一个媒体资源的元信息。
     *
     * @param id 导出方资源库里的 id；导入方会按内容去重后**重映射**
     * @param name 原始显示名
     * @param kind `image` / `gif` / `video`
     * @param path 包内相对路径，例如 `assets/media/images/cat.png`
     */
    data class MediaFileInfo(
        val id: String,
        val name: String,
        val kind: String,
        val path: String,
    )

    /** 包内一个字体的元信息 */
    data class FontFileInfo(
        /** 包内相对路径，例如 `assets/font/minecraft.ttf` */
        val path: String,
        /** 原始显示名 */
        val displayName: String,
        /** 内容 SHA-256；导入时用来判断"这个字体本地已经有了" */
        val sha256: String,
        /**
         * 图片字体的规格；`null` = 这是一个矢量字体（`.ttf` 等）。
         *
         * ============================================================
         * 为什么规格必须**跟着包一起走**
         * ============================================================
         * 图片字体的"怎么切格子、怎么取遮罩、ascent 多少"是一组参数，
         * 它们**不在配置里**（配置只存一个 `bitmapFontId`），
         * 而是存在导出方的字体库里。
         *
         * 不带的话，导入方拿到那张 PNG 也不知道该怎么解析 ——
         * 只能猜一套默认值，而图片字体的规格恰恰是**因图而异**的
         * （不同材质包的行列数、遮罩模式、ascent 都可能不同）。
         */
        val bitmap: BitmapFontSpec? = null,
    )

    /**
     * 包内一个 Live2D 模型的元信息。
     *
     * @param path 包内**目录**相对路径，例如 `assets/live2d/我的模型`
     * @param displayName 原始显示名
     * @param sha256 目录摘要（所有文件按路径排序后逐个摘要再汇总）；
     *   导入时用来判断"这个模型本地已经有了"
     * @param layout `full`（自带键帽皮肤包）/ `cat`（只有角色）
     */
    data class Live2DFileInfo(
        val path: String,
        val displayName: String,
        val sha256: String,
        val layout: String,
    )

    /* ============================================================
     * 写
     * ============================================================ */

    fun encodeManifest(
        config: KeyStrokesConfig,
        appVersion: String,
        exportedAt: Long,
        fontFiles: List<FontFileInfo>,
        live2d: Live2DFileInfo?,
        mediaFiles: List<MediaFileInfo> = emptyList(),
    ): String = JSONObject().apply {
        /* ⚠️ 说明放第一个字段：导出文件打开就能看到（程序读取时忽略） */
        ConfigJsonComments.putManifestComment(this, ConfigJsonComments.manifest())
        put("format", FORMAT_ID)
        put("formatVersion", FORMAT_VERSION)
        put("appVersion", appVersion)
        put("platform", PLATFORM_ANDROID)
        put("exportedAt", exportedAt)
        put("name", config.name)
        put("description", config.description)
        put("styleId", config.styleId)
        put(
            "fonts",
            org.json.JSONArray().apply {
                fontFiles.forEach { font ->
                    put(
                        JSONObject().apply {
                            put("path", font.path)
                            put("displayName", font.displayName)
                            put("sha256", font.sha256)

                            /*
                             * 图片字体的规格：把 `BitmapFontSpec` 的字段
                             * **平铺进来**，而不是套一层 `"bitmap": {...}`。
                             *
                             * 理由：`BitmapFontSpec.fromJson` 本来就是按
                             * "从同一个 JSON 对象里读这些字段"写的
                             * （字体库里也是这么存的），平铺之后读写
                             * 共用同一段逻辑，不会出现"两处的字段名不一致"。
                             *
                             * 矢量字体不写这些字段 —— 读取时靠 `maskMode`
                             * 在不在来判断这是不是一个图片字体。
                             */
                            font.bitmap?.let { spec ->
                                val specJson = spec.toJson()
                                specJson.keys().forEach { key ->
                                    put(key, specJson.get(key))
                                }
                            }
                        },
                    )
                }
            },
        )

        /*
         * 包内的 Live2D 模型；不携带时写 null。
         *
         * 写 null 而不是省略字段：读取方一眼能看出"这份包本来就没有模型"，
         * 不用去猜"是没带、还是导出时漏了"。
         */
        put(
            "live2d",
            live2d?.let { info ->
                JSONObject().apply {
                    put("path", info.path)
                    put("displayName", info.displayName)
                    put("sha256", info.sha256)
                    put("layout", info.layout)
                }
            } ?: JSONObject.NULL,
        )

        /* 包内媒体资源；没有时写空数组（与 live2d 同理:读的人不用猜） */
        put(
            "media",
            org.json.JSONArray().apply {
                mediaFiles.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("name", item.name)
                            put("kind", item.kind)
                            put("path", item.path)
                        },
                    )
                }
            },
        )
    }.toString(2)

    /* ============================================================
     * 读
     * ============================================================ */

    /**
     * 解析元信息。
     *
     * @return 格式不对时返回 null（调用方据此报"这不是配置包"）
     */
    fun decodeManifest(raw: String): Manifest? = try {
        val json = JSONObject(raw)
        if (json.optString("format") != FORMAT_ID) {
            null
        } else {
            val fonts = buildList {
                val array = json.optJSONArray("fonts") ?: return@buildList
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val path = item.optString("path")
                    if (path.isBlank()) continue
                    add(
                        FontFileInfo(
                            path = path,
                            displayName = item.optString("displayName").ifBlank { path },
                            sha256 = item.optString("sha256"),
                            /*
                             * 是不是图片字体，看 `maskMode` 在不在 ——
                             * 那是 [BitmapFontSpec.toJson] 一定会写的字段，
                             * 而矢量字体的条目里没有它。
                             *
                             * 用"某个字段存在与否"而不是加一个 `kind` 字段：
                             * 少一个要维护的枚举，也不会出现"kind 说是矢量、
                             * 实际带着一整套图片规格"这种自相矛盾的条目。
                             *
                             * 文件名传空串：真正的文件名在导入时定
                             * （落盘用 uuid），规格里的文件名只是个冗余记录。
                             */
                            bitmap = if (item.has("maskMode")) {
                                BitmapFontSpec.fromJson(item, atlasFileName = "")
                            } else {
                                null
                            },
                        ),
                    )
                }
            }

            /*
             * 包内模型；老包没有这个字段（读到 null 或缺失都算"没带模型"）。
             * path 为空时同样按"没带"处理 —— 一个没有路径的模型条目没有意义。
             */
            val live2d = json.optJSONObject("live2d")?.let { item ->
                val path = item.optString("path")
                if (path.isBlank()) {
                    null
                } else {
                    Live2DFileInfo(
                        path = path,
                        displayName = item.optString("displayName").ifBlank { path },
                        sha256 = item.optString("sha256"),
                        layout = item.optString("layout").ifBlank { "cat" },
                    )
                }
            }

            val mediaFiles = buildList {
                val array = json.optJSONArray("media") ?: return@buildList
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val path = item.optString("path")
                    val id = item.optString("id")
                    if (path.isBlank() || id.isBlank()) continue
                    add(
                        MediaFileInfo(
                            id = id,
                            name = item.optString("name").ifBlank { path.substringAfterLast('/') },
                            kind = item.optString("kind").ifBlank { "image" },
                            path = path,
                        ),
                    )
                }
            }

            Manifest(
                format = FORMAT_ID,
                formatVersion = json.optInt("formatVersion", 1),
                appVersion = json.optString("appVersion"),
                platform = json.optString("platform"),
                exportedAt = json.optLong("exportedAt", 0L),
                name = json.optString("name").ifBlank { "未命名配置" },
                description = json.optString("description", ""),
                styleId = json.optString("styleId"),
                fontFiles = fonts,
                live2d = live2d,
                mediaFiles = mediaFiles,
            )
        }
    } catch (_: Exception) {
        null
    }

    /**
     * 参数 JSON 与本版本的字段差异。
     *
     * @param unknown 配置里有、本版本**完全不认识**的字段（多半来自更新的版本）
     * @param missing 本版本认识、配置里没写的字段（会用默认值）
     * @param otherStyle 配置里有、但**属于别的样式**的字段
     */
    data class FieldDiff(
        val unknown: List<String>,
        val missing: List<String>,
        val otherStyle: List<String> = emptyList(),
    )

    /**
     * params.json 里**故意不写**的字段。
     *
     * 名称与描述的唯一出处是 manifest.json —— params 里再写一份就是两个真源。
     * 所以它们虽然在 KNOWN_KEYS 里（编解码器认识，读旧包时也能容忍），
     * 却绝不能算进"缺失字段"：否则每导入一个自家导出的包，
     * 报告都会说"名称、描述用了默认值"，把正常情况说成异常。
     */
    private val MANIFEST_OWNED_KEYS: Set<String> = setOf("name", "description")

    /**
     * 比对一份 params.json 与本版本的字段差异。
     *
     * ============================================================
     * ⚠️⚠️ 基准必须**按这份配置自己的样式**算（用户报的问题）
     * ============================================================
     * 用户的原话:
     *
     * > 不过现在导入配置显示的字段差异还没改，我**导出再导入有一大堆字段差异**，
     * > 不过实际上没什么区别
     *
     * ⚠️ 成因:以前基准取的是 `KNOWN_KEYS`（**所有样式的并集**）。
     * 而编码现在是按样式只写相关字段的 —— 于是一份自定义 Key 配置
     * 会被拿去跟"键盘 + 手柄 + Live2D + 自定义"的全部字段比，
     * 每一项键盘字段都报成"缺失"。**那是把正常情况说成异常。**
     *
     * ⚠️ 现在改成 [JsonConfigCodec.expectedKeysFor]（按 `styleId`）。
     * 于是"导出再导入"应该**零差异** —— 那才是这两条列表该有的常态:
     * 有内容就说明真有问题。
     *
     * ⚠️ `styleId` 在 params 里一定存在（编码无条件写它），
     * 取不到时回落到默认样式。
     */
    fun compareFields(params: JSONObject): FieldDiff {
        /*
         * ⚠️ **以 `_` 开头的是元数据，不参与字段差异**（2026-11-15）。
         *
         * 导出时会在 params 顶部写 `_comment`（人读说明，见 `ConfigJsonComments`）。
         * 不过滤的话，每导入一次自家导出的包，导入报告都会多一条
         * "未识别字段：_comment" —— 把正常情况报成异常。
         */
        val present = params.keys().asSequence()
            .filterNot { it.startsWith("_") }
            .toSet()
        val expected = JsonConfigCodec.expectedKeysFor(params.optString("styleId")) -
            MANIFEST_OWNED_KEYS

        val unknown = present.filterNot { JsonConfigCodec.isKnownKey(it) }.sorted()
        /*
         * ⚠️ 单列"别的样式的字段":它既不是"未识别"（我们认识它），
         * 也不是"缺失"（这份配置本来就不该有它）。
         * 混进 unknown 会让人以为包有问题；混进 missing 就是用户报的那个现象。
         */
        val otherStyle = present
            .filter { it !in expected && it !in MANIFEST_OWNED_KEYS && it !in unknown }
            .sorted()

        /*
         * ============================================================
         * ⚠️ 自检:自家导出的包不该有任何"缺失"（只在真出问题时说话）
         * ============================================================
         * "按样式算基准"这件事的**正确性**没法靠单测保证 ——
         * 它取决于 `expectedKeysFor` 返回的集合与编码器真实写出的键是否一致，
         * 而编码要走 `org.json`（本地单测里是空壳）。
         *
         * ⚠️ 所以让**运行时自己核对**:一份本版本刚导出的包，
         * 导入时 `missing` 必须是空的。不是空的就说明两个集合漂了 ——
         * 那时 `AppLog.w` 会打出到底差哪些键，比"报告里一长串看不懂的名字"好查得多。
         *
         * ⚠️ 只在有差异时打日志 —— 正常情况**一声不吭**，
         * 否则每次导入都刷屏、真问题反而被淹掉。
         */
        if (expected.filterNot { it in present }.isNotEmpty() && unknown.isEmpty()) {
            AppLog.w(
                "ConfigDiff",
                "导入自检:「${params.optString("styleId")}」有 " +
                    "${expected.filterNot { it in present }.size} 个字段没写在包里 —— " +
                    "若这是本版本自己导出的包，说明「预期字段」与编码器漂了: " +
                    expected.filterNot { it in present }.sorted().joinToString(", "),
            )
        }

        return FieldDiff(
            unknown = unknown,
            missing = expected.filterNot { it in present }.sorted(),
            otherStyle = otherStyle,
        )
    }
}
