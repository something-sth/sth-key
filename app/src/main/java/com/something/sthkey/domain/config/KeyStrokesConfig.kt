package com.something.sthkey.domain.config

import com.something.sthkey.domain.custom.CustomLayoutSettings
import com.something.sthkey.domain.custom.defaultCustomComponents
import com.something.sthkey.domain.style.KeyLayout
import com.something.sthkey.domain.keys.KeyCodes
import com.something.sthkey.domain.style.OverlayStyleDescriptor
import com.something.sthkey.domain.style.OverlayStyleRegistry
import com.something.sthkey.domain.style.StyleId

/**
 * 一个文字偏移（基础坐标单位）。
 *
 * ============================================================
 * 为什么抽成独立的 data class，而不是两个并列的 map
 * ============================================================
 * `xBySlot` + `yBySlot` 两个 map 的话，"某个键只调了 X"这种状态
 * 要靠两处查表拼起来；任何一处漏了就会变成"Y 回落到全局、X 没有"，
 * 而这种不一致在界面上完全看不出来。
 *
 * 合成一个值之后，"这个键有没有自己的偏移"是一件事，不是两件。
 */
data class TextOffset(val x: Float = 0f, val y: Float = 0f)

/**
 * 一个组件的字间距 / 行间距（**相对字号的百分比**，0 = 不动）。
 *
 * ============================================================
 * 为什么用"百分比"而不是像素 / dp
 * ============================================================
 * 字号是可调的（文字缩放 + 整体缩放），间距必须跟着字号走 ——
 * 固定像素值在小字号下会挤成一团、大字号下又几乎看不出来。
 * 百分比天生跟着字号缩放，用户调好之后再改字号也不会白调。
 *
 * 与 [TextOffset] 同样合成一个值、而不是两个并列的 map：
 * "这个组件有没有自己的间距"应当是一件事。
 */
data class TextSpacing(
    /** 字间距：正值拉开、负值收紧 */
    val letter: Float = 0f,
    /** 行间距：正值加高行距、负值收紧（有下限，不会压到重叠） */
    val line: Float = 0f,
)

/**
 * 颜色配置。
 *
 * 每项是 **24 位 RGB**（`0xRRGGBB`），**不含透明度**：
 * 不透明度由 [Opacity] 单独控制，绘制时再合成。
 * 这样做的好处是"颜色"和"不透明度"各自只有一个真源，
 * 不会出现"改颜色把不透明度也改掉了"这种耦合（旧项目就是混在一起）。
 *
 * ============================================================
 * 描边与阴影的颜色**每种状态各一个**
 * ============================================================
 * 描边与文字阴影原本各只有一个颜色，不区分按下。
 * 现在两者都按"未按下 / 按下"分开，与键帽、文字一致 ——
 * 于是四个元素的颜色结构完全对称，界面上也就能用同一个模式排列。
 *
 * ⚠️ 老配置的兼容：旧版没有这四项，读取时**用当时未按下文字的颜色**
 * 同时填给按下与未按下两个槽位（见 [migratedOutlineColors]）。
 * 这不是"随便挑个默认值"，而是还原旧版的实际观感 ——
 * 旧版描边色为空时就回落到白色，而默认文字未按下色正是白色。
 */
data class ColorSet(
    /** 键帽未按下时的底色 */
    val keyUp: Long = 0x000000,
    /** 键帽按下时的底色 */
    val keyDown: Long = 0xFFFFFF,
    /** 键帽未按下时的文字颜色 */
    val textUp: Long = 0xFFFFFF,
    /** 键帽按下时的文字颜色 */
    val textDown: Long = 0x000000,

    /**
     * 描边颜色（未按下 / 按下）。
     *
     * 默认**跟随文字颜色**：描边的作用是让文字在复杂背景上更清楚，
     * 跟着文字色是唯一说得通的默认值。
     */
    val outlineUp: Long = textUp,
    val outlineDown: Long = textDown,

    /**
     * **文字描边**颜色（未按下 / 按下）。
     *
     * ============================================================
     * ⚠️ 默认取**键帽色**，不是文字色
     * ============================================================
     * 与「键帽描边默认跟随文字色」正好互补：描边的目的是**拉开对比**，
     * 文字描边贴着文字，只有用键帽的底色才看得出来是"一圈轮廓"；
     * 用文字色的话描边和字同色，等于没有描边。
     */
    val textOutlineUp: Long = keyUp,
    val textOutlineDown: Long = keyDown,

    /** 文字阴影颜色（未按下 / 按下）；默认同样跟随文字颜色 */
    val shadowUp: Long = textUp,
    val shadowDown: Long = textDown,
)

/**
 * 文字阴影。
 *
 * ============================================================
 * 两种形态，用 [mode] 选
 * ============================================================
 * - [ShadowMode.SOFT]：跟随文字形状的**模糊投影**。观感自然，
 *   代价是模糊要额外绘制，键多的时候比硬阴影重一些；
 * - [ShadowMode.HARD]：偏移的**实心副本**。像描边一样锐利，
 *   小字下更清楚，开销也低。
 *
 * 两者共用 [size] 这一个滑块，含义随模式变化：
 * 柔光是**模糊半径**、硬阴影是**偏移距离** —— 对用户来说都是"阴影多明显"，
 * 给两个滑块反而要解释区别。
 */
data class TextShadow(
    val enabled: Boolean = false,
    val mode: ShadowMode = ShadowMode.SOFT,
    /** 柔光 = 模糊半径；硬阴影 = 偏移距离。单位 dp */
    val size: Float = 2f,
) {
    companion object {
        const val SIZE_MIN = 0.5f
        const val SIZE_MAX = 8f
    }
}

/**
 * 阴影形态。
 *
 * ⚠️ [id] 会写进 JSON，发布后不能改。
 */
enum class ShadowMode(val id: String, val label: String) {
    SOFT("soft", "柔光"),
    HARD("hard", "硬阴影"),
    ;

