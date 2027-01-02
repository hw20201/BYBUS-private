# 胶囊与面板形变方案记录

核查日期：2027-01-01。针对 build.461 收回不连贯与滚动裁切反馈。

## 上游参考与选型

| 来源 | 核查内容 | 本项目采用方式 |
| --- | --- | --- |
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass/tree/28df770f7a7b4e5aec58b3a27e4e242c72739625)，原 kyant0/backdrop | `LiquidButton.kt` 将材质绘制与 `layerBlock` 位移/缩放分开；`LiquidToggle.kt` 用 `graphicsLayer` 移动选中胶囊。README 说明没有现成高层组件。 | 复用绘制阶段和图层变换的组织方式，保持轻量的外壳形变。 |
| [android/compose-samples：Jetsnack](https://github.com/android/compose-samples/tree/924e1b5587f54f1a8b48c39aee0f30c2f503f97d/Jetsnack) | `Snacks.kt` 与 `SnackDetail.kt` 组合 `sharedBounds`、共享裁切和独立内容渐显；部分内容使用 `scaleToBounds()`。 | 用同一过渡状态协调外壳、源胶囊内容与面板正文，避免两个控件分别出现。 |
| [Compose 官方共享元素定制说明](https://developer.android.com/develop/ui/compose/animation/shared-elements/customize) | `scaleToBounds` 以目标尺寸测量后变换，`RemeasureToBounds` 会在中间尺寸重新测量；`skipToLookaheadSize` 可避免文字重新排版。 | 正文按目标尺寸测量，外层图层按进度更新缩放和位置，正文测量约束保持不变。 |

项目使用 Compose BOM `2024.04.01`、Kotlin `2.0.0`、minSdk 26。所核查 AndroidLiquidGlass 提交使用更高版本工具链，现有 Compose 也早于原生共享元素 API；本次不升级整套依赖。玻璃着色器由本项目自行实现。

## 当前实现

- `PanelMorphSurface` 让一个不透明外壳从胶囊到面板再返回，外壳在到达胶囊端点前保持可见。
- `PanelMorphTransition.ownsSource` 在过渡准备完成后隐藏整个首页源控件，到达端点后交还，避免两层外壳交接时闪现。
- `HomeCapsuleContent` 由首页与移动外壳共用，图标、标题和更新标记一致；端点附近使用平滑淡入与缩放。移动时只用单层硬件阴影。
- `LaunchedEffect` 直接持有动画任务；快速关闭只保留朝向胶囊的速度。收回期间固定目标布局和拖动起点，避免异步内容高度变化造成跳动。
- 外壳保持固定测量尺寸，圆角与正文反向补偿图层缩放，正文围绕中心收束，换行位置不变。关闭时移除遮罩手势，移开正文的输入区域并补偿绘制位置。从 build.473 起，下拉超过阈值时从松手位置收回到原按钮，未达阈值时回弹。
- 滚动内容使用独立安全留白和有方向的边缘渐隐，首尾文字可完整滚入可见区。

纯几何/透明度测试和 Compose 逐帧、快速反向及滚动回归随代码维护。静态核对不能代替真实设备的视觉流畅度确认；构建与运行结果以本次 CI 和发布记录为准。

## build.463 的汉化更新玻璃与滚动上沿

对照代理应用的 Prism UI 底栏，关注背景在玻璃下滚动、边缘折射和标签独立绘制。Android 端核对了 [AndroidLiquidGlass 的底栏](https://github.com/Kyant0/AndroidLiquidGlass/blob/28df770f7a7b4e5aec58b3a27e4e242c72739625/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt)、[圆角镜片](https://github.com/Kyant0/AndroidLiquidGlass/blob/28df770f7a7b4e5aec58b3a27e4e242c72739625/backdrop/src/commonMain/kotlin/com/kyant/backdrop/effects/Lens.kt) 和 [Haze 的渐进模糊](https://github.com/chrisbanes/haze/blob/bb3757251505b1f1c350a1da0dfe9ebc4f3925b0/haze/src/commonMain/kotlin/dev/chrisbanes/haze/HazeProgressive.kt)。复用分层、圆角距离场和分区采样思路，在现有 Compose 版本上自行实现，未引入其他项目的代码或着色器。

- 列表占满可视区，底部操作浮在其上，按实际测量高度留出末行可滚动空间。可视区低于 240 dp 时按钮跟随正文滚动。
- Android 13 起对可见滚动层应用 AGSL。圆角边缘向内弯折采样，边缘少量色散，中心融合硬件模糊结果。上沿仅在上方还有内容时进行水平、垂直两遍渐进模糊。开合和拖动时停用滤镜。标题、按钮文字、点击反馈和首页形变都在滤镜之外。
- Android 12 在可见滚动层用渐变蒙版混合原图和模糊结果。Android 8 到 11 保留高遮盖率底色。全部路径不截取窗口，也不生成整张长列表位图。
- Android 35 设备用黑白分界和横条检查真实渲染像素，另测三种高度的按钮点击、末行留白、迁移顶栏固定、收回期间点击穿透与下拉滑出。真机耗电和帧率仍需实测。

## build.464 的竖条纹回归

build.463 的上沿模糊把越界采样固定到首行，少量字形像素会被重复使用。按钮边缘的位移在 16 dp 内从 11 dp 衰减到零，部分位置每向内走 1 像素，位移减少超过 1 像素。采样点在这一段会停留甚至倒退，细线被拉宽。旧的黑白分界和粗横条用例能验证有模糊和折射，但无法识别这种倒退。

- Android 13 起，上沿取向下的法线，按钮取实测圆角矩形的内法线。两处在同一遍着色中读取原始可视区，用同一条曲线计算偏移。折射宽度取 28 dp 与局部半径的较小值。位移不超过宽度的 22%，采样半径不超过宽度的 25%。平滑插值的最大斜率为 1.5，位移每像素最多变化 0.33 像素。按钮的采样半径在 22 dp 内增加最多 7 dp，每像素变化小于 0.48 像素，两者合计小于 1 像素。
- 上沿向正文逐渐减弱模糊，按钮由清晰的边缘过渡到磨砂中心。两处用对称的二维采样，超出可视区的点镜像折回。Android 12 的系统模糊也改用镜像边界。
- 像素回归增加 1 dp 首行黑线、按钮下方的 1 dp 细线和三段同向灰阶，同时检查上沿拖影、按钮上下边缘的取样顺序和三处折射的一致性。叠加每行的黑色覆盖率，区分边缘变淡的模糊与整行被重复拉宽的条纹。实体设备仍需用实际列表慢速滚动复核。

## build.465 的渐变与截图回归

- 面板开始滚动的前 32 dp 内，上沿折射范围和遮罩强度随滚动距离增长。遮罩前 8 dp 保持峰值，接着用 8 段插值淡出。滤镜在开合和拖动时继续工作，采样半径在可视区边缘缩小。Android 12 用透明边界和单独缓存的按钮蒙版。
- 汉化更新、应用更新和汉化源选择使用同一个悬浮区。按钮尺寸与滚动距离分别决定底部和上沿效果。取消按钮和进度位于可滚动的消息之外，选定来源后撤去悬浮区和底部留白。
- 设备回归在 10、12、14 dp 处按像素中心插值，区分曲线和线性淡出。滚动黑线经过实际汉化更新按钮时，对照按钮内的折射和外侧留白的原始位置。截图只包含测试数据，随构建证据保存在 `dist/evidence/panel-ui/screenshots/`。

## build.466 浮空面板、按钮阴影衔接与 FlowCat 参考

- 面板从按钮原位长成四边留白的浮空面板：宽度沿用 `LauncherLayout.panelWidth`（手机为窗口宽减 32 dp，两侧各留 16 dp），在安全区内上下各留至少 16 dp 并居中，不再贴住底部边缘。
- 形变外壳在缩放裁切层之外绘制与首页胶囊相同的双层软阴影（`SoftRelief.kt`），按进度与面板投影交接。到达胶囊端点时阴影与首页胶囊完全一致，因此收回时不再先消失再出现。
- 上沿改为 FlowCat Prism UI `FloatingHeader` 的连续渐隐：前 50% 保持不透明底色，后 50% 按 8 段 `Curves.easeInOut` 淡出，覆盖完整 32 dp 渐变区；移除上沿模糊采样与标题下方的分隔线。参考文件为 FlowCat 的 `plugins/prism_ui/lib/sheet_header.dart`。
- 悬浮操作栏参考 FlowCat 的 `LiquidGlassStyle.pill`（`plugins/prism_ui/lib/liquid_glass.dart`）：半透明着色面、上亮下柔的边缘高光；背景先用系统高斯模糊在圆角蒙版内模糊，再由运行时着色器做边缘折射与轻微增饱和。Android 12 仅使用圆角蒙版模糊，Android 8–11 使用高遮盖率底色。按钮文字和点击反馈始终在滤镜之外。
- 平台 elevation 阴影在半透明面容下方会透出为暗色内带和中间亮矩形，因此悬浮玻璃的投影改为只用 `setShadowLayer` 画在圆角轮廓之外，面内不再出现矩形或暗边。
- 形变外观另参考 Glasmio（`glasmio-glass` 与 `glasmio-ui`）的玻璃控件和菜单从锚点长成浮空面板的设计；本项目沿用自身的轻量外壳和 RenderEffect 管线，未引入 Glasmio 依赖。

## build.467 顶部渐隐遮住滚动裁切线

- 用户真机截图显示，build.466 上沿仍可看到首行文字被滚动视口裁断的横线：FlowCat 原本用 90% 起始不透明度，剩余 10% 足以露出 1 dp 的裁切线。
- `floatingHeaderStops()` 的平顶段改为 100% 底色，后 50% 仍按 8 段 `Curves.easeInOut` 淡出；滚动淡入长度 `glassFadeInHeight` 从 32 dp 缩短到 8 dp，保证在内容碰到视口上沿之前渐隐已完全生效（迁移页顶部内边距只有 10 dp）。
- 所有详情面板与迁移页共用 `PanelScrollRegion`，因此同一处修复覆盖所有页面。

## build.468 上端渐隐拉长、恢复柔和模糊与减少顶部留白

- 用户真机复测认为 build.467 的上端渐隐比旧版模糊更「短」，顶部留白也太多。`glassTopHeight` 由 32 dp 增到 56 dp：前 8 dp（`glassTopFlatHeight`）保持完全不透明以遮住视口裁切线，后 48 dp 按 8 段 `Curves.easeInOut` 淡出，过渡长度比原来的一倍还多。
- 上端重新加入引擎高斯模糊：与底栏共用同一遍 `maskedBlur`，蒙版是底栏圆角蒙版加上从顶部到底部的纵向 `LinearGradient`（随 `topProgress` 渐入），模糊半径 8 dp，随渐隐一起淡出。Android 13+ 的 AGSL 仍只对底栏做边缘折射与增饱和。
- 减少顶部留白：`PanelScrollRegion` 去掉上侧 8 dp 外留白、默认 `contentPadding` 顶部改为 0；详情页内容 Column 顶部内边距由 24 dp 减为 12 dp（迁移页仍使用自己的 10 dp）。`glassFadeInHeight` 保持 8 dp，确保内容到达视口上沿之前渐隐已完全生效。
- 回归更新：`PanelMorphTest.floatingHeaderFollowsFlowCatCurve` 改为 8 dp 平顶加 48 dp 八段曲线；`headerFadesInFromOnePixelAndClearsAtTheOrigin` 在 2/10/20/24/32/40/48/60 dp 采样；新增 `topBlurDissolvesContentBeforeTheBodyStarts`，验证上端模糊向下减弱、56 dp 之后内容恢复清晰且不再被模糊。

## build.469 数据迁移卡片的左右阴影

- 用户真机反馈：数据迁移页向上滑动时，页内小面板左右两侧的阴影消失。
- 原因：`PanelScrollRegion` 的滚动层开启 `RenderEffect`（上端渐隐模糊，滚动时生效），RenderEffect 会把图层内容裁到自身边界。数据迁移页的内容此前直接贴满滚动层宽度，卡片左右阴影位于图层边界之外，滚动时被裁掉；其他详情页内容自带 24dp（窄屏 16dp）左右内边距，阴影留在图层内，不受影响。
- 修复：`LauncherDetailSurface` 的数据迁移分支在外侧保留 `detailPadding - 16dp` 的水平留白，`MigrationScreen` 的 `MigrationViewport` 在 embedded 模式下给内容加 16dp 左右 `contentPadding`。卡片位置保持不变（仍距面板 24dp，窄屏 16dp），滚动层左右各多出 16dp 供阴影显示；同时把迁移页内容距标题的顶部留白降到与其他详情页一致的 12dp。
- 新增设备回归 `migrationCardsKeepSideRoomForTheirShadowsInsideTheScrollLayer`，断言卡片左右各距滚动层边界至少 12dp。
