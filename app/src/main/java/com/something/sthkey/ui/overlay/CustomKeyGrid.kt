package com.something.sthkey.ui.overlay



import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import java.util.Calendar
import com.something.sthkey.domain.custom.ClockText
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.something.sthkey.capture.CpsCounter
import com.something.sthkey.capture.MouseMotion
import com.something.sthkey.capture.StickState
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.domain.config.AnimationMode
import com.something.sthkey.domain.config.JoystickStyle
import com.something.sthkey.domain.config.KeyStrokesConfig
import com.something.sthkey.domain.config.ShadowMode
import com.something.sthkey.domain.custom.CustomComponent
import com.something.sthkey.domain.custom.CustomLayout
import com.something.sthkey.domain.custom.CustomLayoutSettings
import com.something.sthkey.domain.custom.FpsText
import com.something.sthkey.domain.custom.JOYSTICK_FOLLOW_DURATION_MAX
import com.something.sthkey.domain.custom.JOYSTICK_FOLLOW_DURATION_MIN
import com.something.sthkey.domain.custom.JoystickComponent
import com.something.sthkey.domain.custom.JoystickFollowMode
import com.something.sthkey.domain.custom.JoystickSource
import com.something.sthkey.domain.custom.keyboardJoystickVector
import com.something.sthkey.domain.custom.KeyComponent
import com.something.sthkey.domain.custom.MediaComponent
import com.something.sthkey.domain.custom.MediaFit
import com.something.sthkey.domain.custom.MediaKind
import com.something.sthkey.domain.custom.MouseJoystickFeel
import com.something.sthkey.domain.custom.mouseJoystickStep
import com.something.sthkey.domain.custom.StickSide
import com.something.sthkey.domain.custom.TextComponent
import com.something.sthkey.domain.custom.TextualComponent
import com.something.sthkey.domain.media.CustomMediaStore
import com.something.sthkey.domain.style.KeyBox
import com.something.sthkey.domain.style.KeyLayout
import com.something.sthkey.domain.style.RippleGeometry
import com.something.sthkey.ui.component.bitmapSpecOf
import com.something.sthkey.ui.component.composeFontFamily
import com.something.sthkey.ui.overlay.gamepad.baseOffset
import com.something.sthkey.ui.overlay.gamepad.JoystickSlot




/**
 * 自定义 Key 的画布渲染（悬浮窗与编辑器/预览**共用同一份**）。
 *
 * ============================================================
 * 为什么只有一份
 * ============================================================
 * "编辑器里看到的"和"悬浮窗上显示出来的"必须逐像素一致，
 * 否则用户排好的版到了屏幕上会错位。所以编辑器不做"看起来差不多"的简化版本，
 * 而是直接调这里的 [CustomKeyCanvas] —— 顶多叠一层选中框与吸附线（在调用方画）。
 *
 * ============================================================
 * 坐标系
 * ============================================================
 * 组件坐标是**基础坐标**（与 [KeyLayout] 同一体系）。这里把每个值乘 [scale]
 * 换成 dp：`scale` 由调用方给出（悬浮窗是 `密度系数 × 整体缩放`，
 * 编辑器还要再乘一个"画布适配屏幕"的倍率）。
 *
 * ============================================================
 * 窗口尺寸 = 内容包围盒，所以内容要**先搬进窗口坐标**
 * ============================================================
 * 组件坐标的原点是**定位区**的左上角，而窗口只覆盖内容的包围盒 ——
 * 两者不是同一个原点（组件可以放在负坐标，也可以离原点很远）。
 *
 * ⚠️ 搬运**不要**在这里手写偏移量，用 [CustomLayout.toWindow]（纯函数、有测试）。
 * 这里曾经用一对 `contentOffsetX/Y` 让调用方自己传，结果符号写反了：
 * 内容被整体推出可视区，屏幕上只剩靠下的一小部分（默认布局里就是那行 CPS 文本），
 * 而编辑器画布里完全正常，极难定位。
 *
 * 现在的分工是：**调用方负责搬，这里只负责画**。
 *
 * - **悬浮窗 / 配置预览**：`CustomLayout.toWindow(components)` 之后再传进来，
 *   并且把 [baseWidth]/[baseHeight] 传成包围盒尺寸 ——
 *   于是根容器正好框住内容，窗口尺寸这个参数才真的起作用；
 * - **编辑器画布**：直接传原始组件（画的就是整个定位区），
 *   [baseWidth]/[baseHeight] 传定位区尺寸。窗口范围是另外用一个框标出来的。
 *
 * 默认值取"包围盒"是给预览与测试省事的：单测里直接传几个组件就能画。
 */
/**
 * 读**容器实际给的空间**，反推出内容该用多大的缩放。
 *
 * ============================================================
 * 为什么不能自己算尺寸（这里踩过一个很难查的坑）
 * ============================================================
 * 原来是 `Modifier.size((baseWidth × scale).dp)` —— 自己算一个尺寸，
 * 然后**指望**容器给得起。窗口尺寸那边也是按同一个公式算的，
 * 所以"纸面上"两边必然相等，怎么核都对。
 *
 * 但实测不是：画布请求 272.1px、只拿到 261.0px（少 11.1px），
 * 而容器在纸面上明明有 273px 可用。于是画布被裁，
 * **只有声明宽度等于画布宽的那两个组件（空格、Shift）显形** ——
 * 表现为"悬浮窗上空格右边短一截"，而预览与编辑页（不受窗口约束）完全正常。
 *
 * 反复推演都得出"应该够"，所以这条路走不通：只要还在"自己算尺寸 +
 * 指望容器配合"，就总有一个我没找到的环节能把那几像素吃掉。
 *
 * 这里改成**反过来**：先问容器给了多少（`BoxWithConstraints`，
 * 它给的是**经过所有约束之后**的真实值），再据此反推缩放。
 * 于是"内容超出容器"在数学上不可能发生 —— 不依赖任何推算准确。
 *
 * 取宽高两个比例的**较小值**，保证两个方向都装得下；两个方向都不至于
 * 溢出，最多是内容比容器略小一点点（肉眼不可见）。
 *
 * @param baseWidth/baseHeight 内容的基础尺寸（自定义 Key 用的是包围盒）
 * @param content 用反推出来的缩放渲染内容
 */
@Composable
fun FittedKeyCanvas(
    baseWidth: Float,
    baseHeight: Float,
    /** 名义缩放（窗口尺寸是按它算的）；只用来兜底与诊断 */
    nominalScale: Float,
    /** 倍率上限，见 [computeFittedScale] 的说明 */
    maxScale: Float = Float.MAX_VALUE,
    /** 内容：拿到**已经反推好的 dp 倍率**，并要求按内容尺寸摆放 */
    content: @Composable BoxScope.(fittedScale: Float) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val pxPerDp = density.density

        // 容器真实可用的像素尺寸
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val availableHeightPx = with(density) { maxHeight.toPx() }

        /*
         * 反推缩放：容器像素 ÷ 基础尺寸。
         *
         * ⚠️ 基础尺寸先取到局部变量：`BoxWithConstraints` 作用域里有
         * 同名的 `maxWidth`/`maxHeight`（Dp 类型），参数名一旦撞上
         * 会出现"operator 修饰符缺失"这种看不懂的报错。
         */
        val contentBaseWidth = baseWidth
        val contentBaseHeight = baseHeight

        val fittedScalePxPerBase = computeFittedScale(
            availableWidthPx = availableWidthPx,
            availableHeightPx = availableHeightPx,
            baseWidth = contentBaseWidth,
            baseHeight = contentBaseHeight,
            maxScale = maxScale,
        )

        /*
         * ⚠️ 换算成 **dp / 基础单位** 才能当 `scale` 用。
         *
         * [computeFittedScale] 给的是像素比（因为容器空间是像素），
         * 而项目里 `scale` 的语义是 dp 比 —— 组件内部还会再乘一次密度。
         * 少除这一次密度的后果是内容被放大到约 3 倍、只看得见一个角。
         */
        val fittedScale = fittedScalePxPerBase / pxPerDp

        CanvasMeasurement.record(
            requestedWidthPx = contentBaseWidth * nominalScale * pxPerDp,
            requestedHeightPx = contentBaseHeight * nominalScale * pxPerDp,
            actualWidthPx = contentBaseWidth * fittedScalePxPerBase,
            actualHeightPx = contentBaseHeight * fittedScalePxPerBase,
            availableWidthPx = availableWidthPx,
            availableHeightPx = availableHeightPx,
        )

        /*
         * ⚠️ 内容必须摆在一个**恰好等于内容尺寸**的盒子里。
         *
         * 调用方拿到的是 `BoxScope`，必须写
         * `.size(baseWidth × fittedScale, …)`；直接 `fillMaxSize()` 的话，
         * 盒子的坐标原点会落在容器左上角，而组件的 `offset` 是相对
         * 画布原点算的 —— 结果是所有组件整体偏移（"全错位"）。
         *
         * 想居中就把这个盒子 `align(Alignment.Center)`，
         * 而不是把容器本身居中。
         */
        content(fittedScale)
    }
}

/**
 * 按容器可用空间反推内容缩放 —— [FittedKeyCanvas] 的全部算法。
 *
 * ============================================================
 * ⚠️ 返回的是"像素 / 基础单位"，**不是** dp / 基础单位
 * ============================================================
 * 这一步很容易搞错（我就在这里把界面放大到只看得见一个角）：
 * 容器给的空间是**像素**，所以算出来的比例是**像素比**。
 * 而整个项目里 `scale` 这个参数的语义是 **dp / 基础单位**
 * （调用点一律写成 `factor * uiScale(...)`，其中 `factor = 1/密度`），
 * 组件内部还要再乘一次密度才是像素。
 *
 * 所以调用方**必须**再除以密度才能把它当成 `scale` 用。
 * 两套单位混用的表现是：内容被放大到密度的倍数（约 3 倍），
 * 严重溢出窗口 —— 而这看起来像"布局全乱了"，很难联想到单位问题。
 *
 * 提成纯函数是为了能写测试：那条性质（内容绝不超出容器）
 * 必须被钉住，而它恰恰是"空格被裁"那个 bug 的正解。
 * 放在 composable 里就只能靠肉眼看，等于没保证。
 *
 * @param availableWidthPx/availableHeightPx 容器**真实**给的空间（像素）
 * @param baseWidth/baseHeight 内容的基础尺寸（自定义 Key 用包围盒）
 * @return 像素 / 基础单位；容器或内容尺寸无效时返回 0（调用方据此不画内容，
 *   而不是拿 `Infinity`/`NaN` 去布局 —— 那会让整个界面消失）
 */
fun computeFittedScale(
    availableWidthPx: Float,
    availableHeightPx: Float,
    baseWidth: Float,
    baseHeight: Float,
    /**
     * 倍率上限。
     *
     * 悬浮窗传 [Float.MAX_VALUE]（容器给多少就用多少，它本来就是为了
     * 装下内容而开的窗口）；**配置编辑页的缩略图必须传上限**，
     * 因为它有一条"只缩小、不放大"的规则（`fit` 里的 `1f`）——
     * 不留上限时内容会被撑满预览框，看起来就是"预览突然变大了"。
     */
    maxScale: Float = Float.MAX_VALUE,
): Float {
    if (baseWidth <= 0f || baseHeight <= 0f) return 0f
    if (availableWidthPx <= 0f || availableHeightPx <= 0f) return 0f

    /*
     * 取宽高两个比例的**较小值**。
     *
     * 用较大的那个会让其中一个方向溢出 —— 而溢出的那个方向
     * 正好是"最长的那一行/那一列"贴边的组件，被裁掉一截，
     * 其它组件却毫发无损。这正是"只有空格和 Shift 短一截"的成因，
     * 所以这里必须保证两个方向都装得下。
     */
    val fitted = minOf(
        availableWidthPx / baseWidth,
        availableHeightPx / baseHeight,
    )

    // 上限也要防呆：上限本身为负或 0 时不要返回 0（那会让内容消失）
    return if (maxScale > 0f) minOf(fitted, maxScale) else fitted
}

/**
 * 自定义 Key 画布。
 *
 * @param scale 名义缩放（窗口尺寸按它算）。**实际渲染用的是反推值** ——
 *   见 [FittedKeyCanvas]。两者通常只差千分之几。
 */
