package com.something.sthkey.ui.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.something.sthkey.R
import com.something.sthkey.ui.component.SettingRowSurface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/**
 * **支持的人**（2026-12-20）。
 *
 * ============================================================
 * 数据
 * ============================================================
 * 名单在 [supporters] 里 —— 每条是「名字 + 头像资源」。
 *
 * ⚠️ **头像是 40dp 的圆形**（与列表里 `IconTile` 同一尺寸，列表观感统一）。
 *
 * ⚠️ **头像图片放 `res/drawable-nodpi/`**（与 `donate_qr.png` 同一处）——
 * 那里**不按密度缩放**，一张 128px 的图在任何屏幕上都是 128px 原图。
 * 头像只有 40dp，**用有损 WebP** 就够（省体积）。
 *
 * ⚠️ **整行不可点**（用户要求："点击不做交互，简单一些"）——
 * 所以这里**没有** `clickable`、没有 ripple。
 *
 * ⚠️ 列表为空时**整节不显示**（`if (supporters.isEmpty()) return`）——
 * 现在就是空的，等名单补上自动出现，不用改调用方。
 */
data class Supporter(
    /** 显示的名字 */
    val name: String,
    /** 头像资源（`res/drawable-nodpi/` 里的图） */
    @DrawableRes val avatar: Int,
)

/**
 * 支持者名单（2026-12-20）。
 *
 * ============================================================
 * ⚠️ **按加入时间排**（不是字母序、也不是排名）
 * ============================================================
 * 顺序来自用户提供的 `supporter.zip` 里各文件的**时间戳**
 * （最早加入的在最前面）—— 由 `supporters` 的调用方在标题下方
 * 用 `SectionHint(..., essential = true)` 注明「顺序不代表排名」，
 * 免得误读成排行榜。
 *
 * ⚠️ 资源名是 `supporter_01` … `supporter_19`（**按时间顺序编号**），
 * 显示名是头像的原文件名（去掉扩展名）——
 * 因为 Android 资源名不能有中文 / 特殊字符（`𝓩𝓮𝔂𝔁𝓲𝓽𝓱` 之类），必须做一次映射。
 *
 * ⚠️ 头像：`res/drawable-nodpi/supporter_XX.webp`，
 * **128×128、有损 WebP（质量 80）** —— 40dp 头像用不着无损，
 * 19 张合计约 59KB（原 JPG 约 1.4MB）。
 */
val supporters: List<Supporter> = listOf(
    Supporter(name = "茉子", avatar = R.drawable.supporter_01),
    Supporter(name = "Fire Fragments", avatar = R.drawable.supporter_02),
    Supporter(name = "凌海", avatar = R.drawable.supporter_03),
    Supporter(name = "法老", avatar = R.drawable.supporter_04),
    Supporter(name = "逍遥", avatar = R.drawable.supporter_05),
    Supporter(name = "棱沐", avatar = R.drawable.supporter_06),
    Supporter(name = "落颜", avatar = R.drawable.supporter_07),
    Supporter(name = "土豆", avatar = R.drawable.supporter_08),
    Supporter(name = "江南娘子9", avatar = R.drawable.supporter_09),
    Supporter(name = "Kaicyuu", avatar = R.drawable.supporter_10),
    Supporter(name = "穆雯", avatar = R.drawable.supporter_11),
    Supporter(name = "请输入文本", avatar = R.drawable.supporter_12),
    Supporter(name = "Willis_zzZ丶", avatar = R.drawable.supporter_13),
    Supporter(name = "缘安", avatar = R.drawable.supporter_14),
    Supporter(name = "元龙ovo_", avatar = R.drawable.supporter_15),
    Supporter(name = "愿意", avatar = R.drawable.supporter_16),
    Supporter(name = "aqua", avatar = R.drawable.supporter_17),
    Supporter(name = "𝓩𝓮𝔂𝔁𝓲𝓽𝓱", avatar = R.drawable.supporter_18),
    Supporter(name = "SHIMANO", avatar = R.drawable.supporter_19),
)

/**
 * 一行支持者：**头像（圆形 40dp）+ 名字**。
 *
 * ⚠️ 不可点（见 [supporters] 的说明）—— 没有 `clickable`。
 */
@Composable
fun SupporterRow(
    supporter: Supporter,
    modifier: Modifier = Modifier,
) {
    /*
     * ⚠️ **用 `SettingRowSurface`**（与 `SettingItem` 同一个行容器）——
     * 否则在 `SettingsCard` 里这一行**没有白底、没有圆角**，跟周围的行不一样。
     *
     * ⚠️ **`onClick` 传 null**（= 不可点）—— 用户要求"点击不做交互"。
     * 传了 onClick 会给整行加 ripple + 尾部的 ‹ 箭头，那不是我们想要的。
     *
     * ⚠️ `hasSubtitle = true`：按有副标题的内边距算高度（≥ 40dp 头像高，
     * 与 `SettingItem` 带副标题的行高一致）。
     */
    SettingRowSurface(
        modifier = modifier,
        onClick = null,
        hasSubtitle = true,
    ) {
        Image(
            painter = painterResource(supporter.avatar),
            contentDescription = null,
            /*
             * ⚠️ `Crop` 而不是 `Fit`：头像图不一定正方形 ——
             * 裁切填满圆、不变形；`Fit` 的话非正方形会留白边。
             */
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = supporter.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
