package com.something.sthkey.data.config

import com.something.sthkey.core.log.AppLog
import com.something.sthkey.domain.config.ANIMATION_DURATION_MAX
import com.something.sthkey.domain.config.ANIMATION_DURATION_MIN
import com.something.sthkey.domain.config.AnimationMode
import com.something.sthkey.domain.config.DEFAULT_FONT_ID
import com.something.sthkey.domain.config.ShadowMode
import com.something.sthkey.domain.config.TouchFeelSpec
import com.something.sthkey.domain.config.TouchRegion
import com.something.sthkey.domain.config.TouchRegionSpec
import com.something.sthkey.domain.config.TouchStickFeel
import com.something.sthkey.domain.custom.ComponentStyle
import com.something.sthkey.domain.custom.ComponentType
import com.something.sthkey.domain.custom.CustomComponent
import com.something.sthkey.domain.custom.CustomLayout
import com.something.sthkey.domain.custom.CustomLayoutSettings
import com.something.sthkey.domain.custom.CustomTouchRegion
import com.something.sthkey.domain.custom.CustomTouchRegionBinding
import com.something.sthkey.domain.custom.DEFAULT_CPS_KEY_CODES
import com.something.sthkey.domain.custom.DEFAULT_KEYBOARD_JOYSTICK_KEYS
import com.something.sthkey.domain.custom.JOYSTICK_FOLLOW_DURATION_MAX
import com.something.sthkey.domain.custom.JOYSTICK_FOLLOW_DURATION_MIN
import com.something.sthkey.domain.custom.JOYSTICK_SENSITIVITY_MAX
import com.something.sthkey.domain.custom.JOYSTICK_SENSITIVITY_MIN
import com.something.sthkey.domain.custom.JOYSTICK_SMOOTHING_MAX_MS
import com.something.sthkey.domain.custom.JOYSTICK_THRESHOLD_MIN
import com.something.sthkey.domain.custom.JoystickComponent
import com.something.sthkey.domain.custom.JoystickFollowMode
import com.something.sthkey.domain.custom.JoystickSource
import com.something.sthkey.domain.custom.KeyboardJoystickFeel
import com.something.sthkey.domain.custom.KeyComponent
import com.something.sthkey.domain.custom.MediaComponent
import com.something.sthkey.domain.custom.MediaFit
import com.something.sthkey.domain.custom.MediaKind
import com.something.sthkey.domain.custom.MouseJoystickFeel
import com.something.sthkey.domain.custom.StickSide
import com.something.sthkey.domain.custom.TextComponent
import com.something.sthkey.domain.custom.TouchDirection
import com.something.sthkey.domain.keys.KeyCodes
import org.json.JSONArray
import org.json.JSONObject


/**
 * 自定义 Key 布局的 JSON 编解码。
 *
 * ============================================================
 * 读取原则：宽容读、规范写
 * ============================================================
 * 与 [JsonConfigCodec] 一致，因为要面对三种输入：老配置（没有这一段）、
 * 别人（或更新版本）导出的配置包、以及用户手工改过的文件。
 *
 * - 缺字段 → 用默认值；
 * - 越界值 → clamp（缩放、不透明度、圆角、动画时长）；
 * - **不认识的组件类型 → 跳过那一个组件**，而不是整份布局读失败 ——
 *   新版加了"图片组件"，旧版读到时应该少一个组件，而不是丢掉整个布局；
 * - 数字被写成字符串之类的脏数据 → 用 `optXxx` 兜住，不抛异常。
 *
 * 这样"打开一个新版配置包"最多是少几个组件，而不是白屏。
 */
object CustomLayoutCodec {

    private const val TAG = "CustomKey"

    /**
     * 这一段自己的结构版本。
     *
     * 与配置的 [JsonConfigCodec] 的 schemaVersion **分开**：
     * 布局结构演进（例如组件类型变多）不应该让整份配置的版本号跟着跳，
     * 否则老版本应用看到版本号变了会直接把配置判成"来自新版"。
     */
    private const val LAYOUT_VERSION = 1

    /** 组件坐标的合法范围：防止手工改坏的数据把窗口撑成几万像素 */
    private const val COORD_MIN = -10_000f
    private const val COORD_MAX = 10_000f
    private const val SIZE_MIN = 1f
    private const val SIZE_MAX = 10_000f

    /*
     * ============================================================
     * 写
     * ============================================================
     */

    fun encode(settings: CustomLayoutSettings): JSONObject = JSONObject().apply {
        put("version", LAYOUT_VERSION)
        /*
         * ⚠️ 曾经的 `snapEnabled` / `snapGapDp` 已经删掉（吸附功能一并去掉了）。
         *
         * 老配置里可能有这两个字段，读取时**直接忽略** ——
         * 编解码本来就是"宽容读"，多出来的键不会造成任何问题，
         * 所以不需要为删除写迁移代码。
         */
        put(
            "components",
            JSONArray().apply {
                settings.components.forEach { put(encodeComponent(it)) }
            },
        )

        /*
         * ⚠️⚠️ **触摸区域必须写**（用户明确要求）
         *
         * 用户的原话:
         *
         * > 4 解决**配置持久化**就行，要能保证下次进触摸区域编辑**依然能看到
         * > 上次新建与绑定**的触摸区域，且要做好存储，**配置导入导出也要处理好**
         *
         * ⚠️ 与旧模型最大的不同:区域**不挂在任何组件上** ——
         * 所以它必须在这里有自己的一段。旧模型下"组件自己带区域"，
         * 一旦组件的那个字段没被写进去，区域就**静默消失**了
         * （那正是用户报的"只有移动摇杆的区域转过来了"的根因）。
         *
         * ⚠️ 空列表**照写**（`[]`）—— 与 `components` 同一个约定:
         * 显式写出来让手工看 JSON 的人一眼明白。
         */
        put(
            "touchRegions",
            JSONArray().apply {
                settings.touchRegions.forEach { put(encodeTouchRegion(it)) }
            },
        )
    }