@Composable
fun CustomKeyCanvas(
    settings: CustomLayoutSettings,
    pressedCodes: Set<Int>,
    scale: Float,
    modifier: Modifier = Modifier,
    cpsBySlot: Map<String, Int> = emptyMap(),
    /**
     * 当前帧率（`(fps)` 占位符用）;`null` = 读不到 → 渲染成 `N/A`。
     *
     * ⚠️ 预览传固定 120，只有悬浮窗才传实时值 —— 与 `(cps)` 预览显示 0 同一个思路。
     */
    fps: Double? = null,
    /**
     * 帧率对应的采样序号:占位符里的随机偏移按它派生。
     *
     * ⚠️ 不传的话每次重组（按一下按键就会重组）都会重抽偏移，
     * 表现就是"按键盘刷新帧率"（用户反馈）。
     */
    fpsSeed: Long = 0L,
    slotIdOf: (Int) -> String? = { null },
    /**
     * 时间占位符 `(HH)` / `(mm)` / `(ss)` 的**预览**时刻（毫秒）。
     *
     * ============================================================
     * ⚠️ 预览必须传固定值，和 `(fps)` 预览固定 120 是同一个思路
     * ============================================================
     * 预览（配置卡片缩略图、编辑器画布）里时间**不该动** ——
     * 秒针每秒跳一下会让预览不停地重排，看着也晃眼。
     *
     * 传 `null` = **实时**（悬浮窗用），会按秒刷新；
     * 传具体值 = **固定**，不启动计时器。
     *
     * ⚠️ 预览固定成 `12:34:56`（见 [CLOCK_PREVIEW_MILLIS]）——
     * 三个数字各不相同，用户一眼能看出哪个占位符对应哪个位置。
     */
    clockPreviewMillis: Long? = null,
    /** 根容器尺寸（基础坐标）；默认 = 包围盒。传定位区尺寸就是整个定位区 */
    baseWidth: Float = CustomLayout.bounds(settings.components).width,
    baseHeight: Float = CustomLayout.bounds(settings.components).height,
    /**
     * 是否按容器实际空间自适应（悬浮窗/预览这类"有真实容器"的场合）。
     *
     * 编辑器的画布**不能**自适应：它画的是固定 600×600 的定位区，
     * 内容尺寸必须与滑块刻度严格对应，跟着容器伸缩的话
     * "拖动组件"和"看到的位移"就对不上了。
     */
    fitToContainer: Boolean = false,
    /**
     * 媒体组件是否**静态预览**（不播动图/视频）。
     *
     * ⚠️ 编辑器画布与配置预览都传 true —— 用户的原话:
     * > 预览就跟相册软件差不多…… 视频动图这些，预览静态就好，不要动态
     *
     * 悬浮窗里传 false（真播）。
     */
    staticMedia: Boolean = false,
    /**
     * 自适应时的倍率上限。
     *
     * 悬浮窗不设上限（容器给多少就用多少）；**配置编辑页的缩略图要传**，
     * 因为它有一条"只缩小、不放大"的规则 —— 不留上限时内容会被撑满预览框。
     */
    maxFitScale: Float = Float.MAX_VALUE,
    /**
     * **整体不透明度**（0..1）。
     *
     * ============================================================
     * ⚠️ 只对自定义 Key 样式生效，而且只影响"画出来的东西"
     * ============================================================
     * 用户的原话:"自定义 key 的配置编辑页加一个不透明度调整（控制整体不透明度）"。
     *
     * ⚠️ 作用点是**画布里的内容**（按键与文字），不是窗口本身 ——
     * 窗口级 alpha 看起来一样，但那会连窗口的触摸/合成一起改，
     * 而且换样式时不好解释。内容级只影响眼睛看到的东西。
     *
     * ⚠️ 用 [Modifier.graphicsLayer] 而不是把 alpha 逐个乘进每个组件的颜色:
     * 后者要给"组件底色 / 文字色 / 描边色 / 阴影色 / CPS 文字"每一处都乘一遍，
     * 漏一处就会出现"调了不透明度，但某个东西不跟着淡"。而且描边与阴影
     * **叠加**的地方会重复相乘，比别处更淡。
     *
     * ⚠️ `alpha >= 1` 时**不挂这个 modifier** —— 绝大多数配置都是 100%，
     * 不必为它们多开一层离屏合成。
     */
    overallAlpha: Float = 1f,

    /**
     * **整体字符缩放**（百分比，100 = 不缩放）。
     *
     * ⚠️ 它与组件自己的 `textScalePercent` 是**两层，相乘** ——
     * 精确的换算在 `CustomLayout.textSize(组件, 整体)` 里（纯函数、有单测）。
     *
     * ⚠️ 只影响**文字**，不动组件的位置与尺寸 ——
     * 键帽方块还是原来那么大，字大了会溢出方块（那是用户自己调的结果）。
     */
    overallTextScalePercent: Int = 100,
    /**
     * 摇杆数据（左右两个轴的当前值）。
     *
     * ⚠️ 默认全 0 = **摇杆居中**。编辑器画布与配置预览都走这个默认值 ——
     * 它们没有真实手柄数据源，而且用户的原话是
     * "纯静态就行了"（与 Key 组件的按下动画一样，编辑器不演示动效）。
     *
     * 悬浮窗则传真实数据（见 `OverlayContent`）。
     */
    sticks: StickState = StickState(),
    /**
     * 这个窗口的**鼠标位移流**（只给「摇杆-鼠标」组件用）。
     *
     * ============================================================
     * ⚠️ 默认 `null` = 没有鼠标数据源 → 鼠标摇杆画成居中静止
     * ============================================================
     * 编辑器画布与配置预览都走默认值 —— 与 [sticks] 同一个取舍
     * （用户要求编辑器画布"纯静态就行了"）。
     *
     * ⚠️ 悬浮窗**必须传**，否则「摇杆-鼠标」加进去就是死的
     * （一个永远居中的摇杆，看起来像坏了）。
     */
    mouseMotion: MouseMotion? = null,
    /**
     * 触屏的读数（摇杆向量 + 被按住的区域 id）。
     *
     * ⚠️ 默认 `null` = 没有触摸数据源 —— 与 [sticks] / [mouseMotion]
     * 同一个取舍:编辑器画布与配置预览**不传**（用户要求"纯静态"）。
     *
     * ⚠️ 悬浮窗**必须传**，否则:
     *
     * | 组件 | 不传的表现 |
     * |---|---|
     * | 摇杆-触屏 | 永远居中（像坏了） |
     * | 带触摸区域的按键 / 文本 | **按了没反应** |
     *
     * ⚠️ 用 [TouchInputState] 而不是直接暴露 `TouchFrameTracker.Snapshot`:
     * 那个类是 `internal`（它与 native 协议强绑定），而本函数是 `public` ——
     * 直接收它在 Kotlin 里编译不过（"public 函数暴露了 internal 类型"）。
     * 而把 tracker 改成 public 会**级联**要求 `TouchNativeProtocol` 也公开。
     */
    touchInput: TouchInputState? = null,
    /**
     * **触摸区域**那一路的 CPS（组件 id → 因区域被按到而累计的次数）。
     *
     * ⚠️ 触摸区域**没有键码**，走不了 `键码 → 槽位 → 计数` 那条路
     * （见 `CustomLayout.cpsAt`），所以它**另开一路**。
     *
     * ⚠️ 默认 `{ 0 }` = 没有触摸贡献 —— 编辑器画布与配置预览都走它。
     */
    touchCpsOf: (String) -> Int = { 0 },
) {
    /*
     * ============================================================
     * 时间占位符 `(HH)` / `(mm)` / `(ss)` 的驱动（2026-12-12）
     * ============================================================
     * ⚠️ **只在配置里真的出现时间占位符时才起计时器**。
     *
     * 否则每个悬浮窗都会每秒重组一次 —— 虽然单次开销不大，
     * 但"没有时间的配置也在跳"是纯浪费（尤其多开悬浮窗 + Live2D 时）。
     *
     * 判断依据是组件的文字（`primaryTextOf`），与渲染层用的是**同一份文字**。
     *
     * ⚠️ 预览传了 [clockPreviewMillis] 时**用固定值、不起计时器** ——
     * 与 `(fps)` 预览固定 120 完全同一个思路。
     */
    val clockMillis = clockPreviewMillis ?: rememberClockMillis(
        enabled = settings.components.any { ClockText.hasPlaceholder(CustomLayout.primaryTextOf(it)) },
    )

    /*
     * 整体不透明度。
     *
     * ============================================================
     * ⚠️⚠️ 必须挂在"尺寸等于整块画布"的那个节点上
     * ============================================================
     * `graphicsLayer` 一旦挂上就**多了一层离屏合成**，而这一层是按节点
     * 自己的布局边界裁剪的。之前的写法是套在内容外面一个**没有 size 的**
     * `Box`:那个 Box 会缩到"最大的那个组件"那么大 ——
     * 组件之间的相对位置是用 `offset` 摆的，**不计入**父容器的测量尺寸。
     *
     * 结果就是:alpha = 100% 时没有这一层，画出去多少都看得见；
     * 一旦调到 99% 以下，整块内容会在那一层边界处被**裁掉一大半**。
     * 用户报的「不透明度拉到 100% 以下，下面一大半就被裁剪」正是这个。
     *
     * ⚠️ 所以现在把 alpha 挂在**外层那个 `size(baseWidth, baseHeight)` 的 Box**
     * 上（悬浮窗里就是整个窗口），界外还额外 `clip = false` ——
     * 文字阴影/描边会稍微画出画布，别把它们也裁了。
     */
    val alphaLayer = if (overallAlpha < 1f) {
        Modifier.graphicsLayer {
            alpha = overallAlpha.coerceIn(0f, 1f)
            clip = false
        }
    } else {
        Modifier
    }

    if (!fitToContainer) {
        /*
         * ⚠️⚠️ **尺寸必须夹住**（2026-12-12 崩溃修复）
         * ============================================================
         * 崩溃栈：`IllegalArgumentException: Can't represent a width of 32767
         * and height of 32767 in Constraints`。
         *
         * `32767` 是 Compose `Constraints` 的硬上限（`Short.MAX_VALUE`）。
         * 之前这里直接 `size((baseWidth * scale).dp, …)`，没有任何校验 ——
         * 而 `scale = fitScale * zoom`，两者**各自**被夹到 `MAX_ZOOM = 6f`，
         * **乘积最大 36 倍**。内容包围盒稍大一点（组件多、或坐标摆得开），
         * `baseWidth × 36` 就突破 32767，于是崩溃。
         *
         * ⚠️ 夹的是**最终的 dp 值**，不是 scale：上限取决于画布的绝对尺寸
         * （`baseWidth` 本身多大），光夹倍率没有意义。
         */
        val safeW = clampedCanvasSide(baseWidth * scale)
        val safeH = clampedCanvasSide(baseHeight * scale)
        CanvasMeasurement.recordExact(
            widthPx = safeW * LocalDensity.current.density,
            heightPx = safeH * LocalDensity.current.density,
        )
        Box(
            modifier = modifier
                .size(safeW.dp, safeH.dp)
                .then(alphaLayer),
        ) {
            CustomKeyCanvasContent(
                settings,
                pressedCodes,
                scale,
                cpsBySlot,
                fps,
                fpsSeed,
                clockMillis,
                slotIdOf,
                sticks,
                mouseMotion,
                touchInput,
                touchCpsOf,
                overallTextScalePercent,
                staticMedia,
            )
        }
        return
    }

    FittedKeyCanvas(
        baseWidth = baseWidth,
        baseHeight = baseHeight,
        nominalScale = scale,
        maxScale = maxFitScale,
    ) { fittedScale ->
        /*
         * 盒子**恰好等于内容尺寸**，再用 align 把自己摆在容器中间。
         *
         * 中心对齐的是这个盒子，盒子内部的坐标原点仍是内容的左上角 ——
         * 组件坐标不会被改动。（写成 `fillMaxSize() + contentAlignment`
         * 会让坐标原点跑到容器中心，全部组件一起偏，见上面那段说明。）
         */
        Box(
            modifier = modifier
                .size(
                    (baseWidth * fittedScale).dp,
                    (baseHeight * fittedScale).dp,
                )
                .align(Alignment.Center)
                .then(alphaLayer),
        ) {
            CustomKeyCanvasContent(
                settings,
                pressedCodes,
                fittedScale,
                cpsBySlot,
                fps,
                fpsSeed,
                clockMillis,
                slotIdOf,
                sticks,
                mouseMotion,
                touchInput,
                touchCpsOf,
                overallTextScalePercent,
                staticMedia,
            )
        }
    }
}

