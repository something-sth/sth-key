# 引入 miuix-nav：页面切换转场（淡黑 + 滑动）

> 2026-12-19 起草。**状态：规划中，已备份（git `972fc3a`）。**
> 参考实现：SukiSU 的 `manager/app/src/main/java/com/sukisu/ultra/ui/MainActivity.kt`
> + `ui/navigation3/Routes.kt` + `ui/navigation3/Navigator.kt`。

---

## 0. 为什么做这个

用户原话：

> 我想引入 miuix，这是一个放了很久的想法，之前写 miuix 一直因为底栏、Kotlin、
> compose 各种问题，最后都退回了，现在有能力了我想重新引入 miuix，不过我们已经忙活
> 一天了，完整的 miuix 不太好搞，我建议先引入 **miuix-blur**，把**预测性返回手势**、
> **页面切换的淡黑动画**给做了吧，这两个的话，前者放在主题设置页，后者**始终开启**，
> 参考 sukisu 的做法。

**先挑两样做**（不是完整 miuix）：

| 项 | 状态 | 说明 |
|---|---|---|
| **预测性返回** | ✅ **已完成** | 不是 miuix 的功能！见下 |
| **页面切换淡黑动画** | ⬜ **本文范围** | 需要 miuix-nav 的 `NavDisplay` |

### ⚠️ 预测性返回已经做完（且和 miuix 无关）

查了 SukiSU 源码才发现：**预测性返回是 Android 平台的 `OnBackInvokedCallback` 机制**，
不是 miuix 提供的。SukiSU 在 `KernelSUApplication` 里用 `HiddenApiBypass`
调 `ApplicationInfo.setEnableOnBackInvokedCallback(Boolean)` 运行时开关。

我们这边已经做完（commit `d45af40` + `972fc3a`）：

1. manifest `android:enableOnBackInvokedCallback="true"`
2. `core/system/PredictiveBack.kt` —— 封装隐藏 API 调用
3. `SthKeyApplication.onCreate` 按 `AppPrefs.predictiveBackEnabled` 应用
4. 主题设置页「系统」区 → 「预测性返回」开关（仅 Android 14+ 显示）
5. **`navigation-compose` 2.7.7 → 2.9.8**

### ⚠️ 第 5 条是真正的关键（踩过的坑）

第一版做完、用户开关了很多次都没反应。查文档才知道：

> 如需在 Navigation Compose 中使用预测性返回手势，
> **请确保您使用的是 `navigation-compose 2.8.0` 库或更高版本**。

我们的 `libs.versions.toml` 里是 `2.7.7` —— **版本不够，NavHost 根本不接入预测性返回**。
升到 2.9.8 之后立刻就好了（用户确认：「没问题了，有了」）。

> ⚠️ 选 2.9.8 而不是 2.8.x：2.9.8 的 release notes 有一条相关修复 ——
> *Improved NavHost to bolster against possible NullPointerExceptions caused by a
> race condition with predictive back.*
>
> ⚠️ 另外：`MainActivity` 里那个 `rememberNavigationEventDispatcherOwner()`
> 的注释说「2.7.7 的 NavHost 不提供这个 Local，所以手动补」——
> 2.9.8 的 NavHost 自己提供，这个手动补的 provider 现在是冗余的（保留无害，没动）。

---

## 1. 「淡黑动画」是什么

**是 miuix-nav 的 `NavDisplay` 转场效果**，不是自己写的遮罩。

SukiSU 的 `MainActivity`（用 `miuix-nav`，零依赖 `androidx.navigation3`）：

```kotlin
NavDisplay(
    backStack = navigator.backStack,
    effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
    onBack = { ... },
) {
    entry<Route.Main>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
    entry<Route.ColorPalette>(swipeDismiss = swipeDismiss) { ColorPaletteScreen() }
    ...
}
```

`NavDisplayEffects` 就是那个「淡黑」：

| 属性 | 默认值 | 含义 |
|---|---|---|
| `dimAmount` | **0.5f** | 最顶层之下的**全屏调暗遮罩**最大 alpha |
| `enableCornerClip` | true | 顶层 entry 运动期间以平滑圆角裁剪 |
| `cornerClipRadius` | 0.dp | 裁剪半径（`rememberNavSystemCornerRadius()` 跟随屏幕圆角）|
| `cornerClipMode` | Leading | 裁哪些角（`All` = 四角全裁，适合卡片类转场）|
| `backdropColor` | Unspecified | 所有 entry 图层背后的底色 |
| `blockInputDuringTransition` | false | 转场中途是否拦触摸 |