    /**
     * 一块自定义触摸区域。
     *
     * ⚠️ 四个字段**一个都不能少**:
     *
     * | 少了 | 后果 |
     * |---|---|
     * | `id` | 删除/绑定时定位不到它（下次进来就是一块"野"区域） |
     * | `kind` | ⚠️ 轮盘区域退化成按键区域 —— 绑按键时不再问方向，摇杆也推不动 |
     * | `region` | 回到屏幕正中（**用户对着游戏拖了半天，白拖**） |
     * | `bindings` | 全部解绑 —— 界面显示"未绑定"，真机按下去毫无反应 |
     */
    private fun encodeTouchRegion(item: CustomTouchRegion): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("kind", item.kind.id)
        put(
            "region",
            JSONObject().apply {
                put("centerX", item.region.centerX.toDouble())
                put("centerY", item.region.centerY.toDouble())
                put("size", item.region.size.toDouble())
            },
        )
        put(
            "bindings",
            JSONArray().apply {
                item.bindings.forEach { binding ->
                    put(
                        JSONObject().apply {
                            put("componentId", binding.componentId)
                            /*
                             * ⚠️ `direction` **只在非空时写** —— 写 `null` 的话
                             * 读回来要么是字符串 "null"、要么还要额外判空，
                             * 而"没有这个键"在 [TouchDirection.fromId] 里
                             * 天然就是 `null`（那是它的约定）。
                             */
                            binding.direction?.let { put("direction", it.id) }
                        },
                    )
                }
            },
        )
    }

    private fun encodeComponent(component: CustomComponent): JSONObject = JSONObject().apply {
        put("type", typeIdOf(component))
        put("id", component.id)
        /*
         * ⚠️ **只在隐藏时才写**（2026-12-13 图层功能）：
         * 默认可见，写一堆 `"hidden": false` 只会让配置文件变长。
         * 解码时缺省就是 false，所以老配置读进来全是可见的 —— **不需要迁移**。
         */
        if (component.hidden) put("hidden", true)
        put("x", component.x.toDouble())
        put("y", component.y.toDouble())
        put("width", component.width.toDouble())
        put("height", component.height.toDouble())

        /*
         * ⚠️ `style`（[ComponentStyle]）**只有**有文字的组件才有；
         * 摇杆用的是 `joystick`（[JoystickStyle]），两者字段几乎不重叠。
         *
         * 所以这里分两条路写，而不是"所有组件都写 style" ——
         * 后者会给摇杆写进去一份**永远不会被读**的垃圾数据，
         * 手工看 JSON 的人会以为它生效。
         */
        when (component) {
            is KeyComponent -> {
                put("style", encodeStyle(component.style))
                put("label", component.label)
                put(
                    "inputKeyCodes",
                    JSONArray().apply { KeyCodeJson.putList(this, component.inputKeyCodes) },
                )
                if (component.inputCombos.isNotEmpty()) {
                    put(
                        "inputCombos",
                        JSONArray().apply { KeyCodeJson.putCombos(this, component.inputCombos) },
                    )
                }
                put("textScalePercent", component.textScalePercent)
                // CPS 那一行的额外缩放（模式 3 的第二行比主文字小）
                put("cpsTextScalePercent", component.cpsTextScalePercent)
                put("textOffsetX", component.textOffsetX.toDouble())
                put("textOffsetY", component.textOffsetY.toDouble())
                put("animationMode", component.animationMode.id)
                put("animationDurationSec", component.animationDurationSec.toDouble())
            }

            is TextComponent -> {
                put("style", encodeStyle(component.style))
                put("text", component.text)
                /*
                 * ⚠️ 这个字段**只在文字里含占位符时才有意义**，但仍然照实写。
                 *
                 * 不按"当前文字里有没有占位符"决定写不写：用户可能先把
                 * `(cps)` 删掉、过一会儿又加回来，中途保存一次的话
                 * 选择就被抹掉了。写全比写"当前有用的部分"更不容易丢信息。
                 *
                 * ⚠️ 两组字段都写：`cpsKeyCodesPerPlaceholder` 是新的
                 * （每个占位符一组），`cpsKeyCodes` 是旧的（扁平）。
                 * 写旧的只有一个原因 —— **让新导出的包能被老版本读**，
                 * 老版本认那个字段。读取时以新的为准（见 decodeTextComponent）。
                 */
                put(
                    "cpsKeyCodes",
                    JSONArray().apply { KeyCodeJson.putList(this, component.cpsKeyCodes) },
                )
                put(
                    "cpsKeyCodesPerPlaceholder",
                    JSONArray().apply {
                        component.cpsKeyCodesPerPlaceholder.forEach { group ->
                            put(JSONArray().apply { KeyCodeJson.putList(this, group) })
                        }
                    },
                )
                put("textScalePercent", component.textScalePercent)
                put("textOffsetX", component.textOffsetX.toDouble())
                put("textOffsetY", component.textOffsetY.toDouble())
            }

            is JoystickComponent -> {
                /*
                 * ⚠️ **必须写成是哪一种摇杆** —— 三种摇杆共用 [JoystickComponent]
                 * 这一个类（键鼠摇杆除外，它们的 `source` 不同）。
                 *
                 * ⚠️ 不写的话读回来**全变成手柄摇杆**（[JoystickSource] 的默认值），
                 * 表现是"加了摇杆-键盘，重启后它开始跟手柄动"。
                 */
                put("joystickSource", component.source.id)

                /*
                 * 监听哪一边；用 `StickSide.id` 而不是枚举名 —— 改枚举名不该弄坏配置。
                 *
                 * ⚠️ 键盘/鼠标摇杆没有左右之分，但**照样写** ——
                 * 省掉它会让"手柄摇杆 → 键盘摇杆 → 又切回手柄"时
                 * 原来选的右摇杆丢掉。一个字段几个字节，不值得省。
                 */
                put("stickSide", component.side.id)
                put("joystick", JsonConfigCodec.encodeJoystick(component.joystick))
                /*
                 * ⚠️⚠️ **四个方向各自的一组键必须写** —— 嵌套数组，
                 * 与文本组件的 `cpsKeyCodesPerPlaceholder` 同一个形状。
                 *
                 * ⚠️ 我漏过一次（只补了编码漏了解码），也漏过"形状"
                 * （内部一个键、外部让用户多选）。编解码**成对**检查，
                 * 形状与选择器**一致** —— 这两条都是踩出来的。
                 *
                 * ⚠️ 三种摇杆**都写**（虽然只有键盘用得到）——
                 * 与 `stickSide` 同理:切过去又切回来时键位还在。
                 */
                put(
                    "inputKeyCodes",
                    JSONArray().apply {
                        component.inputKeyCodes.forEach { group ->
                            put(JSONArray().apply { KeyCodeJson.putList(this, group) })
                        }
                    },
                )
                put("keyboardFeel", encodeKeyboardFeel(component.keyboardFeel))
                put("mouseFeel", encodeMouseFeel(component.mouseFeel))
                put("touchFeel", encodeTouchFeel(component.touchFeel))
            }

            is MediaComponent -> {
                /*
                 * ⚠️ 三种媒体组件共用 [MediaComponent]，**必须写 kind** ——
                 * 与摇杆的 `joystickSource` 同一个道理:不写的话读回来全变成
                 * 图片（[MediaKind] 的默认值），用户会看到"我加的视频变成了图片"。
                 */
                put("mediaKind", component.kind.id)
                /* ⚠️ 只存资源 id，不存路径 —— 路径随机器变，存了就导不出去 */
                put("assetId", component.assetId)
                put("fit", component.fit.id)
                put("opacityPercent", component.opacityPercent)
                put("cornerRadiusPercent", component.cornerRadiusPercent)
                /*
                 * 染色与描边:**只有图片才写**（用户要求:动图/视频的配置里
                 * 不要出现这些字段）。
                 *
                 * ⚠️ 编码侧不写、解码侧又有默认值 —— 两边合起来的效果就是
                 * "非图片组件永远不携带这几个字段"，导出的 JSON 干净、也不会
                 * 给人"视频居然能描边"的错觉。
                 */
                if (component.kind == MediaKind.IMAGE) {
                    put("tintColor", component.tintColor)
                    put("tintPercent", component.tintPercent)
                    put("outlineWidthPercent", component.outlineWidthPercent)
                    put("outlineColor", component.outlineColor)
                }
                /* 静音只对视频有意义，但照样写（与 stickSide 同理:切来切去不丢） */
            }
        }
    }

    /**
     * 「摇杆-触屏」的手感。
     *
     * ⚠️ **五项都要写** —— 与 [encodeKeyboardFeel] 同一个道理:
     * 少写哪个，用户在那儿的改动就"重启后自己变回去"。
     *
     * ⚠️⚠️ `mode` 尤其**不能漏** —— 它是"常规 / 平滑"那个分段按钮，
     * 漏了的话用户切到「常规」、重启后又变回「平滑」，
     * 而那正好是他当初抱怨"一卡一卡"时想去调的东西。
     */
    private fun encodeTouchFeel(feel: TouchStickFeel): JSONObject = JSONObject().apply {
        put("mode", feel.mode.id)
        put("deadZone", feel.deadZone.toDouble())
        put("sensitivity", feel.sensitivity.toDouble())
        put("smoothingMs", feel.smoothingMs.toDouble())
        put("durationMs", feel.durationMs.toDouble())
    }

    /**
     * 读「摇杆-触屏」的手感。
     *
     * ⚠️ 与手柄/键盘那两种一样:字段缺失时**回退到默认值**，
     * 而不是把 0 当成用户的选择（0 的死区、灵敏度、平滑时间都有意义）。
     *
     * ⚠️ **老配置**（那时候还没有 `mode` / `durationMs`）：
     * `mode` 回退到默认的 [JoystickFollowMode.SMOOTH] ——
     * 那正是它们升级前的行为（只有弹簧），所以**表现完全不变**。
     */
    private fun decodeTouchFeel(obj: JSONObject?, fallback: TouchStickFeel): TouchStickFeel {
        if (obj == null) return fallback
        return TouchFeelSpec.clamp(
            TouchStickFeel(
                mode = JoystickFollowMode.fromId(obj.optString("mode", null)),
                deadZone = obj.optDouble("deadZone", fallback.deadZone.toDouble()).toFloat(),
                sensitivity = obj.optDouble("sensitivity", fallback.sensitivity.toDouble())
                    .toFloat(),
                smoothingMs = obj.optDouble("smoothingMs", fallback.smoothingMs.toDouble())
                    .toFloat(),
                durationMs = obj.optDouble("durationMs", fallback.durationMs.toDouble())
                    .toFloat(),
            ),
        )
    }

    /**
     * 「摇杆-键盘」的手感。
     *
     * ⚠️ 四个字段**一个都不能漏** —— 少了哪个，用户在那儿的改动就
     * "重启后自己变回去"。
     *
     * ⚠️⚠️ 我第一版就漏了 `mode` 与 `durationMs`（后加的两个字段）:
     * 编译正常、界面上也看不出问题，**只有重启才会发现"常规/平滑"变了**。
     * 这种"写得出来、存不进去"的漏字段是本项目反复吃过的亏 ——
     * 所以这里刻意把四个 `put` 排在一起，加字段时一眼能看出缺哪个。
     */
    private fun encodeKeyboardFeel(feel: KeyboardJoystickFeel): JSONObject = JSONObject().apply {
        put("threshold", feel.threshold.toDouble())
        put("mode", feel.mode.id)
        put("smoothingMs", feel.smoothingMs.toDouble())
        put("durationMs", feel.durationMs.toDouble())
    }

    /**
     * 「摇杆-鼠标」的手感 —— 见 [encodeKeyboardFeel] 的说明。
     *
     * ⚠️ 只有两项。原来还有 `recenterDelayMs` / `recenterMs`（自动回中），
     * 那个功能已经删除 —— 老配置里多出来的这两个字段**会被忽略**
     * （解码只读它认识的键），所以不需要迁移。
     */
    private fun encodeMouseFeel(feel: MouseJoystickFeel): JSONObject = JSONObject().apply {
        put("sensitivity", feel.sensitivity.toDouble())
        put("smoothingMs", feel.smoothingMs.toDouble())
    }

    /**
     * 读「摇杆-键盘」的手感。
     *
     * ⚠️ **每一项都夹进合法范围** —— 手改过的 JSON 或来自更新版本的配置里
     * 可能是任意值，而那些值会一路进到弹簧公式里（`smoothingMs = 0` 会除零、
     * 负值会让弹簧反向）。与 [JsonConfigCodec.decodeJoystick] 的取舍一致。
     */
    private fun decodeKeyboardFeel(json: JSONObject?): KeyboardJoystickFeel {
        val d = KeyboardJoystickFeel()
        if (json == null) return d
        return KeyboardJoystickFeel(
            threshold = json.optDouble("threshold", d.threshold.toDouble())
                .toFloat().coerceIn(JOYSTICK_THRESHOLD_MIN, 1f),
            /*
             * ⚠️ 用 `fromId` 而不是 `valueOf`:手改过的 JSON 里可能是空串，
             * `valueOf` 会抛异常、整份配置都读不出来。
             * 认不出来时回退到**常规**（新默认）。
             */
            mode = JoystickFollowMode.fromId(json.optString("mode")),
            smoothingMs = json.optDouble("smoothingMs", d.smoothingMs.toDouble())
                .toFloat().coerceIn(0f, JOYSTICK_SMOOTHING_MAX_MS),
            durationMs = json.optDouble("durationMs", d.durationMs.toDouble())
                .toFloat()
                .coerceIn(JOYSTICK_FOLLOW_DURATION_MIN, JOYSTICK_FOLLOW_DURATION_MAX),
        )
    }

    /**
     * 读「摇杆-鼠标」的手感 —— 夹取的理由见 [decodeKeyboardFeel]。
     *
     * ⚠️ 老配置里可能还带着 `recenterDelayMs` / `recenterMs`（已删除的功能），
     * 这里**不读它们**就够了 —— 多余字段不会让解析失败，
     * 也不需要写迁移代码。
     */
    private fun decodeMouseFeel(json: JSONObject?): MouseJoystickFeel {
        val d = MouseJoystickFeel()
        if (json == null) return d
        return MouseJoystickFeel(
            sensitivity = json.optDouble("sensitivity", d.sensitivity.toDouble())
                .toFloat().coerceIn(JOYSTICK_SENSITIVITY_MIN, JOYSTICK_SENSITIVITY_MAX),
            smoothingMs = json.optDouble("smoothingMs", d.smoothingMs.toDouble())
                .toFloat().coerceIn(0f, JOYSTICK_SMOOTHING_MAX_MS),
        )
    }

    /*
     * ⚠️ 键鼠摇杆手感的取值上下限**不在本文件** —— 它们是
     * [com.something.sthkey.domain.custom] 里的 `JOYSTICK_*` 常量。
     *
     * 理由:依赖方向是 `data → domain`。把真源放在这边的话
     * `domain` 就得反过来引用 `data`（而实测本项目 `domain` 层
     * 一个 `import ...data...` 都没有，那是有意的）。
     */

    /**
     * 组件的类型 id。
     *
     * ⚠️ 早期这里是 `if (component is KeyComponent) KEY else TEXT` —— 只有两种
     * 类型时能跑，加第三种就会把所有摇杆**当成文本**写出去。所以改成穷尽 `when`，
     * 以后再加类型时编译器会直接报错。
     */
    private fun typeIdOf(component: CustomComponent): String = when (component) {
        is KeyComponent -> ComponentType.KEY.id
        is TextComponent -> ComponentType.TEXT.id
        /*
         * ⚠️ 三种摇杆**必须分开写** —— 它们共用 [JoystickComponent] 这个类，
         * 只靠 `is` 判断的话三个都会写成 `joystick`，读回来全变手柄摇杆
         * （[JoystickComponent.source] 的默认值）。
         *
         * ⚠️ 用 `source` 反查而不是写死三个字符串:枚举里新增一种时
         * **这里自动跟上**，而写死的话会静默把新类型存成手柄摇杆。
         */
        is JoystickComponent -> ComponentType.of(component.source).id
        /* ⚠️ 媒体组件按 kind 反查，别写死三个字符串 */
        is MediaComponent -> when (component.kind) {
            MediaKind.IMAGE -> ComponentType.IMAGE.id
            MediaKind.GIF -> ComponentType.GIF.id
            MediaKind.VIDEO -> ComponentType.VIDEO.id
        }
    }

    /*
     * ⚠️ **"输入源 ↔ 组件类型"的映射不在本文件**，它是
     * [ComponentType.of] / [ComponentType.joystickSource]（`domain` 层）。
     *
     * 理由有两个:
     *
     * 1. **依赖方向**是 `data → domain`，反过来会让领域层被存档格式绑住
     *    （实测 `domain` 层一个 `import ...data...` 都没有，那是有意的）；
     * 2. `domain` 的 `ComponentFactory.typeOf` **也要用它**（生成 id 前缀）——
     *    ⚠️ 我第一版就是两处各写了一份，而 `typeOf` 那份漏了分叉、
     *    把所有摇杆都当成手柄摇杆。**两份映射必然漂开。**
     */

    private fun encodeStyle(style: ComponentStyle): JSONObject = JSONObject().apply {
        put("fillUp", style.fillUp)
        put("fillDown", style.fillDown)
        put("textUp", style.textUp)
        put("textDown", style.textDown)
        put("fillOpacityUp", style.fillOpacityUp)
        put("fillOpacityDown", style.fillOpacityDown)
        put("textOpacityUp", style.textOpacityUp)
        put("textOpacityDown", style.textOpacityDown)
        put("outlineEnabled", style.outlineEnabled)
        put("outlineWidth", style.outlineWidth.toDouble())
        // 描边与阴影都按状态存一份颜色与不透明度（老版本只有一个 outlineColor）
        put("outlineUp", style.outlineUp)
        put("outlineDown", style.outlineDown)
        put("outlineOpacityUp", style.outlineOpacityUp)
        put("outlineOpacityDown", style.outlineOpacityDown)
        // 文字描边（2026-12-12）：与键帽描边并列的独立字段
        put("textOutlineEnabled", style.textOutlineEnabled)
        put("textOutlineWidth", style.textOutlineWidth.toDouble())
        put("textOutlineUp", style.textOutlineUp)
        put("textOutlineDown", style.textOutlineDown)
        put("textOutlineOpacityUp", style.textOutlineOpacityUp)
        put("textOutlineOpacityDown", style.textOutlineOpacityDown)
        put("shadowEnabled", style.shadowEnabled)
        put("shadowMode", style.shadowMode.id)
        put("shadowSize", style.shadowSize.toDouble())
        put("shadowUp", style.shadowUp)
        put("shadowDown", style.shadowDown)
        put("shadowOpacityUp", style.shadowOpacityUp)
        put("shadowOpacityDown", style.shadowOpacityDown)
        put("cornerRadiusEnabled", style.cornerRadiusEnabled)
        put("cornerRadiusPercent", style.cornerRadiusPercent.toDouble())
        put("fontId", style.fontId)
        put("bitmapFontId", style.bitmapFontId)
        // 字间距 / 行间距（相对字号的百分比，0 = 不动）
        put("letterSpacing", style.letterSpacing.toDouble())
        put("lineSpacing", style.lineSpacing.toDouble())
    }

    /*
     * ============================================================
     * 读
     * ============================================================
     */

    /**
     * 解析自定义布局。
     *
     * @return 解析结果；**没有任何可用组件时返回默认布局** ——
     *   空布局会让悬浮窗显示成一片空白，用户会以为配置坏了。
     *   用户真的删光组件时，保存流程写入的是"空列表"，
     *   这里刻意区分不开 —— 相比"打开就白屏"，回到默认布局是更好的失败方式。
     */
    fun decode(json: JSONObject?): CustomLayoutSettings {
        val defaults = CustomLayoutSettings()
        if (json == null) return defaults

        val components = decodeComponents(json.optJSONArray("components"))
            .ifEmpty { return defaults }

        /*
         * ⚠️ 触摸区域（见 [encode] 里那段说明）。
         *
         * ⚠️ 老配置**没有这个键** → 空列表 —— 那正是要的:
         * 老配置本来就没有触摸区域，读成空的话它"照旧只靠键码"，
         * **不会**凭空多出一块区域、也**不会**白起触摸采集
         * （见 `usesTouchCapture`）。
         */
        val touchRegions = decodeTouchRegions(json.optJSONArray("touchRegions"))

        return CustomLayoutSettings(components = components, touchRegions = touchRegions)
    }

    /**
     * 读**自定义触摸区域**。
     *
     * ⚠️ 与[组件][decodeComponents]同一个宽容策略:
     *
     * | 坏在哪 | 怎么处理 |
     * |---|---|
     * | 整条不是对象 | 跳过这一条 |
     * | 没有区域（或坐标不是数） | ⚠️ **跳过** —— 一块坐标是 NaN 的区域会让命中测试永远失败，而且**看不出来** |
     * | 没有 `id` | ⚠️ **跳过** —— 没有 id 就删不掉也绑不了，是一块"野"区域 |
     * | `kind` 不认识 | 回退到**按键区域**（最保守的那种） |
     * | 某条绑定没有 `componentId` | 只丢**那一条**绑定，区域本身照常读 |
     *
     * ⚠️ 最后一条很重要:一个组件可能在导出之后被删掉了，
     * 于是那条绑定指向一个**不存在的组件** —— 那种绑定留着也只是
     * 占一行"已绑 xxx"却什么都不做。它在**渲染时**也不产生影响
     * （查不到组件就没人亮），所以这里不做"清理孤儿绑定"的额外动作，
     * 那是另一件事。
     */
    private fun decodeTouchRegions(array: JSONArray?): List<CustomTouchRegion> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue

                val id = item.optString("id").takeIf { it.isNotBlank() }
                if (id == null) {
                    AppLog.w(TAG, "跳过没有 id 的触摸区域（第 ${index + 1} 条）")
                    continue
                }

                val regionObject = item.optJSONObject("region")
                if (regionObject == null || !regionObject.has("centerX") ||
                    !regionObject.has("centerY")
                ) {
                    AppLog.w(TAG, "跳过没有区域的触摸区域：$id")
                    continue
                }

                add(
                    CustomTouchRegion(
                        id = id,
                        kind = CustomTouchRegion.Kind.fromId(item.optString("kind", null)),
                        region = TouchRegionSpec.clamp(
                            TouchRegion(
                                centerX = regionObject.optDouble(
                                    "centerX",
                                    TouchRegionSpec.SIZE_DEFAULT.toDouble(),
                                ).toFloat(),
                                centerY = regionObject.optDouble(
                                    "centerY",
                                    TouchRegionSpec.SIZE_DEFAULT.toDouble(),
                                ).toFloat(),
                                size = regionObject.optDouble(
                                    "size",
                                    TouchRegionSpec.SIZE_DEFAULT.toDouble(),
                                ).toFloat(),
                            ),
                        ),
                        bindings = decodeTouchRegionBindings(item.optJSONArray("bindings")),
                    ),
                )
            }
        }
    }

    /** 读**区域上的绑定**（多选）；坏条目逐条丢，不影响区域本身 */
    private fun decodeTouchRegionBindings(
        array: JSONArray?,
    ): List<CustomTouchRegionBinding> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val componentId = item.optString("componentId").takeIf { it.isNotBlank() }
                if (componentId == null) continue

                add(
                    CustomTouchRegionBinding(
                        componentId = componentId,
                        /*
                         * ⚠️ 不认识的方向 → `null`（= 按到就算）——
                         * 比"猜一个方向"安全得多:猜错的话组件会
                         * **只在某个方向上**亮，而用户完全看不出为什么。
                         */
                        direction = TouchDirection.fromId(item.optString("direction", null)),
                    ),
                )
            }
        }
    }

    private fun decodeComponents(array: JSONArray?): List<CustomComponent> {
        if (array == null) return emptyList()

        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val type = ComponentType.fromId(item.optString("type"))
                if (type == null) {
                    // 多半来自更新版本：只丢这一个组件，其余照常读
                    AppLog.w(TAG, "跳过不认识的组件类型：${item.optString("type")}")
                    continue
                }

                val id = item.optString("id").ifBlank { "component_$index" }
                val geometry = Geometry(
                    x = number(item, "x", 0f),
                    y = number(item, "y", 0f),
                    width = number(item, "width", 80f).coerceIn(SIZE_MIN, SIZE_MAX),
                    height = number(item, "height", 80f).coerceIn(SIZE_MIN, SIZE_MAX),
                )
                val style = decodeStyle(item.optJSONObject("style"))

                when (type) {
                    ComponentType.KEY -> {
                        /*
                         * ⚠️ 老配置迁移：摇杆方向**不能**放在组合键里。
                         *
                         * 2.8.6 前后"组合键绑定"改造时，按键组件可能把用户选的
                         * 摇杆方向存进了 `inputCombos` —— 组合的语义是"同时按下"，
                         * 而方向码一个时刻只会有一个，于是永远不触发
                         * （用户报的"八方向绑了没效果"）。
                         *
                         * 读的时候把方向码从组合里拆回单键列表，用户不用重新绑。
                         */
                        val rawSingles = decodeKeyCodes(item.optJSONArray("inputKeyCodes"))
                        val rawCombos = KeyCodeJson.readCombos(item.optJSONArray("inputCombos"))
                        val directionCodes = rawCombos
                            .flatten()
                            .filter { KeyCodes.isStickDirection(it) }
                        val combos = rawCombos
                            .map { combo -> combo.filterNot { KeyCodes.isStickDirection(it) } }
                            .filter { it.isNotEmpty() }

                        add(
                            KeyComponent(
                                hidden = item.optBoolean("hidden", false),
                                id = id,
                                x = geometry.x,
                                y = geometry.y,
                                width = geometry.width,
                                height = geometry.height,
                                style = style,
                                label = item.optString("label", "Q").ifBlank { "Q" },
                                inputKeyCodes = (rawSingles + directionCodes).distinct(),
                                inputCombos = combos,
                                textScalePercent = item.optInt("textScalePercent", 100)
                                    .coerceIn(CustomLayout.TEXT_SCALE_MIN, CustomLayout.TEXT_SCALE_MAX),
                                // CPS 行缩放是本版新增的；老组件没有这个字段 → 默认 100（一样大）
                                cpsTextScalePercent = item.optInt("cpsTextScalePercent", 100)
                                    .coerceIn(CustomLayout.CPS_LINE_SCALE_MIN, CustomLayout.CPS_LINE_SCALE_MAX),
                                textOffsetX = number(item, "textOffsetX", 0f),
                                textOffsetY = number(item, "textOffsetY", 0f),
                                animationMode = AnimationMode.fromId(item.optString("animationMode")),
                                animationDurationSec = number(item, "animationDurationSec", 0.1f)
                                    .coerceIn(ANIMATION_DURATION_MIN, ANIMATION_DURATION_MAX),
                            ),
                        )
                    }

                    ComponentType.TEXT -> {
                        /*
                         * 先把老的扁平字段解析出来（里面还含更早几种格式的迁移），
                         * 它既是旧字段的值，也是新字段缺失时的回退。
                         */
                        val legacyCpsKeyCodes = decodeCpsKeyCodes(item)
                        add(
                            TextComponent(
                                hidden = item.optBoolean("hidden", false),
                                id = id,
                                x = geometry.x,
                                y = geometry.y,
                                width = geometry.width,
                                height = geometry.height,
                                style = style,
                                text = item.optString("text", "CPS: (cps)"),
                                cpsKeyCodesPerPlaceholder = decodeCpsKeyCodesPerPlaceholder(
                                    item = item,
                                    legacy = legacyCpsKeyCodes,
                                ),
                                cpsKeyCodes = legacyCpsKeyCodes,
                                textScalePercent = item.optInt("textScalePercent", 100)
                                    .coerceIn(CustomLayout.TEXT_SCALE_MIN, CustomLayout.TEXT_SCALE_MAX),
                                textOffsetX = number(item, "textOffsetX", 0f),
                                textOffsetY = number(item, "textOffsetY", 0f),
                            ),
                        )
                    }

                    /*
                     * ⚠️ 三个摇杆类型**共用一个分支** —— 它们只差 `source`，
                     * 而 `source` 已经由"存的是哪个 type"确定了。
                     *
                     * ⚠️ 写三份的话，以后改一处（比如给手感加字段）
                     * 必然漏掉另外两处 —— 那正是本项目反复吃过的亏。
                     */
                    ComponentType.JOYSTICK,
                    ComponentType.JOYSTICK_KEYBOARD,
                    ComponentType.JOYSTICK_MOUSE,
                    ComponentType.JOYSTICK_TOUCH,
                    -> add(
                        JoystickComponent(
                            hidden = item.optBoolean("hidden", false),
                            id = id,
                            x = geometry.x,
                            y = geometry.y,
                            width = geometry.width,
                            height = geometry.height,
                            /*
                             * ⚠️ `source` **从 `type` 反推**，不读 JSON 里那个
                             * `joystickSource` 字段 —— 两者不一致时（手改过的 JSON）
                             * 以**类型**为准:类型决定界面上显示成哪一种，
                             * 也决定它出现在哪个分组里。
                             *
                             * ⚠️ JSON 里那个字段照样写（见 encode），
                             * 但它只是给人看的冗余信息，不是真源。
                             */
                            source = ComponentType.joystickSource(type),
                            /*
                             * ⚠️ 用 `StickSide.fromId` 而不是 `valueOf`:
                             * 手改过的 JSON 里可能是空串或别的写法，
                             * `valueOf` 会**抛异常**，整份配置都读不出来。
                             * 认不出来时回退到左摇杆。
                             */
                            side = StickSide.fromId(item.optString("stickSide")),
                            /*
                             * 整段摇杆外观复用 JsonConfigCodec 的那一对函数 ——
                             * 摇杆的字段有二十来个（含描边、内圆、手感），
                             * 在这里再写一份迟早会与原样式漂移
                             * （改了一边忘了另一边，两处摇杆长得不一样）。
                             */
                            joystick = JsonConfigCodec.decodeJoystick(
                                item.optJSONObject("joystick"),
                            ),
                            /*
                             * ⚠️⚠️ 四个方向的键位**必须读**，形状是嵌套数组
                             * （每一向一组键）—— 与编码端、与选择器三者一致。
                             *
                             * ⚠️ 这个字段我漏过**两次**:
                             * 1. 只补了编码端、漏了解码端（存了读不回来）；
                             * 2. 内部一个键、外部用多选（选了只存第一个）。
                             *
                             * ⚠️ 教训:**编解码成对检查、形状与 UI 一致。**
                             *
                             * ⚠️ 兼容旧的扁平格式（`[30,31,32,33]`）——
                             * 那种是"每一向一个键"，包成单元素组即可。
                             * 判断方法:数组的**第一项是数字还是数组**。
                             *
                             * ⚠️ 不能用 `decodeKeyCodes` 直接兜底:它对缺失
                             * 返回 `emptyList()`（那是**按键组件**"没绑就不亮"的
                             * 语义）。而摇杆全空的话四个方向都不触发，
                             * 比"回退默认"更糟。
                             */
                            inputKeyCodes = decodeJoystickKeys(
                                item.optJSONArray("inputKeyCodes"),
                            ),
                            keyboardFeel = decodeKeyboardFeel(
                                item.optJSONObject("keyboardFeel"),
                            ),
                            mouseFeel = decodeMouseFeel(item.optJSONObject("mouseFeel")),
                            /* ⚠️ 触屏摇杆的手感 —— 老配置没有这个字段 → 默认值 */
                            touchFeel = decodeTouchFeel(
                                item.optJSONObject("touchFeel"),
                                TouchStickFeel(),
                            ),
                        ),
                    )

                    /*
                     * ⚠️ 三种媒体类型共用这一个分支，`kind` **从 `type` 反推** ——
                     * 与摇杆的 `source` 完全相同:**类型是真源**，JSON 里的
                     * `mediaKind` 只是给人看的冗余字段。
                     */
                    ComponentType.IMAGE,
                    ComponentType.GIF,
                    ComponentType.VIDEO,
                    -> add(
                        MediaComponent(
                            id = id,
                                hidden = item.optBoolean("hidden", false),
                            x = geometry.x,
                            y = geometry.y,
                            width = geometry.width,
                            height = geometry.height,
                            kind = when (type) {
                                ComponentType.IMAGE -> MediaKind.IMAGE
                                ComponentType.GIF -> MediaKind.GIF
                                else -> MediaKind.VIDEO
                            },
                            assetId = item.optString("assetId"),
                            /* ⚠️ 用 fromId:手改过的 JSON 可能是空串，valueOf 会抛 */
                            fit = MediaFit.fromId(item.optString("fit")) ?: MediaFit.COVER,
                            opacityPercent = item.optInt("opacityPercent", 100).coerceIn(0, 100),
                            cornerRadiusPercent = item.optInt("cornerRadiusPercent", 0)
                            .coerceIn(0, 50),
                            /* 老配置没有这几个字段 → 默认不染色、不描边 */
                            tintColor = item.optLong("tintColor", 0xFFFFFF) and 0xFFFFFF,
                            tintPercent = item.optInt("tintPercent", 0).coerceIn(0, 100),
                            outlineWidthPercent = item.optInt("outlineWidthPercent", 0).coerceIn(0, 50),
                            outlineColor = item.optLong("outlineColor", 0x000000) and 0xFFFFFF,
                        ),
                    )
                }
            }
        }
    }

    /** 组件的位置与尺寸，读的时候统一 clamp */
    private data class Geometry(val x: Float, val y: Float, val width: Float, val height: Float)

    /**
     * 读一个数字字段。
     *
     * 用 `optDouble` 而不是 `getDouble`：脏数据（字符串、null）会走默认值而不是抛异常，
     * 一份手改坏的配置只该少几个属性，不该整份读不出来。
     */
    private fun number(json: JSONObject, key: String, fallback: Float): Float =
        json.optDouble(key, fallback.toDouble()).toFloat().coerceIn(COORD_MIN, COORD_MAX)

    /**
     * 读「摇杆-键盘」的**四个方向键位**（每一向一组键）。
     *
     * ============================================================
     * ⚠️ 这个字段我漏过两次，所以这里把两种历史格式都认下来
     * ============================================================
     * | 格式 | 来自 | 处理 |
     * |---|---|---|
     * | `[[87],[65],[83],[68]]` | 当前（每一向一组键） | 直接用 |
     * | `[87,65,83,68]` | 我上一版（每一向一个键） | **包成单元素组** |
     * | 缺失 / 空 | 老配置 | 回退 [DEFAULT_KEYBOARD_JOYSTICK_KEYS] |
     *
     * ⚠️ 判断方法是"第一项是数字还是数组" —— `JSONArray.optJSONArray(0)`
     * 对数字返回 `null`，对数组返回那个数组。不需要额外版本号。
     *
     * ⚠️ 外层项数不足四时**不补齐** —— 缺的那一向就是"没绑键"
     * （那一向不触发），与按键组件"没绑定就不亮"同一个取舍。
     * 补了反而看不出配置是坏的。
     */
    private fun decodeJoystickKeys(array: JSONArray?): List<List<Int>> {
        if (array == null || array.length() == 0) return DEFAULT_KEYBOARD_JOYSTICK_KEYS

        /* ⚠️ 扁平老格式:每一项都是数字/字符串 */
        if (array.optJSONArray(0) == null) {
            val flat = decodeKeyCodes(array).filterNot { KeyCodes.isStickDirection(it) }
            return if (flat.isEmpty()) {
                DEFAULT_KEYBOARD_JOYSTICK_KEYS
            } else {
                /* 每一向一个键 → 包成单元素组，保持"上/左/下/右"的顺序 */
                flat.map { listOf(it) }
            }
        }

        /* ⚠️ 当前格式:每一项是一个数组（某一向绑的所有键） */
        return buildList {
            for (index in 0 until array.length()) {
                /*
                 * ⚠️ 空的**内层**要保留（"这一向不绑键"是有意义的选择），
                 * 跳过它会让后面几向整体前移、上下左右全乱 ——
                 * 与 `decodeCpsKeyCodesPerPlaceholder` 同一个坑。
                 *
                 * ⚠️ **摇杆方向码要过滤掉**：摇杆组件的四向绑定是"键盘摇杆
                 * 读哪几个键"，把八段式方向绑进去没有语义（等于拿摇杆推摇杆）。
                 * 界面本来就不提供，这里再兜一层，防手改 JSON。
                 */
                add(
                    decodeKeyCodes(array.optJSONArray(index))
                        .filterNot { KeyCodes.isStickDirection(it) },
                )
            }
        }
    }

    /**
     * 读一组键码。
     *
     * ⚠️ 数字（老配置）和明文 ID（新配置）都收 —— 见 [KeyCodeJson]。
     * 写出去只会是明文 ID。
     */
    private fun decodeKeyCodes(array: JSONArray?): List<Int> = KeyCodeJson.readList(array)

    /**
     * 读文本组件"CPS 统计哪些键"。
     *
     * 四种输入要分清，这是本函数存在的全部理由：
     *
     * 1. **有 `cpsKeyCodes` 数组**（当前格式）→ 用它；
     * 2. **有 `cpsKeyCode` 单个数**（上一版的格式，那时只能选一个）→ 包成单元素列表；
     * 3. **有 `cps.keyCode`**（更早，那时是一个 `cps` 对象）→ 迁移过来。
     *    那一版还有个 `cps.text` 模板字段，**刻意不读** ——
     *    模板只能有一个来源（组件自己的 `text`），读它会造出第二个真源；
     * 4. **只有 `cpsSlot`**（最早，只能选左/右键）→ 翻译成对应键码。
     *
     * 都没有就用默认值（鼠标左键）。注意这里**不存在"关闭 CPS"这个取值**了：
     * 要不要显示 CPS 由文字里有没有占位符决定，删掉占位符就是关闭。
     *
     * 空数组同样落回默认值：一个键都不选的话 CPS 恒为 0，
     * 那不是用户想要的"关闭"（关闭靠删占位符），更像配置坏了。
     */
    private fun decodeCpsKeyCodes(item: JSONObject): List<Int> {
        item.optJSONArray("cpsKeyCodes")
            ?.let { array -> decodeKeyCodes(array).takeIf { it.isNotEmpty() } }
            ?.let { return it }

        item.optInt("cpsKeyCode", -1).takeIf { it >= 0 }?.let { return listOf(it) }

        item.optJSONObject("cps")?.let { legacy ->
            if (!legacy.isNull("keyCode")) {
                legacy.optInt("keyCode", -1).takeIf { it >= 0 }?.let { return listOf(it) }
            }
        }

        CustomLayout.legacyKeyCodeOf(item.optString("cpsSlot").ifBlank { null })
            ?.let { return listOf(it) }

        return DEFAULT_CPS_KEY_CODES
    }

    /**
     * 读"每个 CPS 占位符各统计哪些键"。
     *
     * ============================================================
     * 老配置的迁移（这里的关键）
     * ============================================================
     * 老版本只有**一份**键位（扁平的 `cpsKeyCodes`），
     * 而那时一个组件也只能有一个占位符 —— 所以那一份键位就是
     * "第一个占位符"的键位。
     *
     * 于是迁移规则很简单：**把老的那一份放进第一组**。
     * 用户升级后看到的键位与之前一模一样。
     *
     * 新字段存在时以它为准；只有一组时也照常返回一组 ——
     * 用户之后新写占位符时，[CustomLayout.cpsKeyCodesAt] 会回落到第一组。
     *
     * @param legacy 由 [decodeCpsKeyCodes] 解析出的老字段值（已含更早格式的迁移）
     */
    private fun decodeCpsKeyCodesPerPlaceholder(item: JSONObject, legacy: List<Int>): List<List<Int>> {
        val array = item.optJSONArray("cpsKeyCodesPerPlaceholder")
            ?: return listOf(legacy)

        val groups = buildList {
            for (index in 0 until array.length()) {
                val group = array.optJSONArray(index) ?: continue
                val codes = decodeKeyCodes(group)
                /*
                 * ⚠️ 空的**内层**要保留，不能跳过。
                 *
                 * "这一处不统计任何键"是一个有意义的选择（用户可能想临时关掉
                 * 某一路 CPS），跳过它会让后面几组整体前移、颜色标记全错位。
                 */
                add(codes)
            }
        }

        return groups.ifEmpty { listOf(legacy) }
    }

    private fun decodeStyle(json: JSONObject?): ComponentStyle {
        val defaults = ComponentStyle()
        if (json == null) return defaults

        /*
         * ⚠️ 老组件的描边色迁移。
         *
         * 老版本描边只有一个 `outlineColor`，而且默认是白色。
         * 现在颜色分按下/未按下，所以要把那一个值**同时填给两个状态** ——
         * 与 Key 样式那边同一条规则：迁移不该改变观感。
         *
         * 用 `has()` 而不是"取到 0 就当没设"：纯黑描边完全合法。
         */
        val textUp = json.optLong("textUp", defaults.textUp).and(0xFFFFFF)
        val textDown = json.optLong("textDown", defaults.textDown).and(0xFFFFFF)

        val hasNewOutline = json.has("outlineUp") || json.has("outlineDown")
        val legacyOutline = if (json.has("outlineColor")) {
            json.optLong("outlineColor", defaults.outlineUp).and(0xFFFFFF)
        } else {
            null
        }
        val outlineUp: Long
        val outlineDown: Long
        if (hasNewOutline) {
            outlineUp = json.optLong("outlineUp", textUp).and(0xFFFFFF)
            outlineDown = json.optLong("outlineDown", textDown).and(0xFFFFFF)
        } else if (legacyOutline != null) {
            // 老配置设过颜色 → 两个状态都用它
            outlineUp = legacyOutline
            outlineDown = legacyOutline
        } else {
            // 老配置没设过 → 跟随文字色（旧版实际显示的就是这个）
            outlineUp = textUp
            outlineDown = textDown
        }

        val legacyOutlineOpacity = percent(json, "outlineOpacity", defaults.outlineOpacityUp)

        /*
         * 键帽色要先算出来：**文字描边的默认颜色取键帽色**（不是文字色），
         * 见 `ComponentStyle.textOutline*` 的说明。
         */
        val fillUp = json.optLong("fillUp", defaults.fillUp).and(0xFFFFFF)
        val fillDown = json.optLong("fillDown", defaults.fillDown).and(0xFFFFFF)

        return ComponentStyle(
            // 颜色统一掩到 24 位：写进来的高 8 位（透明度）不属于这里，透明度单独存
            fillUp = fillUp,
            fillDown = fillDown,
            textUp = textUp,
            textDown = textDown,
            fillOpacityUp = percent(json, "fillOpacityUp", defaults.fillOpacityUp),
            fillOpacityDown = percent(json, "fillOpacityDown", defaults.fillOpacityDown),
            textOpacityUp = percent(json, "textOpacityUp", defaults.textOpacityUp),
            textOpacityDown = percent(json, "textOpacityDown", defaults.textOpacityDown),
            outlineEnabled = json.optBoolean("outlineEnabled", defaults.outlineEnabled),
            outlineWidth = json.optDouble("outlineWidth", defaults.outlineWidth.toDouble())
                .toFloat()
                .coerceIn(CustomLayout.OUTLINE_WIDTH_MIN, CustomLayout.OUTLINE_WIDTH_MAX),
            outlineUp = outlineUp,
            outlineDown = outlineDown,
            // 老配置只有一个描边不透明度 → 两个状态都用它
            outlineOpacityUp = percent(json, "outlineOpacityUp", legacyOutlineOpacity),
            outlineOpacityDown = percent(json, "outlineOpacityDown", legacyOutlineOpacity),
            /*
             * 文字描边（2026-12-12 新增）：老组件没有这些字段 →
             * 开关关闭、宽度默认、颜色**跟随键帽色**（与 `ComponentStyle` 默认值一致）。
             */
            textOutlineEnabled = json.optBoolean("textOutlineEnabled", defaults.textOutlineEnabled),
            textOutlineWidth = json.optDouble(
                "textOutlineWidth",
                defaults.textOutlineWidth.toDouble(),
            ).toFloat().coerceIn(
                CustomLayout.TEXT_OUTLINE_WIDTH_MIN,
                CustomLayout.TEXT_OUTLINE_WIDTH_MAX,
            ),
            textOutlineUp = json.optLong("textOutlineUp", fillUp).and(0xFFFFFF),
            textOutlineDown = json.optLong("textOutlineDown", fillDown).and(0xFFFFFF),
            textOutlineOpacityUp = percent(
                json,
                "textOutlineOpacityUp",
                defaults.textOutlineOpacityUp,
            ),
            textOutlineOpacityDown = percent(
                json,
                "textOutlineOpacityDown",
                defaults.textOutlineOpacityDown,
            ),
            // 阴影是本版新增的，老组件没有 → 用默认值（关闭）
            shadowEnabled = json.optBoolean("shadowEnabled", defaults.shadowEnabled),
            shadowMode = ShadowMode.fromId(
                json.optString("shadowMode", defaults.shadowMode.id)
                    .takeIf { it.isNotBlank() },
            ),
            shadowSize = json.optDouble("shadowSize", defaults.shadowSize.toDouble())
                .toFloat()
                .coerceIn(CustomLayout.SHADOW_SIZE_MIN, CustomLayout.SHADOW_SIZE_MAX),
            shadowUp = json.optLong("shadowUp", textUp).and(0xFFFFFF),
            shadowDown = json.optLong("shadowDown", textDown).and(0xFFFFFF),
            shadowOpacityUp = percent(json, "shadowOpacityUp", defaults.shadowOpacityUp),
            shadowOpacityDown = percent(json, "shadowOpacityDown", defaults.shadowOpacityDown),
            cornerRadiusEnabled = json.optBoolean(
                "cornerRadiusEnabled",
                defaults.cornerRadiusEnabled,
            ),
            cornerRadiusPercent = json.optDouble(
                "cornerRadiusPercent",
                defaults.cornerRadiusPercent.toDouble(),
            ).toFloat().coerceIn(
                CustomLayout.CORNER_PERCENT_MIN,
                CustomLayout.CORNER_PERCENT_MAX,
            ),
            fontId = json.optString("fontId", defaults.fontId).ifBlank { DEFAULT_FONT_ID },
            bitmapFontId = json.optString("bitmapFontId", ""),
            letterSpacing = json.optDouble("letterSpacing", 0.0).toFloat(),
            lineSpacing = json.optDouble("lineSpacing", 0.0).toFloat(),
        )
    }

    /** 百分比统一 clamp 到 0..100 */
    private fun percent(json: JSONObject, key: String, fallback: Int): Int =
        json.optInt(key, fallback).coerceIn(0, 100)
}