/** 画布里逐个摆组件；尺寸由外层决定（自适应或固定） */
@Composable
private fun CustomKeyCanvasContent(
    settings: CustomLayoutSettings,
    pressedCodes: Set<Int>,
    scale: Float,
    cpsBySlot: Map<String, Int>,
    fps: Double?,
    fpsSeed: Long,
    /** 时间占位符 `(HH)` / `(mm)` / `(ss)` 用的当前时刻（毫秒） */
    clockMillis: Long,
    slotIdOf: (Int) -> String?,
    sticks: StickState,
    mouseMotion: MouseMotion?,
    /** 触屏的读数（摇杆向量 + 被按住的区域 id）；`null` = 没有触摸数据源 */
    touchInput: TouchInputState?,
    /** ⚠️ 触摸区域那一路的 CPS，见 [CustomKeyCanvas] 的说明 */
    touchCpsOf: (String) -> Int,
    /** ⚠️ 整体字符缩放（百分比），见 [CustomKeyCanvas] 的说明 */
    overallTextScalePercent: Int,
    /** 媒体组件是否静态预览（见 [CustomKeyCanvas] 的同名参数） */
    staticMedia: Boolean = false,
) {
    /*
     * ============================================================
     * ⚠️ **顺序遍历：字段靠前 = 图层高**（2026-12-13 图层功能）
     * ============================================================
     * Compose 的 `Box` 是**后添加的绘制在上层** —— 所以
     * **索引最大的那个最后画、盖在最上面**。
     *
     * 反过来看就是：
     * - **字段索引 0（最靠前）→ 最先画 → 图层最低**
     * - **字段末尾 → 最后画 → 图层最高**
     *
     * ⚠️ 这个顺序**不改**（用户要求"配置字段不动"）。
     * 图层面板显示时用 `asReversed()` 把它翻成"上高下低"的直觉顺序，
     * 见 `LayerPanel` 的说明。
     *
     * ⚠️ 隐藏的组件直接跳过：画布上不画，悬浮窗自然也看不到。
     */
    settings.components.forEach { component ->
        /*
         * ⚠️⚠️ **隐藏的组件直接跳过**（图层功能）。
         *
         * 画布（编辑器）与悬浮窗走的是**同一个** [CustomKeyCanvas]，
         * 所以在这里跳过，两边就一起生效了 —— 不需要各自判断。
         *
         * ⚠️ 窗口尺寸那边由 `CustomLayout.bounds()` 单独排除，
         * 两者必须一致，否则会出现"画布上看得见、窗口却按隐藏算"的错位。
         */
        if (component.hidden) return@forEach
        /*
         * ⚠️ 摇杆**走另一条渲染路径**（[JoystickSlot]）。
         *
         * 它与按键/文本不是同一类东西:按键是"一个带圆角的方块 + 文字"，
         * 摇杆是"方框底盘 + 盘内的圆 + 摇杆帽"三层，而且它要的是
         * [JoystickStyle] 而不是 [ComponentStyle]。
         *
         * 硬塞进下面那个函数的话，里面每一步都要 `if (是摇杆)` 分一次叉 ——
         * 那种写法改一处漏一处，而"摇杆画成了方块"是很容易漏掉的一种。
         */
        if (component is JoystickComponent) {
            JoystickComponentView(
                component = component,
                scale = scale,
                sticks = sticks,
                /*
                 * ⚠️ 键盘摇杆要读当前按住了哪些键 —— 与按键组件 `isPressed`
                 * 用的是**同一份** `pressedCodes`，所以"按 W 时 W 键帽亮、
                 * 摇杆-键盘也指向上"天然同步，不需要第二条数据通道。
                 */
                pressedCodes = pressedCodes,
                mouseMotion = mouseMotion,
                touchInput = touchInput,
            )
            return@forEach
        }

        /*
         * ⚠️ 媒体组件（图片/动图/视频）走**独立分支**。
         *
         * 下面那句 `component as TextualComponent` 是**刻意**的收窄
         * （见那里的注释）—— 媒体组件不在这里分派就会抛
         * ClassCastException，加一个图片组件就能让悬浮窗崩。
         */
        if (component is MediaComponent) {
            MediaComponentView(
                component = component,
                scale = scale,
                staticPreview = staticMedia,
            )
            return@forEach
        }

        CustomComponentView(
            /*
             * ⚠️ **必须显式收窄**。上面 `if (component is JoystickComponent) { …; return@forEach }`
             * 只是逻辑上"剩下的都是文字组件" —— Kotlin 的智能转换**跨不过**
             * `forEach` 的 lambda 边界（那是另一次调用），所以这里要自己写。
             *
             * 收窄到 [TextualComponent] 而不是留成 `CustomComponent`:
             * 万一以后加了第四种**没有文字**的组件、又忘了在上面分派，
             * 这里会**抛类型转换异常**（一眼能看出来），
             * 而不是把那个组件当成文本画成一个方块。
             */
            component = component as TextualComponent,
            pressed = component.isPressed(pressedCodes, touchInput),
            scale = scale,
            cpsBySlot = cpsBySlot,
            fps = fps,
            fpsSeed = fpsSeed,
            clockMillis = clockMillis,
            slotIdOf = slotIdOf,
            touchCpsOf = touchCpsOf,
            overallTextScalePercent = overallTextScalePercent,
        )
    }
}

/**
 * 组件这一刻是否"按下"。
 *
 * ============================================================
 * ⚠️⚠️ 两条并列的路，取并集
 * ============================================================
 * | 来源 | 判据 |
 * |---|---|
 * | **物理键** | `inputKeyCodes` 里有键按下 |
 * | **触摸区域** | 组件被一块**绑定了它**的区域按到（方向匹配） |
 *
 * ⚠️ "哪块区域绑了它"由**配置级的区域列表**回答（见 `CustomTouchRegion`），
 * 调用方把它算成 [TouchInputState.pressedComponentIds] 之后传进来 ——
 * **渲染层不认识区域列表**。
 *
 * ⚠️ 所以这里只问 [TouchInputState.pressedComponentIds]。
 *
 * ============================================================
 * ⚠️⚠️ 文本组件**不参与"亮不亮"**
 * ============================================================
 * 用户的原话:
 *
 * > 首先文本组件，**你不能亮啊**，你让他亮干什么
 *
 * ⚠️ 他说得对。文本组件"被按到"的**唯一**含义是**CPS 加一次**
 * （由 `OverlayContent` 那边的边沿计数做），而它没有键帽、
 * 没有按下动画 —— 让 `isPressed` 返回 `true` 只会让**键帽底色**
 * 按下去变一下色，那是个谁也没要的效果。
 */
private fun CustomComponent.isPressed(
    pressedCodes: Set<Int>,
    touchInput: TouchInputState?,
): Boolean = when (this) {
    is KeyComponent -> inputKeyCodes.any { it in pressedCodes } ||
        inputCombos.any { combo -> combo.isNotEmpty() && combo.all { it in pressedCodes } } ||
        touchInput?.pressedComponentIds?.contains(id) == true

    /* ⚠️ 文本组件**不亮** —— 它的绑定只用来让 CPS 加（见上面那段说明） */
    is TextComponent -> false

    /* 摇杆上报的是**轴**，"按下"对它没有意义 */
    is JoystickComponent -> false

    /* 媒体组件没有"按下" —— 它只是画在上面 */
    is MediaComponent -> false
}

/**
 * 触屏这一刻的读数 —— **画布层看到的形状**。
 *
 * ============================================================
 * ⚠️ 为什么要有这个类型（而不是直接用 `TouchFrameTracker.Snapshot`）
 * ============================================================
 * [CustomKeyCanvas] 是 `public`，而 `TouchFrameTracker` 是 `internal`
 * （它与 native 协议强绑定）—— Kotlin **不允许** public 函数暴露
 * internal 类型。而把 tracker 改成 public 会**级联**要求
 * `TouchNativeProtocol` 也公开，那是把采集层的内部形状泄漏到 UI 层。
 *
 * ⚠️ 坐标系:X 右为正、**Y 下为正**（屏幕坐标），与 [StickState] 一致。
 */
data class TouchInputState(
    /**
     * **每个组件的移动摇杆向量**（组件 id → 向量）。
     *
     * ============================================================
     * ⚠️⚠️ 为什么键是**组件 id**，而不是区域 id
     * ============================================================
     * 渲染层要回答的是"**这个摇杆组件**该画成什么姿势" ——
     * 而它吃哪块区域由**绑定**决定（见 `CustomTouchRegion.bindings`）。
     *
     * ⚠️ 所以这里由调用方把"区域 → 它绑定的组件"**翻过来**:
     * 一块轮盘区域绑了哪个摇杆组件，就给它算一份向量。
     * 渲染层因此**不需要认识区域**（它只管画组件）。
     */
    val moveByComponent: Map<String, Pair<Float, Float>> = emptyMap(),
    /** 视角摇杆值（`-1..1`，**不回中**） */
    val camera: Pair<Float, Float> = 0f to 0f,
    /**
     * 这一刻**被按到**的组件 id。
     *
     * ⚠️ 是**组件** —— 一条绑定就是"某块区域 → 某个组件"，
     * 被按到时该组件就是要亮（或加 CPS）的那个。
     *
     * ⚠️ 调用方**已经按方向过滤过**（见 `touchPressedComponents`）:
     * 一块轮盘区域绑了"前/后/左/右"四个组件时，这里只会有当前方向对应的那个。
     * 所以渲染与 CPS 两处用的是**同一个判据**，不会出现"亮了但没计数"。
     */
    val pressedComponentIds: Set<String> = emptySet(),
    /**
     * **每块区域**这一刻的向量（区域 id → 向量）。
     *
     * ⚠️ 只有"带方向的绑定"要用它 —— 判"摇杆朝哪个方向"必须按
     * **那块区域自己的中心**算（同一个手指、两块区域，方向可能相反）。
     */
    val moveByRegion: Map<String, Pair<Float, Float>> = emptyMap(),
)

/**
 * 画一个摇杆组件。
 *
 * ============================================================
 * ⚠️ 渲染完全复用 [JoystickSlot]（「标准」样式（手柄）那个）
 * ============================================================
 * 用户的原话是"配置项要与'标准'样式（手柄）相同" —— 既然配置项相同，
 * **渲染也必须同一份实现**。各写一遍的话，改了一边忘了另一边，
 * 同一个摇杆在两个样式下就会长得不一样（而那种差异很难说清谁才是对的）。
 *
 * ⚠️ 坐标换算:组件的 [CustomComponent.x] 是**边框左上角**，
 * 而 [JoystickSlot] 要的是一个 `KeyBox`（它内部从 `box.width` 取边长、
 * 从 `box.centerX` / `box.topY` 定位）。这里把左上角换算成中心。
 *
 * ⚠️ `sizeScale` 不在这里乘 —— 由调用方算进边长（见 [JoystickSlot] 的说明），
 * 否则会平方。
 */
@Composable
private fun JoystickComponentView(
    component: JoystickComponent,
    scale: Float,
    sticks: StickState,
    pressedCodes: Set<Int>,
    mouseMotion: MouseMotion?,
    /** ⚠️ 「摇杆-触屏」要用它；其余三种摇杆不看 */
    touchInput: TouchInputState?,
) {
    /*
     * 边长取组件宽高里**较小**的那个:摇杆的三层几何（圆角、内圆半径、
     * 帽能走多远）都按"边长"推，宽高不等会让内圆变成椭圆。
     * 属性面板里宽高是两个独立滑块，所以用户是可能把它们调成不等的。
     */
    val side = minOf(component.width, component.height) * component.joystick.sizeScale

    val box = KeyBox(
        slotId = component.id,
        label = "",
        codes = emptyList(),
        centerX = component.x + component.width / 2f,
        topY = component.y + (component.height - side) / 2f,
        width = side,
        height = side,
    )

    val style = effectiveJoystickStyle(component)

    /*
     * ============================================================
     * ⚠️⚠️ 这里就是"三层分离"的第二层入口
     * ============================================================
     * 三种摇杆**只在这里分叉**，往下（[JoystickSlot] → [Joystick] 的弹簧）
     * 完全共用同一套渲染 —— 用户的原话:"渲染 UI 这一块要考虑怎么写"，
     * 而答案是**基本不用写**，因为 [JoystickSlot] 只吃 `(x, y)`。
     *
     * ⚠️ 坐标系:X 右为正、**Y 下为正**（屏幕坐标），与
     * [com.something.sthkey.capture.StickState] 一致 —— 见
     * `JoystickInput.kt` 文件头那段（那里记着一次"两个摇杆 Y 都反了"的翻车）。
     */
    val (x, y) = when (component.source) {
        JoystickSource.GAMEPAD -> {
            /*
             * ⚠️ 哪一边由组件自己的 `side` 决定 —— **不看**「标准」样式那个
             * "摇杆互换"开关:自定义画布上可以同时放好几个摇杆，
             * 一个全局开关会让它们一起翻，而且和组件上写的"左/右"矛盾。
             */
            val (rawX, rawY) = when (component.side) {
                StickSide.LEFT -> sticks.lx to sticks.ly
                StickSide.RIGHT -> sticks.rx to sticks.ry
            }
            /*
             * 死区与灵敏度与「标准」样式一样，在渲染前做一次
             * （见 [JoystickStyle.displayValue]）。
             *
             * ⚠️ **只有手柄摇杆走这一步**:那两个参数是给会漂移的连续轴用的，
             * 键盘的八段式没有死区可言，鼠标那边用的是它自己的灵敏度。
             */
            style.displayValue(rawX) to style.displayValue(rawY)
        }

        JoystickSource.KEYBOARD -> {
            /*
             * ⚠️ **键位来自组件自己的映射**（`inputKeyCodes`），不写死 WASD ——
             * 用户的原话:"因为这**不能写死**，有的用户可能会用别的按键"。
             *
             * ⚠️⚠️ **这里只算目标，不做动画** —— 位置的计算全部在
             * [Joystick] 的帧循环里（见它的 `linearDurationMs` 参数）。
             *
             * 用户的原话:
             *
             * > 这回有反应了但是**一卡一卡的**，说明你还是踩了之前的坑，
             * > 你应该**参照手柄摇杆的渲染方式**，只有动画自己写
             *
             * ⚠️ 我上一版**在这个组合阶段算位置并写 State**，于是 Compose
             * 每帧都要"再组合一次才安定" —— 那就是"一卡一卡"的来源。
             * 现在这里只剩**纯计算、零 State**（与手柄摇杆算 `targetX` 一样），
             * 平滑交给弹簧、常规交给帧循环里的线性跟随。
             */
            keyboardJoystickVector(
                pressedCodes = pressedCodes,
                keys = component.inputKeyCodes,
                threshold = component.keyboardFeel.threshold,
            )
        }

        JoystickSource.MOUSE -> {
            /*
             * ⚠️ **纯累加**（[rememberMouseJoystickOffset]）—— 鼠标停下后目标
             * 停在原地，**没有回中**。
             *
             * ⚠️ 回中已按用户要求删除:
             *
             * > 算了，我们还是不做回中了，清理一下吧，回中等有精力再做
             *
             * ⚠️ 它试了四版都没做稳，最后一版让摇杆**彻底不动** ——
             * 完整原因见 [rememberMouseJoystickOffset] 的说明
             * （一句话:回中需要跨重组存活的帧循环，而那不是 Compose effect
             * 能保证的事）。
             *
             * ⚠️ 帽子的**平滑没有丢** —— 那是外层 [JoystickSlot] 的弹簧在做。
             */
            rememberMouseJoystickOffset(component.id, component.mouseFeel, mouseMotion)
        }

        /*
         * ============================================================
         * 触屏摇杆
         * ============================================================
         * ⚠️ **移动 / 视角靠 `side` 分**（见 `JoystickSource.TOUCH`）:
         *
         * | `side` | 读数 |
         * |---|---|
         * | 左（**移动**） | `move` 向量 —— 只吃**触摸区域**里的触摸 |
         * | 右（**视角**） | `camera` —— 吃**全屏**滑动，不回中 |
         *
         * ⚠️ **不加死区/灵敏度** —— 那两步已经在 `TouchInput` 里做过了
         * （`moveVector` / `accumulateCamera`）。这里再做一遍会**做两遍**，
         * 表现是"设置里填的值和实际手感对不上"。
         * 这与 `TouchContent`（触屏样式那条路）的注释是同一件事。
         *
         * ⚠️ 没有触摸数据源时（编辑器画布）退回 `0` —— 摇杆居中，
         * 与其它三种摇杆"纯静态"的取舍一致。
         *
         * ⚠️⚠️ 移动摇杆取的是**它自己那块区域**的向量
         * （`moveByComponent[component.id]`）—— 不是某个全局的"移动向量"。
         *
         * | 情况 | 表现 |
         * |---|---|
         * | 手指**在它自己的区域里** | 跟着手指偏 |
         * | 手指在别处（比如别的组件的区域） | ⚠️ **居中不动**（那是别人那块区域的） |
         * | 还没配区域 | 永远居中（要去点「编辑触摸区域」） |
         *
         * ⚠️ 我第一版用的是全局 `move`，而它只由**轮盘槽位**产生 ——
         * 自定义布局里没有那个槽位，于是触屏摇杆**怎么划都不动**
         * （与"按键带方向不亮"是同一个根因）。
         */
        JoystickSource.TOUCH -> {
            val snapshot = touchInput
            if (component.side == StickSide.LEFT) {
                snapshot?.moveByComponent?.get(component.id) ?: (0f to 0f)
            } else {
                snapshot?.camera ?: (0f to 0f)
            }
        }
    }

    JoystickSlot(
        x = x,
        y = y,
        box = box,
        scale = scale,
        style = style,
        /*
         * ⚠️⚠️ **必须传 modifier 定位** —— [JoystickSlot] 不用 `box.centerX` /
         * `box.topY` 摆自己，它靠这个 `modifier`。不传就永远画在画布原点 (0,0)。
         *
         * 这个坑的实际表现是:"移动摇杆组件时只有参考线方框在动，
         * 画布上的摇杆还在原处，悬浮窗也一样"。因为**参考线框是编辑器
         * 单独画的**（按组件的 x/y），而摇杆是这里画的 —— 一个动了、一个没动。
         *
         * ⚠️ 与 [com.something.sthkey.ui.overlay.gamepad.GamepadContent] 里
         * 那个调用**逐字相同**（`left = centerX - width / 2`），
         * 因为两边渲染的是同一个组件、必须落在同一个位置。
         *
         * ⚠️ 摇杆比组件边框小（`sizeScale < 1`）时，用 `(height - side) / 2`
         * 让它**在框内居中** —— 与 `box.topY` 的算法一致，不要各写一份。
         */
        modifier = Modifier.baseOffset(
            left = component.x + (component.width - side) / 2f,
            top = component.y + (component.height - side) / 2f,
            scale = scale,
        ),
        /*
         * ⚠️⚠️ **常规模式的动画在这里生效** —— 位置由 [Joystick] 的帧循环
         * 按这个时长**线性插值**算出来；`0` = 走弹簧（平滑模式 / 手柄 / 鼠标）。
         *
         * 用户的原话:"你应该参照手柄摇杆的渲染方式，**只有动画自己写**"。
         * ⚠️ 所以这里只传一个数 —— **渲染路径一个字都没改**。
         */
        linearDurationMs = linearDurationMsOf(component),
    )
}