**转场本身**（滑动 + 视差）由 `NavTransitions` 预设提供，`MiuixDefault` 是：

> 全宽滑动 + 四分之一宽视差 + 被覆盖层轻微透明衰减

`scrimFraction` 曲线由上层的**转场**决定，`dimAmount` 只是**封顶**最大暗度。

---

## 2. 现状（我们项目）

| 项 | 值 |
|---|---|
| 导航库 | `androidx.navigation:navigation-compose:2.9.8`（刚升级） |
| 路由 | `SubRoutes`（`ui/AppNavigation.kt`）—— **字符串路由**，如 `"config_editor/{configId}"` |
| 转场 | `NavHost` 上已有 `enterTransition` / `exitTransition` / `popEnterTransition` / `popExitTransition`（全宽滑动 300ms） |
| 一级页 | `HorizontalPager` 三页（主页/配置/设置）—— **不是路由** |
| 导航调用点 | 53 处，**全部在 `MainActivity.kt`** |
| `kotlinx.serialization` | ❌ **没有**（miuix-nav 的路由**必须** `@Serializable`）|

### ⚠️ 这是最麻烦的一点

`miuix-nav` 的 `rememberNavBackStack` **硬性要求路由 `@Serializable`**：

> 对 `rememberNavBackStack` 的栈而言，`@Serializable` 是**硬性要求**而非软提示。
> key 类型未标 `@Serializable` 时，`rememberNavBackStack` 首次组合即抛 `SerializationException`。

所以要加 `kotlinx.serialization` 插件 + 依赖，并把 `SubRoutes` 的**字符串路由改造成 `@Serializable` 的 sealed interface**。

> ⚠️ 备选：`navBackStackOf`（纯内存栈）可以不序列化，但那就**失去「进程死亡后恢复返回栈」**。
> SukiSU 选了可序列化（它的 `Routes.kt` 每个路由都 `@Serializable` + `@Parcelize`）。

---

## 3. 要做的事

### 3.1 依赖 / 插件

- `gradle/libs.versions.toml` 加 `miuix = "0.9.4"`（与 SukiSU 同版本）
  - `miuix-nav = { module = "top.yukonga.miuix.kmp:miuix-nav-android", version.ref = "miuix" }`
- `app/build.gradle.kts`：
  - `implementation(libs.miuix.nav)`
  - 加 `kotlinx-serialization` 插件 + `kotlinx-serialization-json` 依赖
- **`miuix-nav` 的 minSdk 要求待确认**（miuix-blur 要 33；miuix-nav 大概率低得多）。
  若 > 28，则同 `miuix-blur` 那样用 `tools:overrideLibrary` 绕过（SukiSU 是这么干的）。

### 3.2 路由改造

现在的 `SubRoutes`（字符串）→ `@Serializable sealed interface Route : NavKey`：

```kotlin
@Serializable
sealed interface Route : NavKey {
    @Serializable data object Main : Route
    @Serializable data object Debug : Route
    @Serializable data object Theme : Route
    @Serializable data object About : Route
    @Serializable data object CaptureMode : Route
    @Serializable data class Doc(val docId: String) : Route
    @Serializable data class ConfigEditor(val configId: String) : Route
    @Serializable data class CustomEditor(val configId: String) : Route
    @Serializable data class GroupDetail(val groupId: String) : Route
}
```

**要改的调用点**（53 处，都在 `MainActivity`）：

| 现在 | 改成 |
|---|---|
| `navController.navigate(SubRoutes.THEME)` | `backStack.add(Route.Theme)` |
| `navController.navigate(SubRoutes.configEditor(id))` | `backStack.add(Route.ConfigEditor(id))` |
| `navController.popBackStack()` | `backStack.removeLastOrNull()` |
| `currentRoute == SubRoutes.MAIN` | `backStack.lastOrNull() is Route.Main` |
| `composable(route) { }` | `entry<Route.X> { }` |

### 3.3 NavHost → NavDisplay

```kotlin
NavDisplay(
    backStack = backStack,
    effects = NavDisplayEffects(
        cornerClipRadius = rememberNavSystemCornerRadius(),   // 跟随屏幕圆角
        /* dimAmount 默认 0.5f 就是「淡黑」 */
    ),
    onBack = { backStack.removeLastOrNull() },
) {
    entry<Route.Main> { ... }
    ...
}
```

⚠️ **`onBack` 要保留我们现有的返回语义**（比如"在配置/设置页按返回先回主页"那个 `BackHandler`）。

### 3.4 手势返回（可选，但 SukiSU 开了）