    companion object {
        val DEFAULT: ShadowMode = SOFT

        fun fromId(id: String?): ShadowMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 键帽描边配置。
 *
 * ============================================================
 * ⚠️ 界面上叫「**键帽描边**」（2026-12-12 改名）
 * ============================================================
 * 这个类一直画的就是**键帽外圈**（`Modifier.border`），但界面文案只写「描边」。
 * 加了「文字描边」之后两者会混淆，所以**只改 UI 文案**——
 * 类名、字段名、JSON 键一个字都没动（它们写在用户配置里）。
 */
data class KeyOutline(
    val enabled: Boolean = false,
    /** 单位 dp */
    val width: Float = 2f,
    /** @deprecated 只用 [ColorSet.outlineUp] / [ColorSet.outlineDown]；此处仅供迁移 */
    val color: Long? = null,
)

/**
 * **文字描边**配置（2026-12-12 新增）。
 *
 * ============================================================
 * 与「键帽描边」是**并列**的两个功能
 * ============================================================
 * - 键帽描边：沿**键帽外框**画一圈（`Modifier.border` / `drawRoundRect`）；
 * - 文字描边：沿**字形轮廓**画一圈（贴图 8 方向偏移 / 矢量叠画）。
 *
 * 也不等于「文字阴影」：阴影可以模糊、可以偏移；描边贴着字形、不模糊不偏移。
 *
 * ⚠️ 默认关闭 → 老配置视觉零变化，不需要任何迁移。
 * ⚠️ 颜色/不透明度与键帽描边完全对称（`ColorSet.textOutline*` / `Opacity.textOutline*`），
 * 界面上因此可以并排放同一套控件。
 */
data class TextOutline(
    val enabled: Boolean = false,
    /** 单位 dp；描边比键帽细才贴字形，所以默认 1f（键帽那边是 2f） */
    val width: Float = 1f,
) {
    companion object {
        const val WIDTH_MIN = 0.5f
        const val WIDTH_MAX = 5f
    }
}

/**
 * 单项不透明度（百分比 0..100）。
 *
 * ============================================================
 * 为什么每个元素都要分"按下 / 未按下"
 * ============================================================
 * 这是需求里点名的做法：按下时让某个元素淡出（例如阴影变淡）
 * 是很自然的效果，而"只有一个值"就表达不了。
 *
 * 于是四个元素 × 两种状态 = 八项。
 * 结构上与会用它们的颜色完全对称，界面上按同一个顺序排列即可。
 *
 * ============================================================
 * ⚠️ 为什么下限从 20 放宽到 0
 * ============================================================
 * 早先下限是 20（"怕用户把键帽调到看不见"）。但描边与阴影的合理用法
 * 恰恰包括**完全关掉**（0），而它们现在有了独立的滑块 ——
 * 卡在 20 会让"不想要描边"变成一个做不到的需求。
 * 键帽与文字也一并放宽：有独立滑块之后，用户自己会判断要不要拉到 0。
 */
data class Opacity(
    val keyUp: Int = 70,
    val keyDown: Int = 100,
    val textUp: Int = 100,
    val textDown: Int = 100,
    val outlineUp: Int = 100,
    val outlineDown: Int = 100,
    /** 文字描边（未按下 / 按下）—— 与键帽描边那两项完全对称 */
    val textOutlineUp: Int = 100,
    val textOutlineDown: Int = 100,
    val shadowUp: Int = 100,
    val shadowDown: Int = 100,
) {
    companion object {
        const val MIN = 0
        const val MAX = 100
    }
}

/**
 * 老配置的描边颜色迁移。
 *
 * ============================================================
 * 规则（这是需求明确指定的，别自己发挥）
 * ============================================================
 * 旧版描边只有一个颜色，而且默认就是**跟随文字颜色**。
 *
 * - 老配置**设过**描边色 → 那一个值**同时**填给按下与未按下。
 *   旧版本来就不区分状态，两个状态用同一个值才是"观感不变"。
 * - 老配置**没设过** → 各自跟随**对应状态**的文字色：
 *   未按下跟随 `textUp`、按下跟随 `textDown`。
 *
 * ⚠️ 第二句里的"各自"是关键。第一版写成 `up to up`，把按下态也填成了
 * `textUp` —— 于是"文字按下变黑、描边却没跟着变"，
 * 迁移把外观改掉了，正是迁移最不该做的事。测试抓到了这一条。
 *
 * @param legacyColor 旧配置里的描边色；null 表示没设过
 * @param colors      已经解析好的颜色（文字色要用它的）
 * @return 描边色（未按下）与描边色（按下）
 */
fun migratedOutlineColors(legacyColor: Long?, colors: ColorSet): Pair<Long, Long> =
    if (legacyColor != null) {
        legacyColor to legacyColor
    } else {
        colors.textUp to colors.textDown
    }

/**
 * 按键映射：把若干输入键码合成悬浮窗上的一个按键。
 *
 * [inputKeyCodes] 是**列表**而不是单值，因为一个显示键经常需要绑定多个物理键：
 * 例如 SHIFT 要同时接受左 Shift(42) 与右 Shift(54)，
 * 以后手柄的 A 键也可能同时映射到键盘的某个键。
 */
data class KeyMapping(
    val id: String,
    val inputKeyCodes: List<Int>,
    val displayText: String,
    /**
     * 组合键绑定：内层一组表示"必须**同时按下**"，外层表示"任一组满足即可"。
     *
     * 与 [inputKeyCodes] 是**或**的关系：
     * - `inputKeyCodes = [42, 54]` → 左 Shift 或右 Shift 都触发；
     * - `inputCombos = [[29, 30]]` → Ctrl + A 同时按下才触发。
     *
     * ⚠️ 空列表 = 没有组合键绑定（老配置、绝大多数按键都是这样），行为不变。
     */
    val inputCombos: List<List<Int>> = emptyList(),
)

/**
 * 按键动画模式。
 *
 * 三者是**并列**关系，"无动画"本身就是一种模式 ——
 * 这样 UI 上可以用一组分段按钮表达，语义也比一个 switch 清楚得多。
 */
enum class AnimationMode(val id: String, val label: String, val description: String) {
    /** 没有过渡，按下即变色 */
    NONE("none", "无动画", "按键状态直接切换，没有过渡"),

    /** 颜色渐变：底色与文字颜色在时长内插值 */
    FADE("fade", "颜色渐变", "底色与文字颜色平滑过渡"),

    /**
     * 扩散收缩：从键帽中心扩散出实心圆，松开时收回。
     *
     * ⚠️ **测试功能**：效果尚未定稿（圆角与抗锯齿的处理仍在调整），
     * 因此说明文字里明确带「（测试）」后缀，避免用户以为它和另外两种一样稳定。
     */
    RIPPLE("ripple", "扩散收缩", "按下时从中心向外扩散，松开时向内收缩（测试）"),
    ;

    companion object {
        val DEFAULT: AnimationMode = FADE

        fun fromId(id: String?): AnimationMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 一套完整的按键显示配置。
 *
 * 关于存储形态（重要）：
 * 配置的**导入/导出**是 zip 压缩包，里面除了这份参数还能放样式资源
 * （自定义 Live2D 模型、用于替换键帽的图片等）。详见 domain/config/README.md。
 * 本文件只描述参数本身，不关心打包方式。
 */
data class KeyStrokesConfig(
    val id: String,
    val name: String,
    val description: String = "",
    /** 内置配置不可删除，但可以复制 */
    val builtIn: Boolean = false,
    /** 悬浮窗样式，见 [OverlayStyleRegistry]；未知值在读取时回落为默认样式 */
    val styleId: String = OverlayStyleRegistry.defaultStyleId,
    /** 按键尺寸，单位 dp（同时决定悬浮窗基础尺寸） */
    val keySize: Float = 80f,
    /** 键间距，单位 dp */
    val keyGap: Float = 10f,
    /** 整体缩放百分比 50..200 */
    val scalePercent: Int = 100,
    /** 文字缩放百分比 50..150 */
    val textScalePercent: Int = 100,
    /** 圆角开关 + 半径百分比 0..50 */
    val cornerRadiusEnabled: Boolean = false,
    val cornerRadiusPercent: Float = 0f,
    val colors: ColorSet = ColorSet(),
    /** **键帽**描边（沿键帽外框），UI 上叫「键帽描边」 */
    val outline: KeyOutline = KeyOutline(),
    /** **文字**描边（沿字形轮廓）—— 与 [outline] 并列，见 [TextOutline] */
    val textOutline: TextOutline = TextOutline(),
    /** 文字阴影（柔光 / 硬阴影），见 [TextShadow] */
    val shadow: TextShadow = TextShadow(),
    val opacity: Opacity = Opacity(),
    /**
     * 字体标识，见 [com.something.sthkey.domain.font.FontRegistry]。
     *
     * 只存一个 id（例如 `system:sans-serif` / `builtin:Minecraft AE.ttf` /
     * `imported:<uuid>`），字体本身是**全局**的 ——
     * 这样在一个配置里导入的字体，切到别的配置也能直接选，
     * 而换字体只改动这一个字符串。
     *
     * 默认值是纯字符串常量（而不是引用 FontRegistry 的常量）：
     * 配置是纯数据模型，不该反过来依赖带 Android 上下文的字体库。
     */
    val fontId: String = DEFAULT_FONT_ID,
    /**
     * 图片字体标识（可选）。
     *
     * ============================================================
     * 为什么它是**独立字段**，而不是又一个 [fontId] 的取值
     * ============================================================
     * 常规字体（矢量）与图片字体（Minecraft 图集）不是"二选一"：
     * 图片字体**只有 ASCII 字形**，中文必须由矢量字体兜底。
     * 所以两者是"**常规字体（必选）+ 图片字体（可选）**"的关系 ——
     * 合成一个单选框的话，选了图片字体就没有了中文的退路。
     *
     * 空字符串表示不用图片字体（走 [fontId] 那条路），这是默认值 ——
     * 绝大多数用户不会去导入字体图。
     *
     * 字段名以 `fontId` 结尾是**有意的**：配置包的导出/导入靠
     * `ParamsTree` 扫"名字以 fontId 结尾的字段"来收集字体文件，
     * 叫这个名字就自动被覆盖，不必去改那一套逻辑。
     */
    val bitmapFontId: String = "",

    /**
     * 文字偏移（基础坐标单位，与自定义 Key 的 `textOffsetX/Y` **同一套语义**）。
     *
     * ============================================================
     * 为什么 Key 也加这个
     * ============================================================
     * 1. **图片字体需要它**：不同字体图集的 `ascent` 不同，字形在格子里
     *    的高低也就不一样（有的图基线偏上、有的偏下）。不给人一个微调口子，
     *    换一张图集就可能"整体偏上"，而且只能靠改图解决。
     * 2. **自定义 Key 本来就有**（`CustomComponent.textOffsetX/Y`），
     *    Key 没有会让两者不对等 —— 转换过去时也无从对应。
     *
     * 单位与自定义 Key 一致（基础坐标单位，渲染时乘 `scale`），
     * 所以"Key → 自定义"的转换就是**原样搬运**，不需要换算。
     *
     * 正值 = 往右 / 往下。
     */
    val textOffsetX: Float = 0f,
    val textOffsetY: Float = 0f,

    /**
     * **每个槽位**各自的文字偏移（键 = [com.something.sthkey.domain.style.KeyLayout.Id]）。
     *
     * ============================================================
     * 为什么需要"每组件"而不只是全局
     * ============================================================
     * 用户实测遇到的问题：空格位显示的是 `————` 这种**非 ASCII** 的横线，
     * 它不会被图片字体替换（图片字体只有 ASCII 字形），走的是矢量字体。
     * 而矢量字体与图片字体的基线位置不同 ——
     * 把整体往下调让横线好看了，那些**真正用图片字体画的键**就偏下了。
     *
     * 所以需要"每个键各自微调"。这也天然覆盖了 CPS 模式 2 的两个额外
     * 显示位（[KeyLayout.Id.CPS_L] / [KeyLayout.Id.CPS_R]）——
     * 它们各自是独立的槽位 id，不需要特判。
     *
     * 用**槽位 id 做键**而不是下标：布局调整（加键、换布局）后下标会错位，
     * 而槽位 id 是稳定的，用户的调整不会"跑到别的键上去"。
     *
     * 值为 null / 不存在 = 用全局偏移。
     */
    val slotTextOffsets: Map<String, TextOffset> = emptyMap(),

    /**
     * 字间距 / 行间距（**相对字号的百分比**，0 = 不动）。
     *
     * 与 [textOffsetX]/[textOffsetY] 一样分两层：
     * 这里是**全局**默认值，[slotTextSpacings] 是每个槽位各自的覆盖。
     *
     * 图片字体的字形宽度与间距因图集而异（有的材质包字距很挤、有的很松），
     * 而 TTF 那套字距设置在图片字体上不起作用 —— 所以需要它。
     */
    val textSpacing: TextSpacing = TextSpacing(),

    /**
     * **每个槽位**各自的字间距 / 行间距；键与语义同 [slotTextOffsets]。
     *
     * 全局值不够用的场景：同一个键面上有一行是图片字体、另一行是
     * 非 ASCII 的矢量字体，两者的"合适间距"不一样。
     */
    val slotTextSpacings: Map<String, TextSpacing> = emptyMap(),
    /** 按键动画模式；旧的布尔开关已被它取代（三选一，见 [AnimationMode]） */
    val animationMode: AnimationMode = AnimationMode.DEFAULT,
    /** 动画时长（秒），0.1..0.5，默认 0.1 —— 与旧项目的渐变动画时长一致 */
    val animationDurationSec: Float = 0.1f,
    /** 是否显示 Shift 键位 */
    val showShiftKey: Boolean = false,
    /** 是否显示鼠标左右键 */
    val showMouseButtons: Boolean = true,

    /*
     * ⚠️ **CPS 相关的三个字段已删除**（2026-12-12）。
     *
     * 删掉的是：
     * | 字段 | 活到现在的作用 |
     * |---|---|
     * | `mouseCpsEnabled` | 是否显示 CPS |
     * | `mouseCpsMode` | 模式 1（接在主文字后）/ 3（键内第二行） |
     * | `cpsTextTemplate` / `cpsTextTemplateMode1` | CPS 文字模板 |
     *
     * 现在 CPS **完全由键位文字里的占位符决定**（与自定义 Key 同一套）：
     * - `LMB(cps2)` → 模式 1 的效果（接在后面，0 时不显示）
     * - `LMB\nCPS: (cps)` → 模式 3 的效果（键内第二行）
     *
     * 老配置的迁移见 `JsonConfigCodec.migrateLegacyCpsFields()`。
     */

    /* ============================================================
     * 「手柄（标准）」样式专属 —— 只在这些样式下有意义
     * ============================================================ */

    /**
     * 摇杆的外观与观感设置（颜色 / 圆角 / 不透明度 / 灵敏度 …）。
     *
     * ⚠️ 单独一个类而不是在这里再加十几个字段 —— 见 [JoystickStyle] 的说明。
     */
    val joystick: JoystickStyle = JoystickStyle(),

    /**
     * 是否显示**肩键**（LB / RB）。
     *
     * 画在 LT / RT 的**下方**，尺寸与它们相同。
     *
     * ⚠️ 默认 `false` —— 肩键用得比扳机少，多一行会占掉屏幕。
     */
    val showShoulderButtons: Boolean = false,

    /**
     * 是否显示 **A 键**（下方位键）。
     *
     * 这个样式里 A 是"跳跃"，是唯一一个不在摇杆 / 扳机里的常用键。
     */
    val showAButton: Boolean = true,

    /**
     * 是否显示 **SPACE**（空格槽位）。
     *
     * ============================================================
     * ⚠️ 两种样式对它的处理**不一样**（这是刻意的）
     * ============================================================
     * | 样式 | 这个字段的作用 |
     * |---|---|
     * | **键盘样式** | **只管显不显示**（以前空格是恒定显示的，没有开关） |
     * | 手柄 | 显示 **SPACE 槽位**（与 [showAButton] 是同一个屏幕位置） |
     *
     * ⚠️ **默认 `true`** —— 键盘样式要"默认开启"（用户要求），
     * 而这个字段在新建配置时代表的就是键盘样式。
     *
     * ⚠️ 手柄样式的"默认不显示"**不能靠这里**（一个字段只有一个默认值），
     * 而是:
     * - **老配置**（JSON 里没有这个键）→ 解码时按样式补 `false`；
     * - **布局/设置页判断**→ 走 [defaultShowSpaceKey]。
     */
    val showSpaceKey: Boolean = true,

    /**
     * **SPACE 置顶** —— 把空格挪到 WASD 的**上方**，其余键整体下移一行。
     *
     * ============================================================
     * 原理与 [aButtonOnTop] 完全一样
     * ============================================================
     * ```
     * 关闭:           开启:
     *   W               SPACE          ← 挪到最上面
     *   A S D            W
     *   LMB   RMB        A S D
     *   SPACE            LMB   RMB
     *   SHIFT            SHIFT
     * ```
     *
     * ⚠️ **只在键盘样式有意义**:手柄没有 WASD，
     * 它的行顺序由 [aButtonOnTop] 管。
     *
     * ⚠️ 与 [aButtonOnTop] 一样，**仅在 [showSpaceKey] 为真时有意义** ——
     * 空格都不显示就无所谓置不置顶。设置页要让这个开关跟着一起禁用。
     *
     * ⚠️ 尺寸完全不变，只挪位置 —— 窗口高度由 `baseHeight` 按内容底边算，
     * 所以会**自动跟着变**，这里不需要做任何额外处理。
     */
    val spaceKeyOnTop: Boolean = false,

    /**
     * A 键**置顶** —— 把它挪到摇杆的正下方，LT / RT 整体下移一行。
     *
     * ============================================================
     * 布局对比（尺寸完全不变，只挪位置）
     * ============================================================
     * ```
     * 关闭:  左摇杆   右摇杆          开启:  左摇杆   右摇杆
     *           LT  A  RT                       A       ← 挪到摇杆正下方
     *             SPACE                       LT  ·  RT  ← 下移一行
     *                                           SPACE
     * ```
     *
     * ⚠️ 为什么有人要这个:拇指在摇杆上时，**右手拇指**够 A 键更近 ——
     * A 挪到中间之后，两个拇指都够得着。
     *
     * ⚠️ **仅在 [showAButton] 为真时有意义** —— A 都不显示就无所谓置不置顶。
     * 设置页要让这个开关跟着 [showAButton] 一起禁用。
     */
    val aButtonOnTop: Boolean = false,

    /**
     * **左右摇杆互换**（只换摇杆，不动键位映射）。
     *
     * 有些手柄（或某些游戏的设置）把左右摇杆的轴报反了，
     * 于是"推左摇杆、屏幕上动的是右边那个"。
     *
     * ⚠️ 只交换**摇杆的轴来源**，不交换键位 —— 用户原话:
     * "别的互换键位映射可以自己改不用加在这里"。
     */
    val swapSticks: Boolean = false,

    /**
     * 按键**高度的百分比**（`50..200`，`100` = 布局原值）。
     *
     * ============================================================
     * 与 `scalePercent` 的区别（很容易混）
     * ============================================================
     * | 设置 | 影响 |
     * |---|---|
     * | `scalePercent` | **整体**缩放:窗口、间距、字号、所有东西 |
     * | 本值 | **只**改键的高度（宽度与间距不动） |
     *
     * 用途:把键压扁一点好塞进屏幕，或者加高一点让字更好认 ——
     * 而整体缩放做不到（那会连窗口一起变）。
     */
    val keyHeightPercent: Int = 100,

    /**
     * 按键**间距的百分比**（`50..400`，`100` = 布局原值 10）。
     *
     * ============================================================
     * ⚠️ 它**不改变窗口宽度**
     * ============================================================
     * 用户的原话:"按键间距不能写死，要做成滑块供自行调整……
     * 记得悬浮窗尺寸要算好"。
     *
     * 做法是**锁住外框、让键宽跟着让位**:
     *
     * ```
     * 三列总跨度 = 260（固定）
     * 键宽     = (260 − 2 × 间距) / 3
     * 鼠标键宽 = (260 − 间距) / 2
     * ```
     *
     * 于是间距调到 0 时键变宽、调到最大时键变窄，**窗口一直是 300 宽**。
     *
     * ⚠️ 反过来做（键宽固定、间距变）会让窗口宽度跟着变 ——
     * 那不但要改样式注册值，还会让用户已经摆好的悬浮窗位置失效。
     *
     * ⚠️ 上限受几何限制:键宽要 `> 0`，所以间距必须 `< 130`。
     * 取 `400%`（= 40）是保守的，真实夹取在 `KeyLayout` 里。
     */
    val keyGapPercent: Int = 100,

    /*
     * ⚠️ `cpsTextTemplate` / `cpsTextTemplateMode1` 已删除（见上面 CPS 字段的说明）。
     *
     * 现在模板就是**键位文字本身**：用户想写 `CPS: (cps)` 就直接写在
     * 键位文字里，渲染时占位符被替换成实时数值。
     */
    val keyMappings: List<KeyMapping> = defaultKeyMappings(),
    /**
     * Live2D 样式专用的配置。
     *
     * ============================================================
     * 为什么要单独一块，而不是共用上面那些字段
     * ============================================================
     * Live2D 与按键显示是两套完全不同的实现：上面从 [keySize] 到 [keyMappings]
     * 全部只对按键样式有意义（键位、颜色、描边、圆角、动画、CPS、字体…），
     * Live2D 一个都用不到。
     *
     * 所以这里单独开一块，**Live2D 的编辑页只显示这一块 + 整体缩放 + 不透明度**，
     * 按键那些设置项一个都不出现 —— 否则用户会对着一堆不起作用的选项发呆。
     *
     * 用一个嵌套对象而不是散在顶层：以后 Live2D 要加东西（模型缩放偏移、
     * 镜像、动作开关…）都进这里，不会再往顶层堆。
     */
    val live2d: Live2DSettings = Live2DSettings(),

    /**
     * 自定义 Key 样式专用的配置（画布上摆的那些组件）。
     *
     * ============================================================
     * 与 [live2d] 同一个思路，但更彻底
     * ============================================================
     * 自定义 Key 连"窗口里有什么"都是用户在编辑器里摆出来的，
     * 所以上面那整套字段（keySize / keyGap / colors / outline / opacity /
     * cornerRadius / animationMode / showShiftKey / showMouseButtons /
     * mouseCpsEnabled / keyMappings…）**一个都不适用**：
     *
     * - 键位与 CPS 显示 → 由 Key 组件、文本组件分别承担；
     * - 颜色 / 不透明度 / 描边 / 圆角 / 字体 / 动画 → 每个组件各有一套。
     *
     * 唯一仍然共用的是 [scalePercent]（整体缩放）——
     * 它对每种样式含义都一样：把内容与窗口一起放大。
     *
     * 注：文本组件的 CPS 占位符（`(cps)` / `(cps2)`）**复用**上面
     * [cpsTextTemplate] 那一套替换逻辑，不另造一套规则。
     */
    val custom: CustomLayoutSettings = CustomLayoutSettings(),

    /**
     * 自定义 Key 样式的**整体不透明度**（百分比）。
     *
     * ============================================================
     * 为什么单独开一个字段，而不是复用 [Opacity]
     * ============================================================
     * 用户的原话:"自定义 key 的配置编辑页加一个不透明度调整（控制整体不透明度），
     * 不碰自定义编辑页"。
     *
     * ⚠️ [Opacity] 那一套是**按键样式**的:键帽/文字/描边/阴影，各自分
     * 未按下与按下 —— 八个滑块。自定义 Key 的组件样式是**每个组件自己**的
     * （在编辑器里逐个调），全局再放八个只会让人分不清哪个盖过哪个。
     *
     * ⚠️ 所以这一个管的是**整块画布**（所有组件一起淡），语义与
     * Live2D 的 `Live2DSettings.opacityPercent` 一致 —— 那是另一个
     * "只有整体不透明度"的样式，两边的做法刻意保持对称。
     *
     * 默认 100（不透明）:新配置看起来必须是"正常的样子"。
     */
    val customOpacityPercent: Int = 100,

    /**
     * 自定义 Key 的**整体字符缩放**（百分比，50..300，100 = 不缩放）。
     *
     * ============================================================
     * ⚠️ 它与"组件自己的文字缩放"是**两层，相乘**
     * ============================================================
     * 用户的原话:
     *
     * > 整体字符缩放与自定义 key 内单独组件的字符缩放共同决定最终字符缩放
     *
     * | 层 | 谁调 | 范围 |
     * |---|---|---|
     * | 组件 `ComponentStyle.textScalePercent` | 编辑器里逐个组件调 | 那一个组件 |
     * | 本字段 | 配置编辑页一个滑块 | **所有**组件的文字 |
     *
     * ⚠️ 为什么不把它乘进 `custom` 里的组件字段:
     * 那样"整体"就成了一次性写入，用户后来再拖滑块改的是**组件自己的值**，
     * 整体与个体的边界就消失了。
     *
     * 默认 100（不缩放）:新配置看起来必须是"正常的样子" ——
     * 与 [customOpacityPercent] 同一个理由。
     */
    val customTextScalePercent: Int = 100,

    /**
     * **触屏**样式专有的设置（两个摇杆 + 触摸区域 + 手感）。
     *
     * ============================================================
     * 与 [live2d] / [custom] 同一个思路:一块专属设置用一个嵌套对象
     * ============================================================
     * 触屏只是"长得像手柄"，输入来源完全不同 —— 见 [TouchSettings] 的说明。
     *
     * ⚠️ 为什么不复用 [joystick]（手柄摇杆的观感）:
     * 那是"手柄摇杆在这个槽位里画多大、什么颜色"，
     * 而触屏还要存**它自己的**缩放与手感。混在一起的话，
     * 改触屏会把用手柄时的观感也改掉。
     *
     * ⚠️ 外观（颜色/圆角/描边）**仍然取自 [joystick]** ——
     * 用户明确要求"UI 用同一套"，所以外观只有一份真源。
     */
    val touch: TouchSettings = TouchSettings(),
) {
    /** 样式描述；配置里存的样式 id 失效时自动回落到默认样式 */
    val style: OverlayStyleDescriptor
        get() = OverlayStyleRegistry.resolveOrDefault(styleId)
}

/**
 * Live2D 的纯色背景。
 *
 * 背景垫在**最底层**（模型、包自带底图都在它上面），所以它只在模型内容透明处
 * 以及"背景比模型大"留出的边距里可见。
 *
 * 关闭时字段照样保存：用户来回切开关，调好的宽高/颜色不丢。
 */
data class Live2DBackground(
    /** 是否显示背景（默认关；老配置解码后也是关，外观零变化） */
    val enabled: Boolean = false,
    /** 背景宽 = 模型内容宽 × 这个百分比。20..200，100 = 紧贴模型内容边界 */
    val widthPercent: Int = 100,
    /** 背景高 = 模型内容高 × 这个百分比 */
    val heightPercent: Int = 100,
    /** 颜色只存 24 位 RGB；不透明度由 [opacityPercent] 单独管 */
    val color: Long = 0xFFFFFF,
    /** 背景不透明度 0..100 */
    val opacityPercent: Int = 100,
)

/**
 * Live2D（键盘猫）样式的设置。
 *
 * 只有这几项真正属于它自己；"整体缩放"是共用的（[KeyStrokesConfig.scalePercent]），
 * 因为它对两种样式含义相同 —— 都是把内容与窗口一起放大缩小。
 */
data class Live2DSettings(
    /**
     * 用哪个模型。
     *
     * ============================================================
     * 为什么是"模型 id"而不是"鼠标模式布尔值"
     * ============================================================
     * 早先这里是 `mouseMode: Boolean`（右侧显示方向键还是鼠标）。
     * 但"右侧显示什么"本质上就是"用哪个内置模型" ——
     * [LIVE2D_MODEL_KEYBOARD] 与 [LIVE2D_MODEL_STANDARD] 正是那两页。
     *
     * 允许用户导入模型之后，两个字段会打架
     * （`modelId = 鼠标版` + `mouseMode = false` 该听谁的？），
     * 所以统一成一个 id：内置两个 + `imported:<uuid>`。
     * 老配置读取时会自动迁移（见 JsonConfigCodec）。
     */
    val modelId: String = DEFAULT_LIVE2D_MODEL_ID,
    /**
     * 整个模型的不透明度 0..100。
     *
     * 不复用按键样式的 [KeyStrokesConfig.opacity]：那套是"键帽/文字/描边"三份，
     * 对一只猫没有意义；猫只有一层画面。
     */
    val opacityPercent: Int = 100,
    /**
     * 当前表情下标（对应模型的 Expressions 顺序）；-1 = 不使用表情。
     *
     * 表情由**模型**提供，所以配置里只存"选哪个"，模型没表情时这个值无意义。
     */
    val expression: Int = -1,
    /**
     * 表情快捷键：按下这一组键 → 切到对应表情（固定切换，不是循环）。
     *
     * 每个表情最多一组组合键；内层必须同时按下。
     */
    val expressionBindings: List<ExpressionBinding> = emptyList(),
    /**
     * 去水印：只对模型在 DisplayInfo 里声明了「水印」参数/部件的模型生效。
     * 默认开；渲染时在动作/表情之后把水印参数压到 0、部件 opacity 压到 0。
     */
    val hideWatermark: Boolean = true,
    /** 纯色背景；与模型无关，每个 Live2D 配置各一套 */
    val background: Live2DBackground = Live2DBackground(),
)

/** 表情快捷键绑定：`keys` 是一组"同时按下"的键码 */
data class ExpressionBinding(
    val index: Int,
    val keys: List<Int> = emptyList(),
)

/*
 * ============================================================
 * 默认配置
 * ============================================================
 */

/** 内置默认配置的固定 id；首次启动时由 ConfigStore 落盘 */
const val DEFAULT_CONFIG_ID = "default"

/**
 * 默认字体 id（系统默认无衬线）。
 *
 * 与 [com.something.sthkey.domain.font.FontRegistry] 的系统字体 id 规则一致：
 * `system:<族名>`。写在这里而不是引用字体库的常量，是为了让配置模型保持纯粹
 * （不依赖任何 Android 上下文相关的代码）。
 */
const val DEFAULT_FONT_ID = "system:sans-serif"

/**
 * Live2D 模型 id。
 *
 * 与 [com.something.sthkey.domain.live2d.Live2DModels] 的规则一致：
 * `builtin:<名字>` / `imported:<uuid>`。和字体同理，这里只写纯字符串常量，
 * 不让配置模型依赖带 Android 上下文的模型库。
 */
const val LIVE2D_MODEL_KEYBOARD = "builtin:keyboard"
const val LIVE2D_MODEL_STANDARD = "builtin:standard"

/** 默认 Live2D 模型：内置的键盘猫键盘版 */
const val DEFAULT_LIVE2D_MODEL_ID = LIVE2D_MODEL_KEYBOARD

/** 模式 2 / 3 的默认 CPS 模板 */
const val DEFAULT_CPS_TEMPLATE = "CPS: (cps)"

/**
 * 模式 1 的默认 CPS 模板。
 *
 * 只有占位符、没有别的文字：它接在 LMB / RMB 主文字后面，
 * 展开后就是 `" 3"`（非 0）或 `""`（为 0）。
 */
const val DEFAULT_CPS_TEMPLATE_MODE1 = "(cps2)"

/** CPS 占位符（模式 2 / 3） */
const val CPS_PLACEHOLDER = "(cps)"

/** CPS 占位符（模式 1，自带空格语义） */
const val CPS_PLACEHOLDER_MODE1 = "(cps2)"

/** 动画时长范围（秒） */
const val ANIMATION_DURATION_MIN = 0.1f
const val ANIMATION_DURATION_MAX = 0.5f

/** 默认键位：与旧项目保持一致（WASD + 空格 + Shift + 鼠标左右键） */
fun defaultKeyMappings(): List<KeyMapping> = listOf(
    KeyMapping(id = "W", inputKeyCodes = listOf(17), displayText = "W"),
    KeyMapping(id = "A", inputKeyCodes = listOf(30), displayText = "A"),
    KeyMapping(id = "S", inputKeyCodes = listOf(31), displayText = "S"),
    KeyMapping(id = "D", inputKeyCodes = listOf(32), displayText = "D"),
    KeyMapping(
        id = "SPACE",
        inputKeyCodes = listOf(57),
        displayText = "————",
    ),
    KeyMapping(
        id = "SHIFT",
        inputKeyCodes = listOf(42, 54),
        displayText = "SHIFT",
    ),
    KeyMapping(
        id = "LMB",
        inputKeyCodes = listOf(KeyCodes.BTN_LEFT),
        displayText = "LMB",
    ),
    KeyMapping(
        id = "RMB",
        inputKeyCodes = listOf(KeyCodes.BTN_RIGHT),
        displayText = "RMB",
    ),
)

/**
 * 「手柄（标准）」样式的默认键位。
 *
 * ============================================================
 * ⚠️ 显示的是**键鼠的名字**，绑的是**手柄的键**
 * ============================================================
 * 这个样式给"用手柄玩键鼠游戏"的人看 —— 屏幕上写的是他脑子里想的
 * 键（LT / RT / A），而实际会亮的是他手上按的手柄键。
 *
 * | 槽位 | 显示 | 绑的键 |
 * |---|---|---|
 * | `LMB`（左） | `LT` | 真实键码 `BTN_TL2`（312），见 `KeyCodes.PSEUDO_KEY_TRIGGER_LEFT` |
 * | `RMB`（右） | `RT` | 真实键码 `BTN_TR2`（313），见 `KeyCodes.PSEUDO_KEY_TRIGGER_RIGHT` |
 * | `SPACE` | `A` | `BTN_SOUTH`（下方位） |
 * | `SHIFT` | `L3` | `BTN_THUMBL`（左摇杆按下） |
 *
 * ============================================================
 * ⚠️⚠️ LT/RT **不能**绑 `BTN_TL` / `BTN_TR` —— 那是 LB / RB
 * ============================================================
 * 这里犯过一次错，用户的原话是:
 * **"配置里写的是LT和RT，但监听的是LB和RB，你逗我呢"**。
 *
 * evdev 的真实分工（本项目 `KeyCodes` 的键名表也印证了这一点）:
 *
 * | 东西 | 报法 | 键码 |
 * |---|---|---|
 * | **LB** 左肩键 | **按键** | `BTN_TL` = `0x136` |
 * | **RB** 右肩键 | **按键** | `BTN_TR` = `0x137` |
 * | **LT** 左扳机 | **模拟轴** | `ABS_Z`（数字式手柄才用 `BTN_TL2`） |
 * | **RT** 右扳机 | **模拟轴** | `ABS_RZ`（数字式手柄才用 `BTN_TR2`） |
 *
 * `KeyCodes` 里的键名表写得很清楚:
 * `AvailableKey(BTN_TL, "LB", …)` / `AvailableKey(BTN_TL2, "LT", …)`。
 *
 * ⚠️ 早期这里用的是自造伪键码（768/769），现已统一成真实键码
 * `BTN_TL2` / `BTN_TR2` —— 见 `KeyCodes.PSEUDO_KEY_TRIGGER_*` 的说明。
 */
fun gamepadKeyMappings(): List<KeyMapping> = listOf(
    /*
     * ⚠️ 槽位 id 用 **`A_BUTTON`**，不是 `SPACE`。
     *
     * `A_BUTTON` 就是屏幕上那个"A"（横跨两列、在 LT/RT 下面那张卡片），
     * 对应键盘样式里 space 的位置 —— 用户的原话:"A 本身就指代 space"。
     *
     * ⚠️ `SPACE` 那个槽位在 手柄里**默认隐藏**
     * （`showSpaceKey = false`），所以不要往它上面绑东西。
     */
    KeyMapping(
        id = KeyLayout.Id.A_BUTTON,
        inputKeyCodes = listOf(KeyCodes.BTN_SOUTH),
        displayText = "A",
    ),
    /*
     * ⚠️ 这个槽位在游戏里代表 **Shift（潜行）**，而绑的是 **B 键**。
     *
     * 用户的原话:"那个 L3 对应的应该是 shift 键，但是 shift 在我的世界
     * 对应的手柄按键应该是 B 键，这个需要调整"。
     *
     * 基岩版把潜行放在 **B** 上 —— 所以显示 `B`、实际绑 `BTN_EAST`。
     *
     * ⚠️ 槽位 id 仍是键盘样式的 `SHIFT`（位置的语义），
     * 只有"绑哪个键 / 显示什么字"换成手柄的。
     */
    KeyMapping(
        id = "SHIFT",
        inputKeyCodes = listOf(KeyCodes.BTN_EAST),
        displayText = "B",
    ),
    /*
     * ⚠️ **左边是 LT、右边是 RT**。
     *
     * 键位映射的 `id` 沿用键盘样式的 `LMB` / `RMB`
     * （左列那个 id 就是 `LMB`），而手柄上左扳机在左边 ——
     * **屏幕上的位置**才决定用户按得对不对，不是语义。
     */
    KeyMapping(
        id = "LMB",
        inputKeyCodes = listOf(KeyCodes.PSEUDO_KEY_TRIGGER_LEFT),
        displayText = "LT",
    ),
    KeyMapping(
        id = "RMB",
        inputKeyCodes = listOf(KeyCodes.PSEUDO_KEY_TRIGGER_RIGHT),
        displayText = "RT",
    ),
    /*
     * 肩键 —— 默认**隐藏**（`showShoulderButtons = false`），
     * 用户打开"显示肩键"之后才出现在 LT/RT 下面。
     *
     * ⚠️ `BTN_TL` / `BTN_TR` **才是** LB / RB —— 见 [KeyCodes] 的键名表。
     * （扳机那次就是错在这里:把 LT/RT 绑成了这两个。）
     */
    KeyMapping(
        id = KeyLayout.Id.SHOULDER_L,
        inputKeyCodes = listOf(KeyCodes.BTN_TL),
        displayText = "LB",
    ),
    KeyMapping(
        id = KeyLayout.Id.SHOULDER_R,
        inputKeyCodes = listOf(KeyCodes.BTN_TR),
        displayText = "RB",
    ),
)

/**
 * **触屏**样式的默认键位文字。
 *
 * ============================================================
 * ⚠️ 用户指定的那一套（不是照抄手柄）
 * ============================================================
 * 用户的原话:
 *
 * > 默认的键位文字:A 改为 Space，LT 改为 LMB，RT 改成 RMB，
 * > **LB 与 RB 是手柄样式专属的，触屏样式里不应该存在**，B 改为 Shift
 *
 * | 槽位 id | 手柄显示 | **触屏显示** |
 * |---|---|---|
 * | ⚠️ `SPACE` | — | **Space**（触屏用它当空格位） |
 * | `SHIFT` | B | **Shift** |
 * | `LMB` | LT | **LMB** |
 * | `RMB` | RT | **RMB** |
 * | ⚠️ `A_BUTTON` | A | ⚠️ **不用**（见下） |
 * | `SHOULDER_L` / `SHOULDER_R` | LB / RB | ⚠️ **不存在** |
 *
 * ============================================================
 * ⚠️⚠️ 触屏的 Space 用 `SPACE` 槽位，**不用 `A_BUTTON`**
 * ============================================================
 * 用户报的:
 *
 * > 触屏样式**已经默认带一个 Space 组件**了，但是行为栏里还有一个
 * > 「开启 SPACE」是关闭的，**打开又会多一个 SPACE 组件**，
 * > 而且「SPACE 置顶」也是置顶的这个**多余** SPACE 组件
 *
 * ⚠️ 我第一版把 `A_BUTTON` 的显示文字改成 "Space" —— 那是**错的**:
 * 触屏于是有了一个"叫 Space 的 A 键"，而真正的 `SPACE` 槽位成了**多余的长条**，
 * 「显示 SPACE 键」与「SPACE 置顶」都作用在那个多余的东西上。
 *
 * ⚠️ 用户指出的正确做法:
 *
 * > 把现在的「显示 SPACE 键」**改为绑定在现在触屏样式已经默认有的
 * > 这个 Space 组件上**，并让他**默认打开**，而不是删去，
 * > **Space 置顶也用得到啊**
 *
 * ⚠️ 所以触屏**改用 `SPACE` 槽位**，而 `A_BUTTON` 行由
 * `showAButton = false` 关掉（见 `ConfigStore.create`）——
 * 于是"显示 SPACE 键"与"SPACE 置顶"都作用在**同一个**组件上，
 * 与键盘样式完全对齐（那正是用户要的"符合审美"）。
 *
 * ============================================================
 * ⚠️ 为什么槽位 id 仍沿用键盘那套
 * ============================================================
 * 它们是**位置**的标识（见 `KeyLayout.Id`），屏幕上的位置不变 ——
 * 换的只是"那个位置显示什么字"。这样布局代码一行都不用动。
 *
 * ============================================================
 * ⚠️ `inputKeyCodes` 一律留空 —— 触屏不读物理按键
 * ============================================================
 * 它的输入来自屏幕坐标，由"触摸区域"回答"手指按哪里算操作哪个槽位"。
 *
 * ⚠️⚠️ 而**从 [gamepadKeyMappings] 派生**（而不是自己写一份）:
 * 自己写的话，以后手柄那边加槽位或改结构，触屏这份不会跟着变。
 */
fun touchingKeyMappings(): List<KeyMapping> =
    gamepadKeyMappings()
        /*
         * ⚠️ 去掉两类槽位:
         * - 肩键（LB/RB）—— **手柄专属**，用户明确要求触屏不要
         * - `A_BUTTON` —— 触屏的 Space 走 `SPACE` 槽位（见上面那段），
         *   留着它会多出一个"叫 A 的键"，与 Space 重复
         */
        .filter {
            it.id != KeyLayout.Id.SHOULDER_L &&
                it.id != KeyLayout.Id.SHOULDER_R &&
                it.id != KeyLayout.Id.A_BUTTON
        }
        .map { mapping ->
            mapping.copy(
                inputKeyCodes = emptyList(),
                displayText = when (mapping.id) {
                    "SHIFT" -> "Shift"
                    "LMB" -> "LMB"
                    "RMB" -> "RMB"
                    /* ⚠️ 其余原样 —— 加了新槽位时不会静默丢掉它的名字 */
                    else -> mapping.displayText
                },
            )
        } +
        /*
         * ⚠️ `SPACE` 槽位手柄那套里没有（手柄拿 A 当空格位），
         * 所以这里单独补一条 —— 它才是触屏的 Space。
         */
        listOf(
            KeyMapping(
                id = KeyLayout.Id.SPACE,
                /* ⚠️ 触屏不读物理按键，所以不绑键码 */
                inputKeyCodes = emptyList(),
                displayText = "Space",
            ),
        )

/**
 * 内置默认配置。
 *
 * 名称固定为 `Default`：它不可删除，是"配置被删光/数据损坏"时的兜底，
 * 所以名字不跟界面语言走，也不允许用户改（列表页里改名按钮对它禁用）。
 */
/**
 * 空格默认显不显示 —— **按样式区分**。
 *
 * ============================================================
 * ⚠️⚠️ 为什么需要这个函数（一个字段、两种语义）
 * ============================================================
 * [KeyStrokesConfig.showSpaceKey] 在两种样式里含义不同:
 *
 * | 样式 | 含义 | 默认 |
 * |---|---|---|
 * | **键盘样式** | 显不显示空格那一行（v2.6.0 起才有这个开关） | **显示** |
 * | 样式 | `showSpaceKey` 控制什么 | 缺省 |
 * |---|---|---|
 * | keystrokes | 显不显示 **SPACE 槽位** | ✅ **显示** |
 * | **touching** | 显不显示 **SPACE 槽位**（⚠️ 它**就是**触屏的 Space） | ✅ **显示** |
 * | 手柄 | 显不显示 **SPACE 槽位**（与 [KeyStrokesConfig.showAButton] **同一屏幕位置**） | **不显示** |
 *
 * 用户的原话:"key 样式，需要添加'显示 SPACE 键开关'（**默认开启**）"。
 * 以及（触屏）:
 *
 * > 把现在的「显示 SPACE 键」**改为绑定在现在触屏样式已经默认有的
 * > 这个 Space 组件上**，并让他**默认打开**
 *
 * ⚠️ 而字段的默认值**只能有一个**。取 `true` 的话:
 *
 * - 老配置的 JSON 里没有这个键 → 读回来变 `true`
 *   → **手柄老配置凭空多出一行空格，和 A 键重叠**；
 * - 新建的手柄配置也同样是 `true` → 同样重叠。
 *
 * 取 `false` 的话键盘与触屏就不满足"默认开启"。
 *
 * ⚠️ 所以:字段默认值保持 `false`（手柄那边永远安全），
 * **"默认开"由这个函数按样式表达**。
 * 布局、设置页、键位映射过滤都走它，就不会出现"三处各判一次、判断还不一样"。
 *
 * ⚠️ 用户**显式关掉**之后会存下 `false`，而这里仍然返回 `true` ——
 * 那是对的吗？**不对**，所以解码时对"键存在"的情况做了特殊处理:
 * 见 `JsonConfigCodec` 里 `showSpaceKey` 那段（用 `json.has` 区分
 * "没写过"与"写的是 false"）。这个函数只管**缺省**，不管用户的选择。
 */
fun defaultShowSpaceKey(styleId: String): Boolean =
    styleId == StyleId.KEYSTROKES || styleId == StyleId.TOUCHING


/**
 * 内置默认配置。
 *
 * 名称固定为 `Default`：它不可删除，是"配置被删光/数据损坏"时的兜底，
 * 所以名字不跟界面语言走，也不允许用户改（列表页里改名按钮对它禁用）。
 */
fun defaultConfig(): KeyStrokesConfig = KeyStrokesConfig(
    id = DEFAULT_CONFIG_ID,
    name = "Default",
    description = "内置默认配置，不可删除",
    builtIn = true,
    styleId = StyleId.KEYSTROKES,
    /* 键盘样式的空格默认显示 —— 与 [defaultShowSpaceKey] 保持一致 */
    showSpaceKey = defaultShowSpaceKey(StyleId.KEYSTROKES),
)

/*
 * ============================================================
 * CPS 文本模板
 * ============================================================
 */

/**
 * 套用 CPS 模板。
 *
 * @param template 形如 `CPS: (cps)` 或 `(cps) CPS`
 * @param cps      实际 CPS 数值
 * @param placeholder 该模板使用的占位符（模式 1 与其它模式用不同占位符）
 * @param hideWhenZero 为 0 时是否整段隐藏（模式 1 需要，模式 2/3 不需要）
 */
fun formatCpsTemplate(
    template: String,
    cps: Int,
    placeholder: String = CPS_PLACEHOLDER,
    hideWhenZero: Boolean = false,
): String {
    if (hideWhenZero && cps <= 0) return ""

    val value = if (placeholder == CPS_PLACEHOLDER_MODE1) {
        // 模式 1：占位符自带前导空格，写法由用户决定（可以不要空格）
        " $cps"
    } else {
        cps.toString()
    }

    return template.replace(placeholder, value)
}

/**
 * 复制一份配置。
 *
 * 任何"另存为/复制"都必须走这里，确保：
 * - 新 id；
 * - 不再是内置配置（否则会被当成不可删除项）；
 * - 名称带上来源，便于在列表里区分。
 */
fun KeyStrokesConfig.duplicate(newId: String, newName: String = "$name 副本"): KeyStrokesConfig =
    copy(id = newId, name = newName, builtIn = false)

/**
 * 把**参数**重置为默认值，配置的身份保持不变。
 *
 * ============================================================
 * 为什么必须只有这一个实现
 * ============================================================
 * 这件事原本在两个地方各写了一遍：`ConfigStore.resetToDefault` 里一份、
 * 配置编辑页的重置对话框里又内联了一份。两份一定会漂移，实际上就漂了：
 * 编辑页那份**漏了两件事** ——
 *
 * 1. 它写了 `styleId = preset.styleId`，于是"重置参数"会把一个 Live2D 配置
 *    变回按键样式（用户看到的是"重置完样式都变了"）；
 * 2. 它没有重置 [KeyStrokesConfig.live2d]，Live2D 自己的设置根本重置不掉。
 *
 * 现在只有这一个实现，所有调用方都走它。加字段时也只需要在这里加一行。
 *
 * **保留**的身份字段：id、描述、是否内置、样式。
 * **重置**的名称字段：只有内置配置的名称会回到 `Default` ——
 * 它本来就是"出厂状态"的锚点，顶着被改过的名字没有意义。
 *
 * @param preset 默认参数来源，抽成参数是为了测试时能塞别的预设
 */
fun KeyStrokesConfig.resetParamsToDefault(
    preset: KeyStrokesConfig = defaultConfig(),
): KeyStrokesConfig = copy(
    /*
     * 身份字段（id / 描述 / styleId）**故意不列出来**：copy 不写就是保持原样。
     * 这里曾经写着 styleId = preset.styleId —— 见上面第 1 条。
     */
    name = if (builtIn) preset.name else name,
    keySize = preset.keySize,
    keyGap = preset.keyGap,
    scalePercent = preset.scalePercent,
    textScalePercent = preset.textScalePercent,
    cornerRadiusEnabled = preset.cornerRadiusEnabled,
    cornerRadiusPercent = preset.cornerRadiusPercent,
    colors = preset.colors,
    outline = preset.outline,
    shadow = preset.shadow,
    opacity = preset.opacity,
    fontId = preset.fontId,
    animationMode = preset.animationMode,
    animationDurationSec = preset.animationDurationSec,
    showShiftKey = preset.showShiftKey,
    showMouseButtons = preset.showMouseButtons,
    keyMappings = preset.keyMappings,
    live2d = preset.live2d,
    /*
     * ⚠️ 自定义 Key 的**两个整体设置**属于"参数"（不是用户的创作），
     * 所以必须在这里重置 —— 按 `docs/custom-key.md` 的标准:
     * 颜色/缩放/动画 = 参数，重置；只有**组件布局**才算创作。
     *
     * ⚠️ [customOpacityPercent] 之前**漏在这里**了（重置不透明度不生效），
     * 顺手补上 —— 两个字段是同一类东西，只重置一个更没道理。
     */
    customOpacityPercent = preset.customOpacityPercent,
    customTextScalePercent = preset.customTextScalePercent,
    /*
     * ⚠️ **自定义 Key 的组件布局也一起重置**（2026-12-13 用户决定）。
     *
     * 这里原本**故意不列** `custom`，理由是"布局是用户的创作，抹掉等于删成品"，
     * 那时把重置入口单独放在编辑器的「恢复默认布局」按钮上。
     *
     * 但用户的实际判断是：**「重置参数」就该把所有参数都重置** ——
     * 决定重置的人不会只想重置那几个固有参数、却保留一份手摆的布局。
     * 而且那个入口藏在编辑器顶栏里，本身也几乎没人用。
     *
     * 所以：
     * - 编辑器里的「恢复默认布局」**已删除**；
     * - 统一由这里重置，用户在配置编辑页点「重置参数」即可。
     *
     * ⚠️ 加新字段时仍照这个标准判断：它属于这份配置，就列进来。
     */
    custom = preset.custom,
)