/**
 * 这个组件要不要走**线性跟随**，以及走多久。
 *
 * ⚠️ 只有「摇杆-键盘」+「常规」模式才有值；其余一律 `0`（= 弹簧）:
 *
 * | 组件 | 值 |
 * |---|---|
 * | 摇杆-键盘 · 常规 | `keyboardFeel.durationMs` |
 * | 摇杆-键盘 · 平滑 | `0` |
 * | 手柄摇杆 | `0`（**原样保留**，用户要求过） |
 * | 摇杆-鼠标 | `0` |
 *
 * ⚠️ 用 `when` 不留 `else`:以后给 [JoystickSource] 加第四种输入源时
 * 编译器会在这里报错，而不是静默走弹簧或者静默走线性。
 */
private fun linearDurationMsOf(component: JoystickComponent): Float = when (component.source) {
    JoystickSource.GAMEPAD -> 0f
    JoystickSource.MOUSE -> 0f
    /*
     * ⚠️ **触屏也走线性跟随**，但**只在「常规」模式下**。
     *
     * ============================================================
     * ⚠️⚠️ 我第一版写错了:拿"平滑时间"当"跟随时长"用
     * ============================================================
     * 原来是 `component.touchFeel.smoothingMs` —— 而那是**弹簧的平滑时间**
     * （"弹簧有多软"），不是"走完这段距离要多久"。两者含义不同，
     * 混用的症状正是用户报的**一卡一卡**:
     *
     * ⚠️ native 只在 `SYN_REPORT` 时输出一帧，所以喂数据的间隔
     * **由触摸屏决定、而且不均匀**（通常 30~120ms）。
     * `smoothingMs = 60` 短于那个间隔 → 线性动画**走完之后停在那儿
     * 等下一帧** → 一顿一顿。
     *
     * ⚠️ 现在与键盘摇杆**逐字同一个形状**:
     *
     * | 模式 | 线性时长 |
     * |---|---|
     * | 常规 | [TouchStickFeel.durationMs]（「响应时间」） |
     * | 平滑 | `0` —— ⚠️ **交给弹簧**，那才是"平滑时间"该管的事 |
     */
    JoystickSource.TOUCH -> when (component.touchFeel.mode) {
        JoystickFollowMode.REGULAR -> component.touchFeel.durationMs
        JoystickFollowMode.SMOOTH -> 0f
    }
    JoystickSource.KEYBOARD -> when (component.keyboardFeel.mode) {
        JoystickFollowMode.REGULAR -> component.keyboardFeel.durationMs
        JoystickFollowMode.SMOOTH -> 0f
    }
}

/**
 * 这个组件**实际生效**的外观 —— 在 [JoystickStyle] 上叠一层"手感修正"。
 *
 * ============================================================
 * ⚠️⚠️ 为什么必须有它（用户报的"平滑时间滑块没用"）
 * ============================================================
 * 用户的原话:"键盘摇杆**只有方向阈值能用**，鼠标摇杆**只有灵敏度能用**"。
 *
 * ⚠️ 成因:弹簧（[Joystick]）读的是 `style.smoothingMs`，而键盘/鼠标的
 * 平滑时间存在**另外两个字段**里（[KeyboardJoystickFeel.smoothingMs] /
 * [MouseJoystickFeel.smoothingMs]）—— 那两个值**从来没被传给渲染**。
 *
 * 于是那个滑块改了 `keyboardFeel` / `mouseFeel` 里的数、界面上的数字也变了，
 * 但**画出来的东西一动不动** —— 标准的"骗人设置"。
 *
 * ⚠️ 修法是"在传给渲染之前把生效值叠上去"，而不是"让渲染去认识三种手感":
 * 后者要把 `Joystick` 改成按来源分支，而它**现在完全不知道输入源的存在**
 * （那正是"三层分离"的价值，不能破坏）。
 */
private fun effectiveJoystickStyle(component: JoystickComponent): JoystickStyle {
    val base = component.joystick
    /*
     * ⚠️ 手柄**原样返回** —— 它的平滑时间本来就在 `style` 里，
     * 不需要也不应该被别人覆盖（用户要求"手柄摇杆保留原样"）。
     */
    return when (component.source) {
        JoystickSource.GAMEPAD -> base
        JoystickSource.KEYBOARD -> base.copy(
            smoothingMs = when (component.keyboardFeel.mode) {
                /*
                 * ⚠️⚠️ 常规模式**把弹簧关掉**（`0` = 精准，直接用目标值）。
                 *
                 * 位置已经由 [followJoystickTarget] 按时间插值算好了，
                 * 再叠一层弹簧就成了"两级平滑" —— 表现为**又软又慢**，
                 * 而且用户调「响应时间」时会觉得"改了没什么用"
                 * （弹簧把插值的结果又抹平了一次）。
                 *
                 * ⚠️ `smoothingMs = 0f` 在 [Joystick] 里是**官方支持的档位**
                 * （"精准"模式:一个 State 都不碰），不是绕过它。
                 */
                JoystickFollowMode.REGULAR -> 0f
                JoystickFollowMode.SMOOTH -> component.keyboardFeel.smoothingMs
            },
        )
        JoystickSource.MOUSE -> base.copy(smoothingMs = component.mouseFeel.smoothingMs)
        /*
         * ⚠️ 触屏:平滑时间在 `touchFeel` 里，**叠到 style 上** ——
         * 与键盘/鼠标同一个做法（渲染层不认识三种手感，
         * 见上面那段"为什么必须有它"）。
         *
         * ⚠️⚠️ **常规模式要把弹簧关掉**（`0f`）—— 与键盘摇杆同一个理由:
         * 位置已经由 [linearDurationMsOf] 那条线性跟随算好了，
         * 再叠一层弹簧就成了**两级平滑** —— 表现是"又软又慢"，
         * 而且用户调「响应时间」时会觉得"改了没什么用"。
         */
        JoystickSource.TOUCH -> base.copy(
            smoothingMs = when (component.touchFeel.mode) {
                JoystickFollowMode.REGULAR -> 0f
                JoystickFollowMode.SMOOTH -> component.touchFeel.smoothingMs
            },
        )
    }
}

    /*
     * ⚠️⚠️ 这里原本有一个"在组合阶段算位置并写 State"的跟随实现
     * （`followJoystickTarget` + `JoystickFollowState` + `lerpToward`），
     * **已经全部删除**。
     *
     * 用户的原话:
     *
     * > 这回有反应了但是**一卡一卡的**，说明你还是踩了之前的坑，
     * > 你应该**参照手柄摇杆的渲染方式**，**只有动画自己写**
     *
     * ⚠️ 那个做法的错在于:**在组合阶段写 State** —— Compose 于是每帧都要
     * "再组合一次才安定"，表现就是**一卡一卡**。
     *
     * ⚠️ 正确做法（现在用的）:位置在 **[Joystick] 的帧循环**里算，
     * 结果落在 `smoothX/smoothY` 上，绘制阶段直接读 —— 与手柄摇杆
     * **同一条渲染路径**。`CustomKeyGrid` 这边只负责"算出目标"（纯计算、零 State）
     * 与"告诉它用线性还是弹簧"（`linearDurationMs`）。
     *
     * ⚠️ 那个纯函数的数学结论仍然有效、也被单测钉着（`JoystickFollowLerpTest`）:
     * **全程线性、速度恒定**（用户朋友的原话:"速度都一样的"）。
     * 帧循环里那段就是照这个式子写的。
     */

/**
 * 「摇杆-鼠标」的偏移 —— **纯累加，没有回中**。
 *
 * ============================================================
 * ⚠️⚠️ 这里曾经有一套"自动回中"，试了四版全部失败，已删除
 * ============================================================
 * 用户的原话:
 *
 * > 算了，我们还是不做回中了，清理一下吧，回中等有精力再做
 *
 * ⚠️ 四版的症状（**都是"帽子不动"这一种表现，但原因完全不同**）:
 *
 * | 版本 | 结构 | 症状 |
 * |---|---|---|
 * | 一 | 停止判据 `centered && motion === latestMotion` | 那个 `===` 恒为 true → 循环刚起步就死 |
 * | 二 | `LaunchedEffect(motion)` 递增代数 + `LaunchedEffect(代数)` 跑循环 | **按一下任意按键才回中**（启停被重组摆布） |
 * | 三 | 唯一的帧循环 + `Channel` | **整个组件死了** |
 * | 四 | —— | 放弃 |
 *
 * ⚠️ 共同根源:**回中是纯时间驱动的**（鼠标停下后没有任何外部事件），
 * 所以必须有一个**跨重组存活**的帧循环，而 Compose 的 effect 生命周期
 * 天生不保证这件事。
 *
 * ============================================================
 * 现在的实现:没有循环、没有 effect、没有时间
 * ============================================================
 * ```
 * 鼠标在动 → 累加位移 × 灵敏度，夹到 ±1
 * 鼠标停下 → 目标停在原地（帽子由外层弹簧平滑追上）
 * ```
 *
 * ⚠️ 状态只有两个，都用 `remember` 由**调用方**持有:
 * - [seen]  :已经处理到的累计量（用来差分）
 * - [target]:现在偏到哪
 *
 * ⚠️ 帽子的**平滑仍然有** —— 那是外层 [JoystickSlot] 的弹簧在做，
 * 与这里无关。所以"鼠标动起来帽子很顺"这一点没有丢。
 *
 * ⚠️ 这个函数**不启动任何协程** —— 它是纯的、只在重组时算一次。
 * 那正是它稳的原因。
 */