`entry<Route.X>(swipeDismiss = NavSwipeDirection.LeftToRight) { }` ——
**默认全部 `None`**（所有内置预设默认都不开），要按路由显式开。
SukiSU 的做法就是大多数路由开 `LeftToRight`。

---

## 4. 风险 / 未知

| 风险 | 说明 |
|---|---|
| **@Serializable 路由改造** | 53 处调用点 + 参数路由（`{configId}` → `data class`）都要改，**容易漏**（漏了编译报错，还算安全） |
| **一级页 pager** | 我们的三个一级页是 `HorizontalPager`（不是路由）—— 保留不动，`Route.Main` 里还是那个 pager |
| **`BackHandler` 语义** | `NavDisplay` 有自己的返回处理；我们那个「返回先回主页」的 `BackHandler` 要确认还生效 |
| **行为变化** | 转场从「全宽滑动」变成 `MiuixDefault`（滑动 + 视差 + 淡黑）—— 视觉上会变，是用户想要的 |
| **回退** | 已备份（git `972fc3a`）；不行就 `git reset --hard` 回去 |

---

## 5. 参考（SukiSU 源码，本地 `D:\Project\_sukisu\SukiSU-Ultra-main`）

| 文件 | 看什么 |
|---|---|
| `manager/app/src/main/java/com/sukisu/ultra/ui/MainActivity.kt` | `NavDisplay` + `NavDisplayEffects` + `entry<Route.X>` 的完整用法 |
| `.../ui/navigation3/Routes.kt` | `@Serializable sealed interface Route : NavKey` 路由定义 |
| `.../ui/navigation3/Navigator.kt` | `push` / `pop` 封装（**幂等**：已在栈上的 key 不重复推） |
| `manager/gradle/libs.versions.toml` | `miuix = "0.9.4"` + 各模块坐标 |
| `manager/app/build.gradle.kts` | `miuix-nav` 等依赖 |

官方文档：<https://compose-miuix-ui.github.io/miuix/zh_CN/guide/miuix-nav>

---

## 6. 完成标准

- [ ] 二级页进来/返回时有**淡黑 + 滑动**效果（`NavDisplayEffects` 默认 `dimAmount = 0.5`）
- [ ] 预测性返回（上一轮已做好）仍然工作 —— **不能因为换导航而坏**
- [ ] 所有 53 处导航调用点都改完，行为与现在一致
- [ ] 「返回先回主页」的 `BackHandler` 语义保持
- [ ] 低版本 SDK 不会崩（`miuix-nav` 的 minSdk 要求要确认）

---

## 7. ✅ 实施结果（2026-12-19 23:08 完成）

**已接上 miuix-nav**，用的是 `NavDisplay` + `NavDisplayEffects`（淡黑 + 圆角裁剪）。

### 关键发现 ①：`jvmTarget` 那个「不能调高」的担心是**误读**

- `app/build.gradle.kts` 里 `jvmTarget = 11` 的注释说「不要调高」，
  但那说的是**以前线上闪退的根因**（`List.removeLast()` 被编成成员调用）。
- ⚠️ 但注释里**也写了**：`jvmTarget = 11` **只管字节码版本，不改 Kotlin 解析
  `java.util.List` 时用的类库** —— 也就是说**那个风险在 jvmTarget=11 下本来就在**。
- **真正的防线**是 `AndroidApiSafetyTest`（源码级扫描 `.removeLast()` 等）
  + 用 `removeAt(lastIndex)` 的规约 —— **它跟 jvmTarget 是多少无关**。

所以 `jvmTarget` 调到 **21**（+ `compileOptions` 同步到 Java 21）：
- 968 个 class 用 `javap -c` 全扫过：**0 个**对 `java/util/List.removeLast` /
  `removeFirst` / `getFirst` / `getLast` 的引用 ✅
- `AndroidApiSafetyTest` 照常通过（1024 个单测全绿）✅

> ⚠️ 也就是说：**调高 jvmTarget 并不是"赌运气"** —— 上面那个扫描就是证据。
> 如果将来又出现此类调用，`AndroidApiSafetyTest` 会先失败。

### 关键发现 ②：`rememberNavBackStack` 是 inline（JVM 21 字节码）

miuix-nav 的 class 全是 major 65（JVM 21）。它大量函数是 `inline`：
- `rememberNavBackStack<Route>(...)` —— inline ❌
- `entry<Route.X> { }` —— 其实**不是** inline（`NavEntryBuilder.entry` 是普通成员）
- `NavDisplay` / `NavDisplayEffects` / `rememberNavSystemCornerRadius` —— 普通函数 ✅