@Composable
private fun rememberMouseJoystickOffset(
    componentId: String,
    feel: MouseJoystickFeel,
    motion: MouseMotion?,
): Pair<Float, Float> {
    /*
     * ⚠️ 两个状态都 key 到**组件 id** —— 同一个组件换配置时不重置
     * （换个灵敏度不该让帽子跳回中心）；不同组件各有一份，
     * 否则两个鼠标摇杆会互相串。
     */
    var seen by remember(componentId) { mutableStateOf(MouseMotion()) }
    var target by remember(componentId) { mutableStateOf(0f to 0f) }

    /*
     * ⚠️ 在**组合里**直接算，不进 effect。
     *
     * ⚠️ 不要"为了整洁"把它挪进 `LaunchedEffect` —— 那正是前四版的死法:
     * 一旦进了 effect，就要面对"它什么时候被取消、什么时候重建"，
     * 而这里的逻辑**根本不需要那种生命周期**（它没有时间维度）。
     */
    if (motion != null) {
        val (nextSeen, nextTarget) = mouseJoystickStep(motion, seen, target, feel)
        if (nextSeen != seen) seen = nextSeen
        if (nextTarget != target) target = nextTarget
    }

    return target
}

/**
 * 单个组件。
 *
 * 绘制顺序与 Key 样式的 [KeyGrid] 刻意保持一致（底色 → 扩散覆盖层 → 文字），
 * 那边踩过的坑这里就都不用再踩一遍：
 * - 扩散圆必须**画在文字下面**，否则按下去会糊住文字；
 * - 扩散用"裁剪一个满键帽大小的色块"实现，不用颜色插值 ——
 *   颜色混合 + 圆形裁剪会在边缘抗锯齿处偏色（详见 KeyGrid 的注释）；
 * - 覆盖层要按键帽形状裁掉，否则圆角处会溢出。
 */
@Composable
private fun CustomComponentView(
    /*
     * ⚠️ 形参是 [TextualComponent]（按键 / 文本），**不是** `CustomComponent` ——
     * 摇杆在上面就被分派走了（见 [CustomKeyCanvasContent]）。
     *
     * 收窄类型的好处:下面直接读 `component.style` / `textScalePercent`，
     * 不需要 `as?` 或 `when`；以后再加组件类型时编译器也会提醒这里。
     */
    component: TextualComponent,
    pressed: Boolean,
    scale: Float,
    cpsBySlot: Map<String, Int>,
    fps: Double?,
    fpsSeed: Long,
    /** 时间占位符 `(HH)` / `(mm)` / `(ss)` 用的当前时刻（毫秒） */
    clockMillis: Long,
    slotIdOf: (Int) -> String?,
    /** ⚠️ 触摸区域那一路的 CPS，见 [CustomKeyCanvas] 的说明 */
    touchCpsOf: (String) -> Int,
    /** ⚠️ 整体字符缩放（百分比），见 [CustomKeyCanvas] 的说明 */
    overallTextScalePercent: Int,
) {
    val style = component.style
    val mode = (component as? KeyComponent)?.animationMode ?: AnimationMode.NONE
    val durationSec = (component as? KeyComponent)?.animationDurationSec ?: 0f

    /*
     * 进度：0 = 未按下，1 = 完全按下。
     *
     * 保留 State 对象本身而不是解包成 Float：扩散动画要在绘制 lambda 里读它，
     * 读解包后的普通值不会触发逐帧重绘（表现就是没有动画）。
     */
    val progressState = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (mode == AnimationMode.NONE) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = (durationSec * 1000f).toInt(), easing = LinearEasing)
        },
        label = "custom-component-progress",
    )
    val progress = progressState.value

    val widthDp = component.width * scale
    val heightDp = component.height * scale
    // 诊断用：把 dp 换算成像素来比对（见 CanvasMeasurement）
    val pxPerDp = LocalDensity.current.density

    val upFill = CustomLayout.fillColor(style, pressed = false)
    val downFill = CustomLayout.fillColor(style, pressed = true)
    val upText = CustomLayout.textColor(style, pressed = false)
    val downText = CustomLayout.textColor(style, pressed = true)

    val isRipple = mode == AnimationMode.RIPPLE

    /*
     * 底色按模式分三类（与 KeyGrid 完全一致）：
     * - 无动画：瞬间切换；
     * - 颜色渐变：底色按进度插值；
     * - 扩散收缩：底色**始终是未按下色**，按下态作为一层圆从中心盖上来 ——
     *   底色若跟着瞬时值切换，圆和底色就是同一个颜色，扩散过程看不见。
     */
    val fillColor = when (mode) {
        AnimationMode.FADE -> blendColor(upFill, downFill, progress)
        AnimationMode.RIPPLE -> Color(upFill)
        AnimationMode.NONE -> Color(CustomLayout.fillColor(style, pressed))
    }

    // 文字颜色：只有渐变模式跟着插值，其余直接切换（文字要始终清晰）
    val textColor = if (mode == AnimationMode.FADE) {
        blendColor(upText, downText, progress)
    } else {
        Color(CustomLayout.textColor(style, pressed))
    }

    /*
     * ⚠️ 乘 `scale`：`CustomLayout.outlineWidth` 返回**基础坐标单位**，
     * 与组件宽高同一体系（见 `shadowSpan` 那段说明）。
     */
    val outlineWidth = CustomLayout.outlineWidth(style) * scale
    val outlineColor = if (mode == AnimationMode.FADE) {
        blendColor(
            from = CustomLayout.outlineColor(style, pressed = false),
            to = CustomLayout.outlineColor(style, pressed = true),
            fraction = progress,
        )
    } else {
        Color(CustomLayout.outlineColor(style, pressed))
    }

    /* 文字阴影：颜色同样跟按下状态走；null 表示没启用 */
    val shadowSize = CustomLayout.shadowSize(style)
    val shadowArgb = if (mode == AnimationMode.FADE) {
        blendArgb(
            from = CustomLayout.shadowColor(style, pressed = false),
            to = CustomLayout.shadowColor(style, pressed = true),
            fraction = progress,
        )
    } else {
        CustomLayout.shadowColor(style, pressed)
    }
    val shadowColor = Color(shadowArgb)

    /*
     * ============================================================
     * 文字描边（2026-12-12）
     * ============================================================
     * 与上面的"键帽描边"（`outlineWidth` + `Modifier.border`）是**两件事**。
     * 宽度为 0 或颜色全透明时不画（不启用就不花钱）。
     * 颜色同样跟着按下状态走，与文字/阴影一个规则。
     */
    /* ⚠️ 同样乘 `scale`（基础坐标单位），理由见 `outlineWidth` */
    val textOutlineWidth = CustomLayout.textOutlineWidth(style) * scale
    val textOutlineArgb = if (mode == AnimationMode.FADE) {
        blendArgb(
            from = CustomLayout.textOutlineColor(style, pressed = false),
            to = CustomLayout.textOutlineColor(style, pressed = true),
            fraction = progress,
        )
    } else {
        CustomLayout.textOutlineColor(style, pressed)
    }
    val textOutlineColor = Color(textOutlineArgb)

    val radiusDp = CustomLayout.cornerRadius(style, minOf(widthDp, heightDp))
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(radiusDp.dp)

    /*
     * ⚠️ 最终字号 = 基础字号 × **组件自己的文字缩放** × **整体字符缩放** × 画布缩放。
     * 前两项的换算收在 `CustomLayout.textSize(组件, 整体)` 里（纯函数、有单测）。
     */
    val fontSize = (
        CustomLayout.textSize(component.textScalePercent, overallTextScalePercent) * scale
        ).sp
    val fontFamily = composeFontFamily(style.fontId)

    val rippleColor = if (isRipple) Color(downFill) else Color.Transparent

    /*
     * ============================================================
     * ⚠️ 扩散色块是"一个按比例放大的组件"，不是"一个圆"
     * ============================================================
     * 与 [KeyGrid] 那边是**同一个改动、同一个理由** —— 旧实现用
     * "圆心在中心、半径取到最远角距离"的圆去裁剪，非正方形组件下
     * 圆的弧边必然超出圆角矩形。
     *
     * ⚠️ 两份渲染（按键样式 / 自定义样式）各有一份扩散代码，是历史原因;
     * 但几何计算已经收到 [RippleGeometry] 一处（纯函数、有测试），
     * 所以**不会再出现"两边形状不一样"**。
     */

    Box(
        modifier = Modifier
            .offset(
                x = (component.x * scale).dp,
                y = (component.y * scale).dp,
            )
            .size(widthDp.dp, heightDp.dp)
            /*
             * 把**布局结果**记下来（诊断用）。
             *
             * 声明的宽度（[CustomComponent.width]）在域层已经反复验证是对的，
             * 所以"悬浮窗上空格短一截"这件事只可能出在**布局实际给了多少**。
             * 这里同时记"声明的像素宽"与"实际量到的像素宽"。
             */
            .onGloballyPositioned { coordinates ->
                CanvasMeasurement.addComponentBox(
                    CanvasMeasurement.ComponentBox(
                        id = component.id,
                        declaredWidthPx = widthDp * pxPerDp,
                        actualWidthPx = coordinates.size.width.toFloat(),
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(widthDp.dp, heightDp.dp)
                .background(fillColor, shape)
                .then(
                    if (outlineWidth > 0f) {
                        Modifier.border(outlineWidth.dp, outlineColor, shape)
                    } else {
                        Modifier
                    },
                )
                .drawWithContent {
                    /* 圆角换算成**像素**：绘制作用域里一切都是像素 */
                    val radiusPx = radiusDp * density

                    drawContent()

                    if (!isRipple) return@drawWithContent

                    val (scaleX, scaleY) = RippleGeometry.rippleScale(progressState.value)
                    if (scaleX <= 0f) return@drawWithContent

                    val w = size.width * scaleX
                    val h = size.height * scaleY
                    val corner = RippleGeometry.rippleCornerRadius(
                        componentRadius = radiusPx,
                        scale = scaleX,
                    )

                    drawRoundRect(
                        color = rippleColor,
                        topLeft = Offset(
                            x = (size.width - w) / 2f,
                            y = (size.height - h) / 2f,
                        ),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(corner, corner),
                    )
                }
                .clip(shape),
        )

        /*
         * 文字：**一段文字替换一遍就完事**。
         *
         * ============================================================
         * ⚠️ 这里曾经画两遍（一个真实的 bug）
         * ============================================================
         * 早先的写法是"主文字画一遍、CPS 行再画一遍"，而主文字用的是**没替换过的模板**。
         * 于是文本组件的 `CPS: (cps)` 在屏幕上是两行：
         * `CPS: (cps)` 和 `CPS: 5` —— 而且注释里还写着"只渲染替换后的那一行"。
         *
         * 现在与 Key 样式完全一致：**整段文字替换一遍**。
         * `LMB(cps2)` → `LMB`（为 0）或 `LMB 5`。
         *
         * 数值由 [CustomLayout.cpsOf] 算：一个组件可以统计**多个键**，
         * 结果按键位去重后累加（左右 Shift 共享一个位置，不能加两遍）。
         */
        val template = CustomLayout.primaryTextOf(component)
        /*
         * 每个占位符各算各的数值。
         *
         * 按键组件只有一组键位（它监听的那些），所以它的多个占位符
         * 会得到相同的数值 —— 这是合理的：那个组件的语义就是"这一个键"。
         * 文本组件则可以给每个占位符配不同的键位（见组件属性面板里的列表）。
         */
        val cpsValues = CustomLayout.cpsValuesOf(
            component = component,
            cpsBySlot = cpsBySlot,
            slotIdOf = slotIdOf,
            /*
             * ⚠️ 触摸区域那一路的 CPS **由调用方算好传进来** ——
             * 见 `CustomKeyCanvas.touchCpsOf`。
             *
             * ⚠️ 这里**不能**自己查区域列表:渲染层只该认识**组件**
             * （区域 → 绑定的翻换算在 `OverlayContent` 那边做，
             * 它才拿得到 `config.custom.touchRegions`）。
             */
            touchCpsOf = touchCpsOf,
        )
        val cpsValue = cpsValues.firstOrNull() ?: 0
                /*
                 * ⚠️ CPS 渲染完之后再套 FPS:两者是**独立**占位符，
                 * 同一段文字里可以同时出现 `(cps)` 和 `(fps+1000)`。
                 */
                val fpsRendered = FpsText.render(
                    template = CustomLayout.displayTextAt(component, cpsValues),
                    fps = fps,
                    seed = fpsSeed,
                )

        /*
         * ============================================================
         * 第三层：时间占位符 `(HH)` / `(mm)` / `(ss)`（2026-12-12）
         * ============================================================
         * ⚠️ 三层是**各自独立**的，每层只认自己的占位符、认不出的原样留下，
         * 所以"先 CPS 还是先时间"其实不影响结果，顺序只是可读性。
         *
         * ⚠️ `clockMillis` 由**上层按秒驱动**（见 `CustomKeyCanvas` 里
         * `rememberClockMillis` 的说明）—— 这里只负责替换，不管刷新。
         */
        val text = ClockText.render(fpsRendered, clockMillis)

        /*
         * CPS 那一行的额外缩放（只有按键组件有这个字段）。
         *
         * 文本组件整块就是 CPS，所以它没有"哪一行更小"这回事，
         * 一律 100（由它自己的文字缩放决定大小）。
         */
        val cpsLineScale = (component as? KeyComponent)?.cpsTextScalePercent ?: 100

        /*
         * 诊断：这一段文字到底算出了什么。
         *
         * ============================================================
         * 为什么值得留一条常驻日志
         * ============================================================
         * "CPS 不显示数字"这类问题涉及**三层**：文字里的模板是什么、
         * 模板里的键码翻译成了哪个槽位、那个槽位这一刻的数值是多少。
         * 光看屏幕只能看到最后一层的结果（一个和模板一样的字符串），
         * 分不清是"没写占位符""翻译不出来"还是"数值确实是 0"。
         *
         * 这条日志把三层一起打出来，一次就能定位。节流到每秒最多一条；
         * 调试页里还有对应的面板（`cpsDiagnosticReport`），那个才是给人看的。
         */
        if (CustomLayout.hasCpsPlaceholder(template)) {
            logCpsDiagnostic(component, template, text, cpsValue, cpsBySlot, slotIdOf)
        }

        val textOffsetXDp = (component.textOffsetX * scale).dp
        val textOffsetYDp = (component.textOffsetY * scale).dp

        if (text.isNotEmpty()) {
            /*
             * ⚠️⚠️ **必须乘 `scale`**（2026-12-13）
             *
             * `CustomLayout.shadowSize` 返回的是**基础坐标单位**
             * （范围 0.5..45，见 `CustomLayout.SHADOW_SIZE_*`），
             * 与组件宽高同一个坐标体系 —— 所以和 `widthDp` 一样要乘 `scale`。
             *
             * 之前直接 `shadowSize ?: 0f` 当作 dp 用，后果：
             * | 现象 | 原因 |
             * |---|---|
             * | 柔光不明显 | 2 基础单位 × 缩放 0.5 = 实际只有 1dp |
             * | **滑块拉大，柔光反而变小** | 光晕外扩量（未乘 scale）固定，
             *     而文字盒随 `scale` 变大 ⇒ 光晕**相对占比**越来越小 |
             * | 与键盘样式观感不一致 | 那边 `TextShadow.SIZE_*` 是**真 dp**（0.5..8），不用乘 |
             */
            val shadowSpan = (shadowSize ?: 0f) * scale
            /*
             * 诊断日志:阴影相关参数写进调试页。
             *
             * 目的是确认"阴影到底是没打开、还是颜色透明、还是画了看不见"。
             * 每秒最多一条（组件多时不然会刷屏）。
             */
            val contentPadding = if (shadowSpan <= 0f) {
                0.dp
            } else {
                (shadowSpan * 2f).coerceAtMost(minOf(widthDp, heightDp) / 2f).dp
            }

            /*
             * 文字阴影：与 Key 样式**完全相同的做法** ——
             * 一整层只画阴影，再用 [BlendMode.DstOut] 把文字轮廓抠掉，
             * 于是只剩"文字之外"的那圈阴影。
             *
             * ⚠️ 为什么不能"画两层文字"：文字不透明时看着没问题，
             * 但文字半透明时阴影会从字缝里透出来，看起来像阴影盖住了文字。
             * 详细说明见 KeyGrid 里那段注释，两边必须保持一致 ——
             * 否则同一个"文字阴影"在两个样式下观感不同。
             *
             * ⚠️ `DstOut` 必须配 [CompositingStrategy.Offscreen]：
             * 不隔离图层的话它会擦到**已经画好的键帽底色**，擦出一个洞。
             */
            if (shadowSpan > 0f) {
                val isHard = style.shadowMode == ShadowMode.HARD

                /*
                 * 柔光：优先用**真模糊**（API 31+），与按键样式同一个做法。
                 *
                 * 只靠 `BitmapFontText` 里的多层副本上限不高：那一层画完副本后
                 * 还要用 `DstOut` 擦掉字形本身，剩下的只是"字形外一圈薄晕"，
                 * 而图片字体是像素块 —— 看起来就跟硬阴影一样。
                 *
                 * 半径口径见 `KeyGrid` 里 `REAL_BLUR_RATIO` 的说明。
                 */
                val useRealBlur = !isHard && canUseRealBlur && shadowSpan > 0f

                /*
                 * ============================================================
                 * 位图字体的**颜色诊断日志**（2026-12-13）
                 * ============================================================
                 * 排"柔光始终呈白色"时加的诊断 —— 只在**真的用位图字体**时打，
                 * 而且节流（见 [logBitmapShadowColor]），不会刷屏。
                 *
                 * ⚠️ 它记录的是"**实际会走哪条渲染路径**"，不是猜测值 ——
                 * 所以调用点必须放在 [bitmapSoftGlow] 算出来**之后**。
                 */

                /*
                 * ============================================================
                 * ⚠️⚠️ **位图字体 + 柔光：交给 `BitmapFontText` 自己画**（2026-12-13）
                 * ============================================================
                 * 用户："你会不会改，你给每个组件边缘都加个圆圈啥意思。你管这叫柔光阴影"
                 *
                 * 之前几版都错在**同一个地方**：我画的是**几何形状**
                 * （圆角矩形 / 径向渐变环），而柔光阴影必须是**跟着字形轮廓**的。
                 *
                 * ⚠️ `BitmapFontText` 本来就有这个能力（`drawShadow`）：
                 * 它按字形贴图画 8 个方向的偏移副本、每份 alpha 减半，
                 * 于是光晕**只出现在字形外面**，形状完全跟着文字。
                 * 这正是矢量字体 `TextStyle.Shadow` 的效果。
                 *
                 * ⚠️ 那之前为什么没生效：外层阴影层把 `shadowBlurPx` 传了 0
                 * （写的是"用了 realBlur 就不能再叠多层副本"），
                 * 于是位图字体自己的柔光被**关掉**了，只剩外层的整层模糊 ——
                 * 而外层那句 `DstOut` 抠洞会把颜色搞乱。
                 *
                 * ⚠️ 所以位图字体：
                 * - **不进这条外层阴影层**（`bitmapSoftGlow` 分支直接跳过）；
                 * - 由 `ComponentText` 的阴影遍把 `shadowColor` + `shadowBlurPx`
                 *   传给 `BitmapFontText`，让它按字形画柔光。
                 */
                val bitmapSoftGlow = !isHard && shadowSpan > 0f &&
                    willRenderAsBitmap(style.bitmapFontId, text.lines())

                logBitmapShadowColor(
                    component = component,
                    bitmapFontId = style.bitmapFontId,
                    textColor = textColor,
                    shadowColor = shadowColor,
                    isHard = isHard,
                    bitmapSoftGlow = bitmapSoftGlow,
                    useRealBlur = useRealBlur,
                    shadowSpan = shadowSpan,
                )

                if (bitmapSoftGlow) {
                    /*
                     * ⚠️ 位图柔光 = **一块画在文字后面的径向渐变**。
                     *
                     * 逻辑回到"已经接近正确"的那一版（见 `BitmapSoftGlow` 的说明），
                     * 只把尺寸系数调小 —— 用户："当时的问题只是太大了，仅此而已"。
                     *
                     * ⚠️ **不要**改成 `BitmapFontText` 的 8 层偏移副本：
                     * 那样画出来是"一堆阴影色字符围在字符后面"，很诡异。
                     */
                    BitmapSoftGlow(
                        shadowColor = shadowColor,
                        shadowSpanDp = shadowSpan,
                        textWidthDp = widthDp,
                        textHeightDp = heightDp,
                        offsetXDp = textOffsetXDp,
                        offsetYDp = textOffsetYDp,
                    )
                } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(contentPadding)
                        .offset(x = textOffsetXDp, y = textOffsetYDp),
                    contentAlignment = Alignment.Center,
                ) {
                    /*
                     * ⚠️ **离屏图层要比组件大**（与 KeyGrid 同一个道理）:
                     * `CompositingStrategy.Offscreen` 按节点大小开纹理，
                     * 超过就裁掉 —— 硬阴影位移是 `0.6 × 尺寸`，尺寸一大就被裁，
                     * 看起来就是"阴影被边框裁了"。
                     */
                    val layerPad = (shadowSpan * 4f).coerceAtLeast(0f)
                    Box(
                        modifier = Modifier
                            .requiredSize(
                                (widthDp + layerPad * 2f).dp,
                                (heightDp + layerPad * 2f).dp,
                            )
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .then(
                                if (useRealBlur) {
                                    Modifier.realBlur((shadowSpan * CUSTOM_REAL_BLUR_RATIO).dp)
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        /* 第一遍：阴影本体 */
                        ComponentText(
                            text = text,
                            color = shadowColor,
                            baseStyle = lineStyle(
                                size = fontSize,
                                blurRadius = if (isHard) 0f else shadowSpan,
                                blurColor = shadowColor,
                            ),
                            fontSize = fontSize,
                            fontFamily = fontFamily,
                            cpsLineScalePercent = cpsLineScale,
                            bitmapFontId = style.bitmapFontId.ifBlank { null },
                            fontId = style.fontId,
                            letterSpacingPercent = style.letterSpacing,
                            lineSpacingPercent = style.lineSpacing,
                            /*
                             * 图片字体的柔光半径（**像素**；矢量字体那条路
                             * 读的是 `TextStyle.Shadow.blurRadius`，单位是 dp）。
                             *
                             * ⚠️ 用了真模糊就不能再叠多层副本 ——
                             * 两套一起上会糊成一团，还白白多画 8 遍。
                             */
                            shadowBlurPx = when {
                                isHard -> 0f
                                useRealBlur -> 0f
                                else -> with(LocalDensity.current) { shadowSpan.dp.toPx() }
                            },
                            modifier = Modifier.graphicsLayer {
                                translationX = if (isHard) shadowSpan * 0.6f * density else 0f
                                translationY = if (isHard) shadowSpan * 0.6f * density else 0f
                            },
                        )

                        /*
                         * 第二遍：把文字轮廓从这一层里擦掉。
                         *
                         * ⚠️ 现在这条路径**只服务矢量字体**了 —— 位图字体的柔光
                         * 改走 [BitmapSoftGlow]（模糊实心圆角矩形），理由见上面那段。
                         *
                         * ⚠️ 颜色用不透明白：`DstOut` 的语义是
                         * `dst_alpha = dst_alpha × (1 - src_alpha)`，**只看 alpha**，
                         * 写什么颜色擦得都一样。
                         *
                         * ⚠️ 但它对 `Modifier.blur` **有影响**（洞的 RGB 残留的是这个颜色）——
                         * 这正是位图字体柔光发白的根因，也因此位图独占那条路；
                         * 矢量字体没有这个问题（它的阴影由 `TextStyle.Shadow` 画，
                         * Skia 在内部就按正确颜色模糊了）。
                         */
                        ComponentText(
                            text = text,
                            color = Color.White,
                            baseStyle = lineStyle(fontSize),
                            fontSize = fontSize,
                            fontFamily = fontFamily,
                            cpsLineScalePercent = cpsLineScale,
                            bitmapFontId = style.bitmapFontId.ifBlank { null },
                            fontId = style.fontId,
                            letterSpacingPercent = style.letterSpacing,
                            lineSpacingPercent = style.lineSpacing,
                            /*
                             * 抠洞层必须是**实心剪影**：图片字体默认按字形
                             * 原色绘制，渐变色形的浅色部分 `DstOut` 抠不干净。
                             */
                            asSolidMask = true,
                            modifier = Modifier.graphicsLayer {
                                blendMode = BlendMode.DstOut
                                compositingStrategy = CompositingStrategy.Offscreen
                            },
                        )
                    }
                }
                }  /* ← else 结束：位图柔光走 [BitmapSoftGlow]，其余走这里 */
                }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    /*
                     * ⚠️ **正文层不再留白**（阴影层才留）。
                     *
                     * `contentPadding = min(尺寸×2, 短边/2)` —— 尺寸一拉大，
                     * 可用区域就被压到 0:文字被挤没，只剩外面那圈光（用户实测）。
                     * 阴影像素溢出由外层阴影层负责，正文不需要预留空间。
                     */
                    .offset(x = textOffsetXDp, y = textOffsetYDp),
                contentAlignment = Alignment.Center,
            ) {
                ComponentText(
                    text = text,
                    color = textColor,
                    baseStyle = lineStyle(fontSize),
                    fontSize = fontSize,
                    fontFamily = fontFamily,
                    cpsLineScalePercent = cpsLineScale,
                    bitmapFontId = style.bitmapFontId.ifBlank { null },
                    fontId = style.fontId,
                    letterSpacingPercent = style.letterSpacing,
                    lineSpacingPercent = style.lineSpacing,
                    /* 文字描边：与键帽描边并列的独立配置，只在正文层画 */
                    textOutlineWidthDp = textOutlineWidth,
                    textOutlineColor = textOutlineColor,
                )
            }
        }
    }
}

/**
 * **按秒更新的当前时刻**（毫秒）；[enabled] 为 `false` 时返回固定值、不起计时器。
 *
 * ============================================================
 * 为什么需要它
 * ============================================================
 * `(HH)` / `(mm)` / `(ss)` 是**时间**占位符 —— 不重组就不会变，
 * 秒针永远不会跳。而 Compose 只在状态变化时重组，所以必须有一个
 * 每秒变化的状态来驱动。
 *
 * ============================================================
 * ⚠️ 只在真的用到时才起计时器
 * ============================================================
 * 没有时间占位符的配置**不该**每秒重组 —— 多开悬浮窗 + Live2D 时，
 * 那是纯粹的浪费。所以 [enabled] 由调用方按"配置里有没有这些占位符"算好。
 *
 * ⚠️ 对齐到**整秒**再刷新（`1000 - now % 1000`），而不是固定 `delay(1000)`：
 * 后者的漂移会越积越大，显示出来的秒会比真实时间慢一点点。
 *
 * ⚠️ 用 `LaunchedEffect` + `withFrameNanos` 对齐：直接 `delay` 在
 * 后台/低功耗状态下精度很差。
 */