**结论**：调高 jvmTarget 后 `rememberNavBackStack` 也能用了 —— 但**我第一版改成了
`navBackStackOf(Route.Main)`**（非 inline、纯内存栈），
所以现在的返回栈**不随进程死亡恢复**（回到 `Route.Main`）。

⚠️ 若要让返回栈可恢复（`rememberNavBackStack` 会走 `rememberSaveable` + 序列化），
可以把 `val backStack = remember { navBackStackOf(Route.Main) }` 换回
`rememberNavBackStack<Route>(Route.Main)`（**必须显式写 `<Route>`**）—— 见 `MainActivity` 里那段注释。
**这一版先保持 `navBackStackOf`**（改回来是 1 行，等确认没别的问题再说）。

### 改了什么

| 文件 | 改动 |
|---|---|
| `gradle/libs.versions.toml` | 加 `miuix = "0.9.4"`、`miuix-nav` 库、`kotlin-serialization` 插件 |
| `app/build.gradle.kts` | 加 `kotlin-serialization` 插件、`implementation(libs.miuix.nav)`；**`jvmTarget`/`compileOptions` → 21** |
| `ui/AppRoutes.kt` | **新建**：`@Serializable sealed interface Route : NavKey`（`Main`/`Debug`/`About`/`Theme`/`CaptureMode`/`Doc`/`ConfigEditor`/`CustomEditor`/`GroupDetail`） |
| `MainActivity.kt` | `NavHost` → `NavDisplay`；`composable` → `entry<Route.X>`；`navController.navigate` → `backStack.add`；`popBackStack` → `removeLastOrNull`；`isCurrentRoute(entry, …)` → `currentRoute == route` |

### 需要注意的行为变化

| 项 | 以前 | 现在 |
|---|---|---|
| 转场 | 全宽滑动 300ms（`slideIntoContainer`）| **miuix-nav `MiuixDefault`**（滑动 + 视差 + 淡黑 `dimAmount = 0.5`）|
| 圆角裁剪 | 无 | `rememberNavSystemCornerRadius()` |
| 进程死亡后返回栈 | 恢复（navigation-compose 自带）| **不恢复**（`navBackStackOf` 纯内存）—— 见上 |
| 返回键 | NavHost 自带 + 我们的 BackHandler | `NavDisplay(onBack = { backStack.removeLastOrNull() })` + 同一个 BackHandler |

### 测过的

- `:app:testDebugUnitTest` ✅ 1024 全绿（含 `AndroidApiSafetyTest`）
- `:app:assembleRelease` ✅
- 产物 `javap` 扫描 Java 21 集合方法引用 ✅ 0 个
- APK：`sthkey-2.9.0-miuixnav.apk`（BUILD_TAG `1219-230839`）

---

## 8. ⚠️ 第二次修正：NavDisplay 必须全屏（2026-12-19 23:20）

用户反馈：

> 状态栏和导航栏没有被计入动画，**圆角在中间**，这个意思，别乱猜

**根因**：`NavDisplay` 的 `modifier` 带了 `Modifier.padding(innerPadding)` ——
把**宿主容器**缩成了"内容区"（状态栏以下、导航栏以上）。

而 `NavDisplayEffects` 的**圆角裁剪 / 滑动 / 视差**都是按**宿主 `layoutSize`** 算的
（`NavDisplay.kt`: `modifier.onSizeChanged { layoutSize = it }`）——
圆角就切在"内容区"四角 = **屏幕中间**。

**修法**（与 SukiSU 一致 —— 它外层 `Scaffold { navDisplay() }` **丢弃** `innerPadding`，
页面里各自处理）：

1. `NavDisplay(modifier = Modifier.fillMaxSize())` —— **全屏**
2. 内边距移到**每个 entry 的内容**上：
   - `BlockInputWhenHidden` 加 `modifier` 参数
   - 每个 `entry<...>` 里 `BlockInputWhenHidden(..., modifier = contentPaddingModifier)`
   - `contentPaddingModifier` 定义在 `Scaffold { innerPadding -> }` 里
     （rail 模式只加 top/bottom，非 rail 四边 —— 保持原逻辑）
3. 遮罩层 `matchParentSize()` → 跟着 `Box` 走，挡的就是内容区（旧页面也是同样缩的）

### 结果

- 圆角裁剪切在**屏幕**的角（`rememberNavSystemCornerRadius()` 读设备屏幕圆角，
  不受 padding 影响）
- 内容仍避开状态栏/导航栏/底栏
- APK：`sthkey-2.9.0-miuixnav2.apk`（BUILD_TAG `1219-232021`）