@Composable
private fun rememberClockMillis(enabled: Boolean): Long {
    if (!enabled) {
        /*
         * ⚠️ 没有时间占位符时返回一个**固定**值，而不是 `System.currentTimeMillis()` ——
         * 后者每次重组都不同，会让 `ClockText.render` 的结果每次都变，
         * 白白破坏 Compose 的跳过优化。
         */
        return remember { 0L }
    }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val millis = System.currentTimeMillis()
            now = millis
            /* 睡到下一个整秒边界（至少 1ms，避免忙等） */
            delay((1000L - millis % 1000L).coerceAtLeast(1L))
        }
    }
    return now
}

/**
 * 组件上的一段文字，**支持换行**。
 *
 * ============================================================
 * 为什么需要它
 * ============================================================
 * 按键样式转自定义时，CPS 模式 3 的"键内两行"要靠换行符保留下来
 * （见 `KeyToCustomConverter`）。如果这里仍然 `maxLines = 1`，
 * 第二行会被**直接截掉** —— 用户会看到 CPS 那行凭空消失。
 *
 * 逐行画而不是交给 `Text` 自己换行：`Text("A\nB")` 的行高由字体度量决定，
 * 与按键样式那条路径（自己定死行高）不一致，同一个键面的行距会随
 * 来源不同而变。
 */
@Composable
private fun ComponentText(
    text: String,
    color: Color,
    baseStyle: TextStyle,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    /** 配置里的字体 id —— 文字描边那条路要用它解析 Typeface，见 KeyGrid#KeyLabelText */
    fontId: String? = null,
    /** CPS 那一行的额外缩放（1..200），100 = 与主文字一样大 */
    cpsLineScalePercent: Int = 100,
    /**
     * 图片字体的 id；`null` 表示用矢量字体。
     *
     * ⚠️ 判断"这段文字能不能用图片字体画"是**逐行**做的：
     * 图片字体只有 ASCII 字形，而一个组件可能一行是 `LMB`、
     * 另一行是中文。整段回退的话 `LMB` 那行也白搭了。
     */
    bitmapFontId: String? = null,
    /**
     * 柔光半径（像素）；0 表示硬阴影。
     *
     * ⚠️ 专给图片字体：矢量字体的柔光走 `TextStyle.Shadow`（`baseStyle` 里），
     * 而图片字体自己贴图、**读不到 `TextStyle`** —— 不传的话柔光对它就无效。
     */
    shadowBlurPx: Float = 0f,
    /**
     * ⚠️⚠️ **图片字体的柔光颜色**（只有图片字体用得上）。
     *
     * `BitmapFontText` 的 `drawShadow` 有**两个**前置条件：
     * ```kotlin
     * if (shadowColor != null && shadowColor.alpha > 0f) { drawShadow(..., blurPx) }
     * ```
     * 只传 `shadowBlurPx` 而 `shadowColor = null` 时，**这一整段不会执行** ——
     * 表现就是"只画了一遍实心的阴影色文字"，看起来完全没有柔光。
     *
     * ⚠️ 这个坑踩过：只加了 `shadowBlurPx` 参数、忘了颜色，
     * 于是"位图柔光又回到最开始的状态"。
     */
    bitmapShadowColor: Color? = null,
    /**
     * 是否把字形画成**实心剪影**（抠洞层 `DstOut` 用）。
     *
     * `DstOut` 按源的不透明度擦除，而图片字体默认按字形原色绘制 ——
     * 渐变色形的浅色部分抠不干净，会留一圈毛边。
     */
    asSolidMask: Boolean = false,
    /** 字间距 / 行间距（相对字号的百分比，0 = 不动）；只对图片字体生效 */
    letterSpacingPercent: Float = 0f,
    lineSpacingPercent: Float = 0f,
    /**
     * **文字描边**宽度（dp）；0 = 不画。
     *
     * ⚠️ 矢量路径用"同文叠画"实现（Compose `TextStyle` 没有描边），
     * 位图路径交给 `BitmapFontText` 自己画（实心剪影 8 方向偏移）——
     * 两条路径都只在这里接一次，不会双描边。
     */
    textOutlineWidthDp: Float = 0f,
    textOutlineColor: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    /*
     * 先还原**转义的换行**，再拆行。
     *
     * 转换过来的文字里换行是 `\n` 两个字符（见 `KeyToCustomConverter.LINE_BREAK`）——
     * 用转义而不是真换行，是因为文字输入框是单行的：真换行会让第二行
     * 看不见但存在，用户点那片空白还能改到文字。
     *
     * 这里同时接受真的换行符：老配置里可能存着真的（用户直接按过回车）。
     */
    val lines = text.replace("\\n", "\n").split('\n')

    /*
     * 图片字体：逐行判断能不能用它画，能就用 [BitmapFontText]。
     *
     * 与下面的矢量路径**完全不共用代码**（一个贴图、一个走 Text），
     * 所以放在最前面直接返回，避免两条路径的判断纠缠在一起。
     */
    if (bitmapFontId != null) {
        val spec = remember(bitmapFontId) { bitmapSpecOf(bitmapFontId) }
        if (spec != null && lines.all { canRenderAsBitmap(it, spec) }) {
            val lineStyle = baseStyle.copy(
                lineHeight = fontSize,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            )

            /*
             * ============================================================
             * ⚠️ 整段**一次画完**，不能逐行各画一次
             * ============================================================
             * 早先是 `lines.forEach { BitmapFontText(it) }` ——
             * 每个 `BitmapFontText` 都是一个独立 Canvas、各自按自身内容高度
             * 居中，于是**多行全部重叠在同一个位置**
             * （用户实测的"CPS 模式 3 转自定义 Key 后两行挤在一起"）。
             *
             * 交给 [BitmapFontText] 一次处理换行，行高与行距才是按整段算的。
             */
            BitmapFontText(
                fontId = bitmapFontId,
                text = lines.joinToString("\n"),
                fontSize = fontSize,
                /*
                 * 颜色照传：图片字体的染色语义是"字形 RGB × 文字颜色"，
                 * 白色字形就是整块染成这个颜色。
                 */
                color = color,
                /*
                 * 阴影**不在这里画**：调用方已经把阴影那一层
                 * 用同一个 [ComponentText] 画过了（只是颜色不同），
                 * 这里再画一次会叠两层阴影，边缘变实。
                 *
                 * 但**柔光半径要传**（见参数说明）。
                 */
                /*
                 * ⚠️⚠️ **颜色必须传**，否则 `drawShadow` 整个不执行（见参数说明）。
                 */
                shadowColor = bitmapShadowColor,
                shadowBlurPx = shadowBlurPx,
                asSolidMask = asSolidMask,
                extraAdvance = safeLetterSpacing(lineStyle),
                /*
                 * 逐行字号：**主行 100%、CPS 行按比例**。
                 *
                 * ⚠️ 这里的下标容易写反。`lineScalePercents` 是**相对
                 * [fontSize]** 的倍率，而 `cpsLineScalePercent` 是"CPS 行
                 * 相对主行的百分比"（转换过来是 79）—— 所以
                 * **主行给 100、CPS 行给 `cpsLineScalePercent`**。
                 *
                 * 曾经写成"CPS 行给 100、其余给 `cpsLineScalePercent`"，
                 * 结果主行被放大成 **79 倍**（把 79 当成了 7900%），
                 * 而 CPS 行反倒成了正常大小。用户看到的是"这个滑块没效果"，
                 * 其实整套字号已经乱掉了。
                 *
                 * 口径与矢量路径一致（那边是 `fontSize * percent/100`）。
                 */
                lineScalePercents = lines.map { line ->
                    if (CustomLayout.hasCpsPlaceholder(line)) cpsLineScalePercent else 100
                },
                letterSpacingPercent = letterSpacingPercent,
                lineSpacingPercent = lineSpacingPercent,
                /* 文字描边：位图路径自己画；抠洞层不画（会把描边一起擦掉） */
                outlineWidthPx = with(LocalDensity.current) { textOutlineWidthDp.dp.toPx() },
                outlineColor = if (asSolidMask) null else textOutlineColor,
                modifier = modifier,
            )
            return
        }
    }

    // 单行且不需要缩放：不必包 Column，少一层布局
    if (lines.size <= 1 && cpsLineScalePercent == 100) {
        OutlinedComponentLine(
            text = lines.firstOrNull().orEmpty(),
            color = color,
            textOutlineWidthDp = textOutlineWidthDp,
            textOutlineColor = textOutlineColor,
            style = baseStyle,
            /* 矢量分支：用配置里的字体（不是默认字体） */
            fontId = fontId,
            modifier = modifier,
        )
        return
    }

    /*
     * ============================================================
     * 矢量路径也要吃字间距 / 行间距
     * ============================================================
     * ⚠️ 早先只有图片字体那条路吃这两个值，矢量字体调了完全没反应 ——
     * 而"字距不合适"在矢量字体上同样会发生（中文字体尤其常见）。
     *
     * 字间距：`TextStyle.letterSpacing` 的单位是 **em 倍数**，
     * 而我们的滑块是"相对字号的百分比" → 除以 100 即可对上。
     *
     * 行间距：直接乘进**行高**。行高本身已经等于字号（见下），
     * 所以"行距 = 行高 × (1 + 行间距)"就是把行与行的基准距离拉开，
     * 而**首行之前不会多出空白** —— 这正是想要的。
     * （用 Spacer 插在行间也行，但那样多一层布局、还要特判首行。）
     */
    val letterSpacingEm = (letterSpacingPercent / 100f).takeIf { it.isFinite() } ?: 0f
    val lineSpacingFactor = if (lineSpacingPercent.isFinite()) {
        (1f + lineSpacingPercent / 100f).coerceAtLeast(MIN_LINE_SPACING_FACTOR)
    } else {
        1f
    }

    val lineStyle = baseStyle.copy(
        lineHeight = fontSize * lineSpacingFactor,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both,
        ),
        letterSpacing = letterSpacingEm.em,
    )

    /*
     * 含 CPS 占位符的行用**更小的字** —— 按键样式的模式 3 就是这么排的
     * （主文字 28、CPS 22）。用逐行测量而不是把尺寸混进文本里，
     * 所以文字内容始终是干净的用户输入。
     */
    val cpsLineSize = fontSize * (cpsLineScalePercent.coerceIn(1, 200) / 100f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        lines.forEach { line ->
            val isCpsLine = CustomLayout.hasCpsPlaceholder(line)
            OutlinedComponentLine(
                text = line,
                color = color,
                textOutlineWidthDp = textOutlineWidthDp,
                textOutlineColor = textOutlineColor,
                style = if (isCpsLine) {
                    // 行高也要跟着这一行自己的字号走，否则小字那行会多出空白
                    lineStyle.copy(
                        fontSize = cpsLineSize,
                        lineHeight = cpsLineSize * lineSpacingFactor,
                    )
                } else {
                    lineStyle
                },
                fontId = fontId,
            )
        }
    }
}

/**
 * 带**文字描边**的一行矢量文字（自定义 Key 路径）。
 *
 * ============================================================
 * 与 KeyGrid 里的 `OutlinedVectorText` 走**同一个**实现（[OutlinedNativeText]）
 * ============================================================
 * 早先是"圆周 8 个方向各偏移一份同色文字"，用户拉大宽度后：
 *
 * > 描边宽度一拉大，你叠的文字就会分离出来，看着很割裂
 *
 * 那是原理问题（8 份实心副本的外接轮廓必然有断口、锯齿），
 * 现在统一交给 `StaticLayout + Paint.Style.STROKE` 的原生矢量描边。
 *
 * ⚠️ 两处共用同一个组件之后，**不会再出现"两个样式描边观感不同"**。
 */
@Composable
private fun OutlinedComponentLine(
    text: String,
    color: Color,
    textOutlineWidthDp: Float,
    textOutlineColor: Color,
    style: TextStyle,
    fontId: String?,
    /** ⚠️ 图片字体柔光用的颜色 + 半径，见 `ComponentText` 的同名参数说明 */
    bitmapShadowColor: Color? = null,
    shadowBlurPx: Float = 0f,
    modifier: Modifier = Modifier,
) {
    if (textOutlineWidthDp <= 0f || textOutlineColor.alpha <= 0f) {
        Text(
            text = text,
            color = color,
            textAlign = TextAlign.Center,
            style = style,
            fontFamily = composeFontFamily(fontId ?: ""),
            modifier = modifier,
        )
        return
    }

    val density = LocalDensity.current
    val fontSize = style.fontSize
    OutlinedNativeText(
        text = text,
        color = color,
        /* 同上：只有 Sp 能转 px；Unspecified/Em 一律回落到默认字号 */
        fontSizePx = with(density) {
            if (fontSize.isSp) fontSize.toPx() else 14f * density.density
        },
        fontId = fontId,
        letterSpacingEm = style.letterSpacing.value,
        /*
         * ⚠️ 只有 **Sp 单位**才能 `toPx()` —— `TextUnit.Unspecified` / `Em`
         * 调用它直接抛 `Only Sp can convert to Px`（用户实测的崩溃）。
         * 这里用 `isSp` 而不是"不等于 Unspecified"：Em 单位同样会崩。
         */
        lineHeightPx = style.lineHeight.takeIf { it.isSp }
            ?.let { with(density) { it.toPx() } },
        textOutlineWidthDp = textOutlineWidthDp,
        textOutlineColor = textOutlineColor,
        modifier = modifier,
    )
}

/** 描边的 8 个方向（直角 1.0、对角 0.7）—— 与 KeyGrid 那边保持一致 */


/**
 * 行样式：行高等于字号，并去掉上下多余留白。
 *
 * 不这么做的话行高由字体度量决定，换一个行高偏大的字体，
 * 两行之间就会凭空多出一截空白 —— 而且看起来像"组件被拉高了"，
 * 完全查不到原因。让字号决定位置，与字体无关。
 *
 * @param blurRadius 大于 0 时给文字加模糊投影（柔光阴影用）
 */
private fun lineStyle(
    size: androidx.compose.ui.unit.TextUnit,
    blurRadius: Float = 0f,
    blurColor: Color = Color.Unspecified,
): TextStyle = TextStyle(
    fontSize = size,
    lineHeight = size,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
    // 柔光阴影：偏移给 0（要的是"文字周围一圈光晕"，不是往右下挪的影子）
    shadow = if (blurRadius > 0f) {
        Shadow(color = blurColor, offset = Offset.Zero, blurRadius = blurRadius)
    } else {
        null
    },
)

/** CPS 诊断日志的节流时刻（每个进程一份，够用了） */
private var lastCpsLogAt = 0L

/** 位图字体颜色诊断日志的节流时刻 */
private var lastBitmapColorLogAt = 0L

/** 位图字体颜色诊断日志的最小间隔（比 CPS 那条宽松：它只是排查用） */
private const val BITMAP_COLOR_LOG_INTERVAL_MS = 3_000L

/**
 * **位图字体的颜色诊断日志**（2026-12-13）。
 *
 * ============================================================
 * 为什么需要它
 * ============================================================
 * 用户报了 "位图字体 + 柔光模式，光晕始终呈白色"，而且反复修不好。
 * 根因是**三层颜色**里有一层的 RGB 被忽略了：
 *
 * | 层 | 颜色来自 | 谁读它 |
 * |---|---|---|
 * | 配置里的文字色 | `CustomLayout.textColor(...)` | 正文层 |
 * | 配置里的阴影色 | `CustomLayout.shadowColor(...)` | 阴影层 |
 * | **抠洞层** | 曾写死 `Color.White` | **`Modifier.blur` 采样时会读** |
 *
 * 前两层光看屏幕能猜，第三层完全看不见 —— 所以把三个值一起打出来。
 *
 * ⚠️ 只在**真的用位图字体**时打（矢量字体没有这个坑，没必要占日志）。
 * ⚠️ 节流：每 [BITMAP_COLOR_LOG_INTERVAL_MS] 最多一条。
 */
private fun logBitmapShadowColor(
    component: CustomComponent,
    bitmapFontId: String,
    textColor: Color,
    shadowColor: Color,
    isHard: Boolean,
    bitmapSoftGlow: Boolean,
    useRealBlur: Boolean,
    shadowSpan: Float,
) {
    /* 没用位图字体就没什么可诊断的 */
    if (bitmapFontId.isBlank()) return

    val now = System.currentTimeMillis()
    if (now - lastBitmapColorLogAt < BITMAP_COLOR_LOG_INTERVAL_MS) return
    lastBitmapColorLogAt = now

    AppLog.i(
        TAG,
        "位图字体颜色 [${component.id}] " +
            "文字=${textColor.toArgbHex()} " +
            "阴影=${shadowColor.toArgbHex()} " +
            "路径=${renderingPathOf(isHard, bitmapSoftGlow, useRealBlur)} " +
            "半径=$shadowSpan",
    )
}

/**
 * 这一刻**实际走的是哪条阴影渲染路径**（诊断日志用）。
 *
 * ⚠️ 抽成函数而不是在日志字符串里写 `when`：`when` 嵌在字符串模板里
 * 嵌套引号会很难读，而且这里的分支顺序就是**优先级**（硬阴影 > 位图柔光 >
 * 矢量 blur > 内部副本），值得单独放一处。
 */
private fun renderingPathOf(
    isHard: Boolean,
    bitmapSoftGlow: Boolean,
    useRealBlur: Boolean,
): String = when {
    isHard -> "硬阴影(偏移副本)"
    bitmapSoftGlow -> "位图柔光(模糊矩形)"
    useRealBlur -> "矢量柔光(realBlur)"
    else -> "柔光(内部副本)"
}

/**
 * 把颜色打成 `#AARRGGBB` —— 带 alpha 才能看出"是不是半透明导致的发白"。
 *
 * ⚠️ 分开写而不是 `Integer.toHexString(toArgb())`：后者不会补零，
 * `0x00FF0000` 会打成 `ff0000`，看起来像不透明的红色。
 */
private fun Color.toArgbHex(): String {
    val a = (alpha * 255f).toInt().coerceIn(0, 255)
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X%02X".format(a, r, g, b)
}

/**
 * 生成**CPS 自诊断报告**（调试页直接显示，不依赖日志）。
 *
 * ============================================================
 * 为什么做成面板而不是日志
 * ============================================================
 * "CPS 不显示数字"这类问题涉及三层：文字里的模板是什么、
 * 模板里的键码翻译成了哪个槽位、那个槽位这一刻的数值是多少。
 * 光看悬浮窗只能看到最后一层的结果（一个和模板一样的字符串），
 * 分不清是"没写占位符""翻译不出来"还是"数值确实是 0"。
 *
 * 日志能说清，但要用户去翻日志、还可能被级别/关键字过滤挡掉、
 * 更会被后续日志挤出缓冲区 —— 这不行。所以直接在调试页把三层摆出来。
 *
 * @param configs 要诊断的配置（调用方给"开着悬浮窗的"或全部）
 * @param cpsBySlotOf 取某份配置当前的 CPS 快照
 */
fun cpsDiagnosticReport(
    configs: List<KeyStrokesConfig>,
    cpsBySlotOf: (String) -> Map<String, Int>,
): String {
    if (configs.isEmpty()) return "没有可诊断的配置"

    return buildString {
        configs.forEach { config ->
            val snapshot = cpsBySlotOf(config.id)
            val components = config.custom.components
            val slotMap = KeyLayout.codeToSlotMap(config)

            appendLine("配置「${config.name}」(${config.id.take(8)})")
            appendLine("  CPS 计数：${if (snapshot.isEmpty()) "（还没有任何点击）" else snapshot.toString()}")
            appendLine("  键位映射：${slotMap.entries.joinToString { "${it.key}→${it.value}" }}")

            if (components.isEmpty()) {
                appendLine("  组件：无")
                appendLine()
                return@forEach
            }

            /*
             * 只列出**文字里写了占位符**的组件 —— 那才是会显示 CPS 的。
             * 用与渲染同一个判据（CustomLayout.primaryTextOf + hasCpsPlaceholder），
             * 两边判据不同的话，这个面板会与实际显示对不上，那它就白做了。
             */
            val withPlaceholder = components.filter {
                CustomLayout.hasCpsPlaceholder(CustomLayout.primaryTextOf(it))
            }

            if (withPlaceholder.isEmpty()) {
                appendLine(
                    "  组件：${components.size} 个，但**没有一个写了 (cps) / (cps2) 占位符**" +
                        "（CPS 就是靠占位符显示的，没有占位符就没有 CPS）",
                )
                appendLine()
                return@forEach
            }

            withPlaceholder.forEach { component ->
                val template = CustomLayout.primaryTextOf(component)
                val keyCodes = CustomLayout.cpsKeyCodesOf(component)
                /*
                 * ⚠️ 用 `CpsCounter.cpsBucketOf`（与采集、与渲染**同一个函数**）:
                 * 自定义 Key 的手柄/任意键码会记在 `@code:<码>`，
                 * 只查 `codeToSlotMap` 的话这里会误报"翻译不出来、数值 0"——
                 * 而屏幕上其实是正常的，诊断反而把人带偏。
                 */
                val slots = keyCodes
                    .mapNotNull { CpsCounter.cpsBucketOf(config, it) }
                    .distinct()
                val value = slots.sumOf { snapshot[it] ?: 0 }
                val resolved = CustomLayout.displayText(component, value)

                appendLine(
                    "  组件 ${component.id}：" +
                        "模板 \"$template\"" +
                        " → 键码 ${if (keyCodes.isEmpty()) "**无**（这个组件没有可用的按键映射）" else keyCodes.toString()}" +
                        " → 槽位/桶 ${if (slots.isEmpty()) "**翻译不出来**（这些键不在这份配置的键位映射里）" else slots.toString()}" +
                        " → 数值 $value" +
                        " → 显示 \"$resolved\"",
                )
            }
            appendLine()
        }
    }.trimEnd()
}

/**
 * 把这一段文字的**三层信息**打出来（见调用处的说明）。
 *
 * 节流到每秒最多一条：这段代码在悬浮窗的每一帧都会跑。
 * 调试页有对应的面板（[cpsDiagnosticReport]），日志只是留个历史。
 */
private fun logCpsDiagnostic(
    component: CustomComponent,
    template: String,
    resolved: String,
    value: Int,
    cpsBySlot: Map<String, Int>,
    slotIdOf: (Int) -> String?,
) {
    val now = System.currentTimeMillis()
    if (now - lastCpsLogAt < CPS_LOG_INTERVAL_MS) return
    lastCpsLogAt = now

    val keyCodes = CustomLayout.cpsKeyCodesOf(component)
    val slots = keyCodes.mapNotNull(slotIdOf).distinct()

    AppLog.i(
        TAG,
        "CPS 诊断：组件=${component.id} 模板=\"$template\" " +
            "键码=$keyCodes " +
            "槽位=$slots " +
            "数值=$value " +
            "显示=\"$resolved\" " +
            "可用槽位=${cpsBySlot.keys}",
    )
}

private const val TAG = "CustomKey"


/**
 * 预览里时间占位符的**固定时刻**：`12:34:56`（2026-12-12）。
 *
 * ============================================================
 * 为什么是这三个数
 * ============================================================
 * 三位各不相同 ⇒ 用户一眼就能看出 `(HH)` / `(mm)` / `(ss)`
 * 分别对应文字里的哪个位置。用 `11:11:11` 那种全同的反而分不清。
 *
 * ⚠️ 与 `(fps)` 预览固定 120 是同一个思路：
 * **预览静态、实际动态**。秒针在预览里跳没有意义，还拖慢重排。
 */
val CLOCK_PREVIEW_MILLIS: Long = Calendar.getInstance().apply {
    /* ⚠️ 日期随便给一个，只要时分秒是 12:34:56 就行 */
    set(2000, Calendar.JANUARY, 1, 12, 34, 56)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis


/** CPS 诊断日志的最小间隔 */
private const val CPS_LOG_INTERVAL_MS = 1_000L

/*
 * 这里原本还有一份私有 `lerpArgb`，而且**名字与 KeyGrid 里那个相同、语义却不同**
 * （那个返回 ARGB 整数，这个返回 Color）。两份分头维护的结果就是：
 * 自定义 Key 这边漏掉了描边与阴影的插值，同一个"颜色渐变"动画
 * 在两个样式下表现不一致。
 *
 * 现在统一用 [ColorLerp.kt] 里的 `lerpColor`（返回 Color）与
 * `lerpArgb`（返回 Int），按需要挑一个。
 */
/**
 * 自定义 Key 的真模糊半径倍数。
 *
 * 与按键样式的 `KeyGrid.REAL_BLUR_RATIO` 取同一个值 ——
 * 两个样式的"柔光"观感必须一致，否则同一个阴影大小在两个样式下
 * 一个糊一个锐，用户会以为是 bug。
 */
private const val CUSTOM_REAL_BLUR_RATIO = 0.5f
/**
 * 画布一边的 dp 值，**夹到 Compose 能表示的范围**内。
 *
 * ============================================================
 * ⚠️⚠️ 这个夹子是崩溃防护，不是美观调整
 * ============================================================
 * Compose 的 `Constraints` 用 `Short` 存尺寸，上限是 **32767**。
 * 超过就抛：
 * ```
 * IllegalArgumentException: Can't represent a width of 32767 and height of 32767 in Constraints
 * ```
 *
 * 幂等放大时 `scale = fitScale × zoom`，两者各自最大 6 倍、**乘积 36 倍**，
 * 内容包围盒一大就必然突破。
 *
 * ⚠️ 取 `COMPOSE_MAX_SIDE_DP` 而不是 32767：那个上限是**像素**，
 * 而这里算的是 dp —— 高密度屏（density 3+）下
 * 10000dp × 3 = 30000px 就已逼近上限。留足余量。
 *
 * ⚠️ 非有限值（NaN / Infinity）也要挡：`size(NaN.dp)` 同样会崩。
 */
private fun clampedCanvasSide(dp: Float): Float {
    if (!dp.isFinite()) return 0f
    return dp.coerceIn(0f, COMPOSE_MAX_SIDE_DP)
}

/** 画布单边的保守上限（dp）。见 [clampedCanvasSide] 的推导 */
private const val COMPOSE_MAX_SIDE_DP = 8_000f
/* 位图柔光的实现已收进 `BitmapSoftGlow.kt`（键盘/手柄/触屏/自定义 Key 共用）。 */
