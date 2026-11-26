# 更新日志 Changelog

> 注：自本条目起 `versionName` 重新对齐到 `build.gradle` 的真实构建号（当前 9.48 / versionCode 964）。下方 9.19 / 9.20 等条目为早期规划口径，代码实际提交以 git log 为准。

## 9.48 (2026-11-26)

- 一键修复已被旧版写坏的 M4A：此前 9.45/9.46 写封面会把 faststart 文件的 stco 偏移写错位，导致多首 m4a 无法播放；9.47 只保证"新写入不再写坏"，已有坏文件不会自愈。现封面工具页底栏新增「修复 M4A」按钮，扫描曲库里全部 m4a，只修正 stco/co64 偏移、不动封面和音频数据。
  - `repairM4aOffsets` 幂等：偏移已对齐的正常文件判 Healthy 不写盘；只有 min(stco) 未对齐 mdat 数据起点才修。结果分「修复 / 正常 / 失败」三类计数提示。
  - 复用 9.47 的统一平移公式与 256MB 安全护栏，流式 + 原子替换，失败原文件零改动。
  - 端到端验证：坏文件 shift=89715 精确补回、全部偏移归位；再修 shift=0（幂等）；正常文件 shift=0；异常偏移被护栏拦截。

## 9.47 (2026-11-26)

- 真正修好「M4A 写封面后无法播放」及连带症状（播放条下方 FLAC/M4A 格式与参数不显示）：
  - 定位：用户 77MB 的 faststart m4a（`ftyp→moov(1.08MB)→mdat(76.6MB)`）被 9.45/9.46 写封面后，stco 全部指向 moov 内部（`998137 < moovEnd=1087844`）而非 mdat，AAC 数据错位 → 无法播放；MediaExtractor 读不出有效 track → `SongSpecReader` 返回 null → 规格/格式栏空白。
  - 9.46 的修复有致命漏洞：用「off ≥ 旧 moovEnd」逐条判断再 +delta，对**已被写坏**的文件（stco 已偏小）判断为 false 直接跳过，越修越坏，用户装新版后仍无法播放。
  - 9.47 改为统一公式 `shift = 写入后 mdat 数据起点 − 当前最小 stco`，对 moov 内所有 stco/co64 整组无差别平移：未损坏文件 shift=delta，已损坏文件连上次漏加的字节（实测 89715，正好等于 covr 大小）一并补回。加 0≤shift≤256MB 安全护栏。
  - 端到端验证：用用户真实损坏文件复刻修复，4688 个 stco 全部回到 mdat 内（min=1087852=mdat 数据起点），mutagen 正常解析出时长 4789s / mp4a.40.2 / 44.1kHz。

## 9.46 (2026-11-26)

- 修复封面写入导致「MP3 写不进封面 / M4A 写入后不能播放」两处数据损坏：
  - **MP3**：`buildId3ApicFrame` 的 APIC 帧 `frameBodySize` 少算了 picture-type(1) 与 desc 结尾 NUL(1) 共 2 字节。播放器（含系统 MediaProvider）按偏小的 size 读取，JPEG 尾部被截断，报 `Input was incomplete`、封面写进去了却显示不出来。改为 `1+mime+1+1+desc+1+image`，与实际写入字节严格一致。
  - **M4A**：faststart 布局（`ftyp→moov→mdat`，在线下载的 m4a 多为此类）在 moov 前插入 covr 使 moov 增大 delta，其后 mdat 整体后移 delta，但 `stco/co64` 记录的是文件绝对偏移、未同步更新 → 播放器读到错位数据 → AAC 解码 `0x4006`/`substituting silence`、无声或杂音即「不能播放」。新增 `shiftMp4ChunkOffsets`，把偏移 ≥ 旧 moovEnd 的所有 chunk 同步 +delta（moov 在末尾的布局自动全部跳过，两种布局都正确）。承 9.45 流式防 OOM 与原子替换不变。

## 9.45 (2026-11-26)

- 修复 M4A 封面写入 OOM 崩溃：9.44 的 `embedM4aStream` 用 `file.readBytes()` 把整首歌读进内存、再开等大 `ByteArrayOutputStream`，221MB 的 m4a 直接撞穿 256MB 堆上限崩溃（`OutOfMemoryError`）。改为流式：只把 moov atom（几十 KB）读进内存重建 cover，音频数据用 64KB 缓冲在文件层面分段复制（`copyRange`），内存占用与歌曲总大小无关；moov 设 64MB 上限仅防损坏文件；捕获 OOM 转为友好失败不影响批量。临时文件 + 原子替换不变，失败原文件零改动。

## 9.44 (2026-11-25)

- 封面下载工具支持 M4A/MP4：此前 `AudioCoverEmbedder` 仅识别 flac/mp3，M4A 报「Format not supported yet: M4A」导致曲库 102 首歌全部无法嵌入。现新增 `embedM4aStream`，解析 MP4 atom 树 `moov→udta→meta→ilst→covr` 写入封面（JPEG type 13 / PNG type 14），已有 covr 则替换、重复自动去重。用临时文件 + 原子替换，任何异常都删除临时文件、原音乐文件零改动，不会损坏曲库。单曲 >220MB 直接拒绝防 OOM。单曲嵌入与「一键嵌入全部」均覆盖。（含 9.43 三行歌词下移）

## 9.43 (2026-11-25)

- 打开 VU 表时三行歌词下移：歌词块下方留白 34→14dp，歌词整体下移约 20dp 离开封面人像、不再重叠；下方 VU 表/进度条/控制条位置不变（weight(1f) 封面 Box 自动长高补齐）。关闭 VU 表的布局不变。

## 9.42 (2026-11-25)

- 沉浸封面羽化大幅收窄：顶 9→2%、底 24→5%、左右 12→3.5%。旧版过渡带太宽，白底封面（如王杰精选）被雾化一大圈、人像文字糊进雾里；现在只留极窄一圈柔化硬边，封面主体清晰锐利。保留 v9.41 的 130dp 下移。普通模式不变。

## 9.41 (2026-11-25)

- 沉浸模式封面顶部 padding 110→130dp：与歌名/歌手栏拉开间距，不再拥挤；仍保留四周羽化消分割线、封面完整不裁切、同图虚化铺底。普通模式不变。
- 歌词保存内嵌结果明确化：新增 lastEmbedOutcome（成功/失败/格式不支持/未尝试），保存后 Toast 区分「已内嵌音频」「已存 LRC（格式不支持）」「已保存」，授权弹窗仅在「格式支持但缺权限」时弹，不再无的放矢。中英双语。

## 9.40 (2026-11-25)

> `versionName` 9.40 / `versionCode` 956。①边缘灯对齐封面取色：`EdgePulseBand` 的色相原来取 `coverColors.firstOrNull`（调色板第一个色，可能是封面里某个偏红的小区域），导致边缘发红光、而按钮/歌词是绿色（同一首歌两种"封面色"）。改为统一走 `accentColor`（已经过 CoverTone.calm 收敛的封面主色，与按钮/歌词高亮/VU 表同源），真正对齐封面取色。②含 9.39 三行歌词字号放大（上/下一行 11→13sp、当前行 17→20sp、容器 80→96dp）。

## 9.39 (2026-11-25)

> `versionName` 9.39 / `versionCode` 955。关闭 VU 表后显示的三行歌词字号放大：`InlineLyric3` 上一行/下一行 11→13sp、当前行 17→20sp（halo 光晕层/逐字高亮/普通文本三处同步改，避免重影），容器高度 80→96dp 容纳更大字号。全屏歌词页、单行跑马歌词未动。

## 9.38 (2026-11-25)

> `versionName` 9.38 / `versionCode` 954。沉浸模式两处细节：①封面左右羽化从 5% 加宽到 12%——原左右矩形硬边仍怼在虚化背景上形成两条竖直分割线，加宽后两侧柔和溶进背景。②底部播放控制键去掉圆形底色：新增 `flatIcons` 参数，沉浸模式下上/下一曲与播放键容器透明、图标直接用封面色（不再是大块浅蓝圆压在画面上）；普通模式保持原有 Expressive 实心/色调圆按钮不变。

## 9.37 (2026-11-25)

> `versionName` 9.37 / `versionCode` 953。修 v9.36"封面太低、遮挡歌词"：v9.36 把封面垂直居中，顶部落在约 28% 处，歌名（8-11%）与封面间空一大块、下方封面压到歌词。本版把封面层从居中改为顶部对齐 + `padding(top = 110.dp)`，封面顶部紧接歌名/歌手下方开始（约 11-13%），不贴顶（v9.34 的 0% 太高）也不居中，给下方歌词/进度/控制键留足空间、不再遮挡。保留 v9.35 四周 DstIn 羽化消白底分割线、Fit 完整不裁切、同图虚化铺底。普通模式未动。

## 9.36 (2026-11-25)

> `versionName` 9.36 / `versionCode` 952。修 v9.34/v9.35 沉浸模式"封面位置太高、布局割裂"：上一版封面虽写了 align(Center)，但它嵌在 Crossfade 内容里、外层没有满屏容器，居中未生效 → 封面贴顶、只占上半屏。本版用 `Box(fillMaxSize, contentAlignment=Center)` 显式包裹封面层，实现真正垂直居中；叠加 v9.35 的四周 DstIn 羽化消掉白底硬边分割线。最终观感：一张完整方形封面垂直居中、四周同图虚化自然晕开、无分割线、上下连贯。保留 Fit 完整不裁切 + 同图虚化铺底；普通模式未动。

## 9.35 (2026-11-25)

> `versionName` 9.35 / `versionCode` 951。修复 v9.34 沉浸模式"布局割裂 + 明显水平分割线"：根因是完整封面层用 ContentScale.Fit 铺宽后，白底方封面的矩形硬边直接怼在下方灰绿虚化背景上，形成上半白块/下半灰绿两截。本版给完整封面层四周加 DstIn 渐变羽化遮罩（顶 0.09 / 底 0.24 / 左右 0.05，底边最宽重点消线，Offscreen 隔离不伤背景），让白底边缘柔和溶进同图虚化背景，上下连成一张图、分割线消失。保留 v9.34 的 Fit 完整封面 + 同图虚化铺底方案；普通模式未动。

## 9.34 (2026-11-25)

> `versionName` 9.34 / `versionCode` 950。沉浸模式按参考图重做（前几版方向反复，这次定稿）：参考图是「一张完整封面大图铺满全屏、标题歌词浮在图上、无独立小卡片」。v9.32 用 Crop 铺满把方形封面裁成大脸，v9.33 退回小卡片 + 大虚化背景，都不对。本版：清晰封面用 ContentScale.Fit 完整不裁切地铺满屏宽（任意比例封面整体可见、主体不被裁），上下留白由底层同图 40dp 虚化铺底填满，二者同图同色自然融合成整屏大图；不再画独立封面卡片（只留透明手势层）；柔和渐变护住标题/状态栏与歌词/控制键。普通模式未动。

## 9.33 (2026-11-25)

> `versionName` 9.33 / `versionCode` 949。修正 v9.32 的沉浸模式方向：v9.32 删掉了独立封面卡片、让背景图整屏铺满，导致「封面没了、背景当封面」（且 ×1.2 放大把主体裁切撑满全屏）。本版恢复方形封面卡片，并把尺寸收回完整显示（屏宽 0.88、不再 ×1.2 溢出），封面清晰完整；背景用同一张封面做 40dp 虚化（沉浸 alpha 0.72）作为氛围延伸，封面边缘轻羽化（band 0.08）自然溶进背景，柔和渐变护住标题与歌词——即"清晰封面 + 虚化同图背景"的融合效果。普通模式未动。

## 9.32 (2026-11-25)

> `versionName` 9.32 / `versionCode` 948。沉浸模式「封面与背景融合」：原实现是「模糊背景 + 悬浮方形圆角封面卡片」两层结构，改后沉浸模式直接用封面清晰铺满全屏（不模糊、scale 1f、alpha 1f、按屏幕宽度解码保证清晰，ContentScale.Crop 填满），去掉独立的方封面卡片、只保留透明手势层（点击进专辑/双击播放/横滑切歌照常），上下渐变压暗护住标题与歌词，实现参考图那种封面即背景、歌词浮在图上的效果。普通模式一行未动（仍是模糊氛围背景 + 方封面）。

## 9.31 (2026-11-25)

> `versionName` 9.31 / `versionCode` 947。补全西班牙语翻译：与俄语同样的问题，v9.29 的 values-es 只翻了 590 条，导致播放器、DSP/EQ、USB DAC 诊断、DJ、歌词、歌单、备份等界面仍是英文。本版以英文全集（1130 条）为基准补齐全部 539 条遗漏，西语资源达到 1130 条、与英文一一对应，占位符逐条校验一致，无英文残留。本版同时包含 v9.30 的俄语补全（values-ru 也达到 1130 条）。

## 9.30 (2026-11-25)

> `versionName` 9.30 / `versionCode` 946。补全俄语翻译：v9.29 的 values-ru 只翻了 590 条（按西班牙语 key 集合做基准），导致播放器、DSP/EQ、USB DAC 诊断、DJ、歌词、歌单、备份等界面仍是英文。本版以英文全集（1130 条）为基准补齐全部 539 条遗漏，俄语资源达到 1130 条、与英文一一对应，占位符（%1$s 等）逐条校验一致，无英文残留。

## 9.29 (2026-11-25)

> `versionName` 9.29 / `versionCode` 945。设置语言新增俄语。
>
> - AppLanguageManager.SUPPORTED 增加 "ru"，语言循环切换末位加入 Русский。
> - 新建 `res/values-ru/strings.xml`，翻译 590 条核心文案（含 DSP/EQ/Diagnostics/歌单/歌词/USB DAC 等），格式化占位符与英文逐条校验一致。
> - 10 种语言的 strings.xml 均补齐 `language_russian` 显示名（Русский / Russian / 俄语 / Ruso / Russe…）。
> - SettingsScreen 语言 when 分支增加 "ru" -> language_russian。

## 9.28 (2026-11-24)

> `versionName` 9.28 / `versionCode` 944。主界面右侧留白收紧。
>
> - 列表容器右缘 padding 52→28dp，行内右侧 padding 22→14dp（只收右侧，左侧封面位置不变）。
> - 修复三点按钮离右缘约 74dp、与 A-Z 索引之间空约 46dp 的问题；收紧后右侧总留白约 42dp，左右视觉平衡，A-Z 索引照常保留。
> - 仅改两处 padding 数值，不动任何功能与行结构。

## 9.27 (2026-11-24)

> `versionName` 9.27 / `versionCode` 943。长按/三点菜单新增「歌曲信息」详情页。

- 新增：所有页面的长按菜单与行尾三点菜单增加「歌曲信息」入口（tertiary 色 Info 图标），点击进入详情视图，顶部返回键回到菜单。
- 详情内容：歌名、歌手、专辑、时长、音频格式、位深、采样率、码率（`SongSpecReader` IO 线程懒读取）、BPM、调性、流派、文件大小、文件路径。音频规格读不到时自动省略对应行。
- 中英双语字符串；一处改动覆盖主界面/专辑/歌手/封面/文件夹/播放页/歌单等全部调用点。

## 9.26 (2026-11-24)

> `versionName` 9.26 / `versionCode` 942。给主界面歌曲行加一个显式的"更多操作"入口。

### 大白话这次改了啥
- **每首歌右边多了个三点按钮**：以前想给歌加歌单、删除、用 Lyrico 编辑，只能长按歌曲（这是个隐藏手势，很多人不知道）。现在每行的时长右边有个三点按钮，点一下就弹出同样的菜单，功能一模一样。

### 技术细节
- `SongItem` 新增 `onMoreClick` 参数（带默认值，不影响其他调用），时长列右侧加 36dp `IconButton`（Icons.Default.MoreVert，18dp，副文字色）
- 两个调用点（主列表 + 搜索结果）都接 `longPressSong = song`，复用现有 `AddToPlaylistSheet` 面板，操作功能与长按完全一致
- 复用已有 `action_more` 字符串（en: More / zh: 更多）

---

## 9.25 (2026-11-24)

> `versionName` 9.25 / `versionCode` 941。给长按歌曲弹出的菜单加背景模糊。

### 大白话这次改了啥
- **长按歌曲的菜单现在有毛玻璃背景**：以前长按歌曲弹出的"添加到歌单"菜单，背后主界面是清清楚楚的，只盖了一层半透明黑。现在弹出时背后的主界面会虚化成一团毛玻璃，菜单浮在上面，层次更清楚、也更好看。

### 技术细节
- 新增 `SheetBackgroundBlur`（SheetImmersiveStatusBar.kt）：ModalBottomSheet 是独立 Dialog 窗口，Compose 内容层糊不到窗口背后的主界面，改用 API 31+ 的 `Window.setBackgroundBlurRadius()` 做系统级真实模糊，复用现有 `findDialogWindow`
- 模糊半径 24dp；退出时清零恢复；API<31 不设置、保持原 scrim 暗化兜底（保留系统 dim，blur 万一不生效也不退化成全透明）
- `AddToPlaylistSheet` 内 `SheetImmersiveStatusBar()` 旁调用；主界面/专辑/歌手/封面/文件夹各页长按均走此组件，一处覆盖

---

## 9.24 (2026-11-24)

> `versionName` 9.24 / `versionCode` 940。接着 9.23 继续给设置页"减分类"。

### 大白话这次改了啥
- **分类砍掉一半的碎块**：以前"音频输出"里塞了 6 个小分类，其中"响度统一管理""自动增益"的标题条和它下面的开关名字一模一样（看着像重复贴了两遍），"蓝牙输出"下面又只有一个开关。现在把这三个合成一个"音效增强"分类，三张卡（蓝牙预补偿 / 响度 / AGC）还都在，只是不再各占一个标题条——音频输出从 6 个分类减到 3 个，页面短了一截。
- 开关的功能和位置都没变，只是标题层级清爽了。

### 技术细节
- 合并 `settings_bt_output` / `settings_loudness_norm` / `settings_agc` 三个 `ExpressiveGroupHeader` 为单个 `settings_sound_enhance`（图标 GraphicEq，Secondary tone）
- 三张 `SettingsCard` 保留、开关逻辑未改动；响度卡 tone 由 Primary 改 Secondary 以与所属板块一致
- 新增字符串 `settings_sound_enhance`（en: Sound enhancement / zh: 音效增强），其余语言 fallback 英文

---

## 9.23 (2026-11-24)

> `versionName` 9.23 / `versionCode` 939。这一版专修"设置页布局杂乱"，并对全站做了一次 M3 Expressive 合规审计。

### 大白话这次改了啥
- **不再"红绿灯"换色**：以前设置页从上往下滑，每个大板块的标题条颜色都不一样（棕、黄绿、青轮着来），看着很花。现在统一成同一个主色调，靠图标和标题区分板块，整页清爽很多。
- **卡片不再"透出壁纸"**：以前卡片是半透明的，能看见背后的专辑封面和字样透过来，字压在花花绿绿的背景上很难读。现在把卡片调成接近不透明，文字底干净了。
- **全站 UI 体检结果**：检查了所有界面，确认都已经统一在 M3 Expressive 上，没有残留的旧设计系统组件，不需要大返工。

### 技术细节
- `sectionContainerColor` / `sectionOnContainer`：21 个板块头由 Primary/Secondary/Tertiary 三色机械轮换，统一为 `primaryContainer` / `onPrimaryContainer` 单色系（保留 `SectionTone` 参数以便将来局部强调）
- `SettingsCard` 壁纸下卡片 alpha：`0.52f → 0.92f`，消除壁纸/封面透出对文字可读性的干扰
- M3 Expressive 合规审计：全站无 Miuix/Salt 残留导入；Switch 全部为自研 ExpressiveSwitch；Button 系列均为 M3 原生；硬编码色/圆角 <110 处且多为渐变与主题定义

---

## 9.22 (2026-11-19)

> `versionName` 9.22 / `versionCode` 938。这一版给音频引擎换了个更好的重采样滤波器，思路来自 reTONE 的公开技术资料。

### 大白话这次改了啥
- **换了个更高级的"变调处理器"**：当一首歌的采样率（比如 44.1kHz）和手机/耳放输出的采样率（比如 48kHz）对不上时，中间必须做一次"换算"（叫重采样）。以前用的是一个 33 抽头的普通滤波器（Blackman 窗），这次换成 85 抽头的更好的滤波器（Kaiser 窗，对标 reTONE 用的 86 抽头），换算时丢失/串进的杂音更少。
- **耳朵能感知多少？说实话——小比例换算（44.1→48）提升有限**（杂音抑制从约 −77dB 到 −79dB），因为原来那个也不差。真正的大优势在大比例换算（比如 192kHz 降到 48kHz）时才明显，而我们平时多数时候是"原采样率直通"，根本不换算。所以这版更像是"把地基换成了更好的材料"，日常听感变化可能细微。
- **还留了 1dB 余量**：重采样后音量略微降 1dB（乘 0.891），避免削波失真——这是 reTONE 的做法。

### 技术细节（给懂行的）
- `liboboe_bridge.so` 的 `getRsTab`：窗函数 Blackman → Kaiser（β=12.26526，A=120dB），新增 `rsBesselI0` 修正贝塞尔函数
- 核半长 `RS_L` 16 → 42（抽头 33 → 85，对标 reTONE 0.92.80 的 86 taps）
- 跨块历史缓冲 `8*64` → `8*96`（3 处声明 + 5 处调用），防止 85 抽头越界
- 新增独立模块 `retone_src.c/.h`（Kaiser 多相 FIR + 多级半带），已编译进 so，供后续大比例转换/4.0 精简版复用
- 从 reTONE 0.92.80 反编译还原的 IEEE754 常数全部核对正确（β、taps 公式、−1dB headroom=0.89125）
- 完整 CMake 构建 41/41 通过；真机播放高解析 FLAC 持续推进、无崩溃、无回归

### 已知差距（这次没动，如实说明）
- 我方已有 TPDF dither + USB 16bit 一阶噪声整形；reTONE 是 5-tap E 加权噪声整形（Lipshitz），阶数更高。原版确切系数在它的 .so 里反编译不到，公开资料只给了名字没给系数，所以没凭记忆乱写，避免把音质改坏。列为后续待补。

---

## 9.21 (2026-11-04)

> `versionName` 9.21 / `versionCode` 937。本轮聚焦封面浏览体验、常亮与切歌听感修复。

### 新增
- **3D 封面流（Cover Flow）**：Apple/iTunes 风格真立体封面浏览。中心封面正对，两侧封面绕靠中心边旋转约 70° 露出书脊厚度（立体 CD 盒子而非平面），向中心汇聚成走廊景深；近黑沉浸式背景 + 高斯模糊衬底；顶部专辑详情行与底部迷你播放器保留。
- **播放时常亮**：设置项开启后，播放页与全屏歌词页保持屏幕常亮；采用按 window 的引用计数，两页共用同一窗口、互不清除 `FLAG_KEEP_SCREEN_ON`，解决进入全屏歌词后不亮的问题。

### 修复
- **oboe 交叉淡化落点音量台阶**：B 轨预增益（preGain∈[0.6,1.0]）原在落点硬阶跃回 1.0（最大 +4.4 dB，听感「音量一下大一下」）。改为落点后 250ms 内由 1:1 直读出口把 output 按 preGain→1.0 线性爬坡，台阶摊平为无感斜坡。
- **手动切歌硬切开关**：手动上一首/下一首可绕过交叉淡化直接硬切（`manualHardCutEnabled`）。

### 优化
- 封面流 z 层级按「距中心步数」分级，中间封面恒在最前；per-item `remember(i)` 修复窗口滑动后状态错位导致的右侧遮挡与书脊朝向错乱。
- 沉浸模式封面放大、四边径向渐变与边缘灯贴边等多项播放界面打磨（见 git log）。

---

## 9.20 (2026-10-20)

> `versionName` 9.20 / `versionCode` 920。This release mainly fixes audio glitches and stability issues when playing through a USB external DAC.

### Fixes
- **Crackle/popping when using a USB DAC for long sessions**: Fixed the periodic noise that appeared after playing through a USB external sound card for a while. Long listening sessions now stay clean and stable.
- **More stable DAC connection**: Improved error handling when connecting and switching some external sound cards, reducing unexpected interruptions when plugging/unplugging or changing tracks.
- **Fixed "showing as playing but no sound"**: Corrected a playback-status misreport so the app no longer occasionally shows that music is playing when nothing is actually coming out.
- **Smoother transition into the player screen**: The blurred background now eases in gradually when you open the player instead of flashing once.

---

## 9.19 (2026-10-18 起)

> `versionName` 9.19 / `versionCode` 919。本版把环绕方案从「DTS（M/S 参数化近似）」升级为**实测双耳 HRIR 空间化**，并完成仓库整理与播放核心分包重构。

### 新增
- **HRIR 空间化（真·双耳环绕，替换 DTS）**：虚拟 5.1 环（FL/FR/C/SL/SR）各走一路 Resonance 式分块 FFT **HRIR 卷积器**，求和到左右耳；数据来自 IRCAM LISTEN IRC_1002_C 实测集（187 方向 × 256 taps @ 48 kHz），做方向插值（`hrtf_surround.cpp` + `hrtf_data.h` 由 `gen_hrtf_data.py` 生成，`liboboe_bridge.so` 已重编进 arm64-v8a）。
- **可拖动 3D 声场**：MSEB 页面新增声场拖盘（水平 = 方位 azimuth、垂直 = 俯仰 elevation），驱动 `hrtf_field_yaw` / `hrtf_field_pitch`；并带房间混响（`hrtf_reverb_enabled`）与近/远距离（`hrtf_field_distance`）。
- **仓库整理 + core/audio 分包重构**：播放核心拆到 `core/audio`（含 `dsp/` 子包），并把用户设备的实际设置**固化**为全新安装默认（见 `docs/default_settings.md`）。

### 优化
- 移除 `MusicService` 中 4 个零调用死方法、standby-bucket 空骨架（轻量清理）。
- 响度归一默认注释修正（默认关闭 / OFF，勿改回 true）。

### 说明
- **HRIR 空间化与 DTS 环绕互斥**：同一时刻只能开一个环绕模式（另含 5 点 HRTF 探针，三者互斥）。DTS 环绕（M/S）作为旧路径仍保留可切换；新方案在听感上更贴近真实声场，**推荐优先使用**。
- 环绕 / 双耳相关开关持久化在 `SharedPreferences`（`mseb` 存储）：`hrtf_spatial_enabled` / `hrtf_field_yaw` / `hrtf_field_pitch` / `hrtf_reverb_enabled` / `hrtf_field_distance`，与既有 `dts_enabled` / `dts_surround` / `dts_height` 并存。

---

## 9.0 (2026-10-12)

### 新增
- **ReplayGain 响度归一化**：读取音频内的 ReplayGain / 标签增益（`LoudnessTags`、`TagGainCache`），由 `LoudnessNormalizer` 统一到同一目标响度，切换专辑不再忽大忽小；扫描结果带本地缓存（`LoudnessCache`），二次打开秒开
- **歌词页玻璃浮层**：全屏歌词叠加毛玻璃浮层，滚动与遮罩更顺、可读性更好
- **交叉淡化体系升级**：
  - 按「混音小节数」设定过渡长度（不再只能用毫秒）
  - **智能对齐**：预扫静音段与副歌位置，自动挑更自然的过渡落点
  - **落点策略**：自然间隙淡出（默认）/ 吸附拍点（DJ 交接），可切换
- **DJ 混音模式**（V8.145）：独立的 DJ 效果链路
  - 切歌音效：scratch / sweep / drop（V8.216）
  - **低频交接 Bass-Swap**（V8.220）：出场曲低频先退、入场曲低频顶上，避免两段低频叠在一起发糊
  - 乐句级 **Automix Phrase Alignment**
- **过渡音效智能选择**（V8.346）：按 A/B 两曲的 BPM 差 / 时长 / 调性 / 能量挑选过渡效果，取代原先「八选一纯随机」（随机曾导致 BPM 差 20% 时误用变调下扫、慢歌被半拍切片切碎等错配）
- **独立 DJ 界面**（V8.357）：DJ 模式使用横屏 / 竖屏两套专用 surface（`DjLandscapeSurface` / `DjPortraitSurface`），与普通播放界面不共用控件，根治硬切与交叉淡化互相踩状态的问题
- **曲式结构与波形分析**：新增 `SongStructureAnalyzer`、`WaveformCache`，为落点选择与效果选择提供数据
- **Master Sync 影子模式**（V8.343）：观测并解算跨曲目 master 相位连续性，仅记录数据、不改变播放行为，用于验证后续 native 落点交棒的可行性

### 优化
- 交叉淡化监视器由「主线程 200ms 无条件心跳」改为条件调度，并带卡死自愈（`crossfadeBusySinceMs`）
- 调音设置（交叉淡化 / DSP EQ / MSEB / 音效）可导出 JSON 备份并在另一台手机载入

### 说明
- 该版本以「工作区整体快照」形式一次提交，包含 8.36 之后累积的大量改动（这批改动历史上没有逐次提交），细节无法拆分，统一归档在 9.0。
- 基础的交叉淡化开关早在 8.6 之前就已存在（见 8.6 条目），本次是这套体系的完整化与 DJ 化。

---

## 9.01 (2026-10-13)

> `versionName` 9.01 / `versionCode` 901。本版修「切歌时的两声"哒"」，并补齐 DAC 创意 DSP 开关体系。

### 新增
- **DAC / 创意 DSP 开关**（设置 →「USB DAC 独占」模块）：
  - **引擎 DSP（总闸）**：一键开 / 关整条创意 DSP 处理链。关闭后整条创意链被旁路为原声直通（bit-perfect），但到 DAC 的独占 / 低延迟传输通道保持不变；下方 5 个子开关各自保留独立状态。
  - **五个子开关**（各自独立控制，总闸为 ON 时生效）：低频置换（交叉淡入 Bass-Swap）、MSEB（主观均衡）、多段限幅器（Multi-band Limiter，过载保护天花板）、DTS 环绕（M/S）、AutoEQ（耳机修正）。
  - **原声直通（Direct passthrough，最高优先级）**：开启后绕过限幅与 softClip 保护，输出保持原样、最宽裕余量；此时 DAC 创意 DSP 整组开关自动锁定失效（附「已被原声直通锁定」提示）。
  - **防爆音淡入（软启动）**：150ms 淡入遮住 DAC 时钟重新锁定时的爆音；关闭则保持 bit-perfect 原样输出。
  - **硬件独占模式（Hardware Exclusive）**：USB DAC 走 bit-perfect 单流路径，与交叉淡化 / DJ 过渡互斥（开启时自动关闭二者并停掉引擎）。

### 修复
- **B 轨进场"哒"声**：过渡起点的接缝平滑（V8.473）本意是把「1:1 直读 → 引擎合成」的切源阶跃摊到 23ms 内，
  但它参考的上一个回调末样本（`g_xfadeLast`）**只在点击检测窗口内更新**，正常播放时窗口是关闭的。
  于是每次过渡一开始都拿上一个过渡的残留值（首次更是初始的 0）当插值起点，
  把 A 轨满音量在放的音乐换成一道「从寂静爬升」的 23ms 斜坡。
  真机数据：过渡起点 A 轨电平 `0.00000 → 0.00171 → 0.02754 → 0.13870 → 0.28279`（约 29ms 才恢复），
  B 进场区跨回调阶跃是过渡中段的 4.6 倍。改为每个回调都更新该参考样本后，
  起点电平恢复为 `0.26 / 0.42 / 0.56`（三次过渡实测），插值退化为无操作。
- **A 轨退场"哒"声**：落点的波形阶跃本来就是干净的（样本级 edge ≤ 0.02），
  问题在**速率**——Tempo Blend 把 B 轨拉到 0.93 倍速去对 A 的拍，
  但它自己的收尾逻辑只把变速比收敛到目标值 `to`（=1/rt）而不是 1.0；
  而负责「落点前把速度送回原速」的收敛块又明确排除了 blend 模式。
  落点后新轨改 1:1 原速直读，速度便从 0.93 硬弹回 1.0（**7% 跳变**）。
  另有一个附带缺陷：blend 的完成条件 `blendPos >= 0.999f` 实际不可达
  （位置变量只在 `pos < 1.0` 时存储，回调粒度会从 0.998 直接跳到 1.001）。
  改为 ramp 压缩到前 55% 完成、之后用同一套 smootherstep 把速度平滑送回 1.0（0.92 前收敛完）。
  真机数据：落点速度残差 `0.93040 (−6.96%) → 1.00000 (0.000%)`，两次过渡一致。
- **接缝探测降频**：`SEAMPROBE` 原为每 4 个音频回调采样一次（约 21 次/秒），
  在音频回调线程里做 `getTimestamp()` + 打日志、接缝后持续 6 秒——它本身就是音频线程负担的来源之一。
  降到每 32 个回调一次（约 0.2 次/秒），6 秒窗口仍有 5~6 个采样点。
- **诊断日志增强**：`XF-DBG` 增加首/末样本值（`fL/fR/lL/lR`），
  使过渡的进场与退场两个接缝都能离线测量样本级阶跃
  （此前只有落点之后有探测器，交叉淡化混音路径——也就是 B 进场那段——一个都没有）；
  落点速度残差日志同时打出收敛守卫状态，非零残差可直接看出是哪个条件挡住了收敛。

### 说明
- 本版不含 9.1（节拍网格量化 / 拍号 / Master Sync）的后续内容，那部分仍标注为开发中。
- 上述两项修复相互独立：B 进场那处影响所有过渡，A 退场那处仅在触发变速对齐（两曲 BPM 差得较多）时出现。

---

## 9.1 (2026-10-12，开发中 / 未发版)

> 这一版全部是**交叉淡化对拍精度**与**构建可复现性**的工程工作，`versionName` 仍为 9.0。
> 方案与真机数据见 `docs/DJ-BeatGrid.md`。

### 新增
- **P1 · A 轨触发点改用动态节拍网格量化**：原先触发点用「单一 BPM + 单一首拍」量化
  （`quantizeTriggerUpToBar`），变速曲或 BPM 有微小误差时会随过渡时长累积漂移
  （0.5% 误差 × 30 秒过渡 ≈ 150ms，听感就是「没对上」）。新增 `quantizeTriggerWithGrid()`，
  按触发点所在的**速度段**用量。带三道回退闸：grid 段数不足 / 置信度不足 / 该点找不到段 →
  一律退回原算法，**恒定速度曲行为与改造前完全一致**（占绝大多数，不回归）。
- **P2 · 每段拍号与重拍偏移**：native `BeatSegment` 增加 `beatsPerBar` / `downbeatOffsetMs`，
  每段发射从 3 个 int 扩为 5 个；Kotlin 侧按数组长度自动识别 3/5 两种布局，**旧 `.so` 与旧缓存
  都能正常工作**（旧缓存自动按 4/4、偏移 0 补齐）。A 轨触发延迟、A 轨量化、B 轨吸附三处
  统一改用段自己的拍号，为 3/4 拍曲子与「吸附到小节第一拍」铺好结构。
  ⚠️ native 检测本身仍输出 4/4、偏移 0，要产出真实拍号还需改检测算法。
- **P3 第一步 · Master Sync 真实同步**（默认关，`crossfade_master_sync`）：
  原先 `MasterSyncShadow` 只观测不解算（影子模式）。现在打开开关后，会算出「让落点踩在
  master 小节线上，过渡时长该平移多少毫秒」，并施加到三条触发路径（自动 / FLOOR / 手动）。
  刻意做得**很窄**：只改过渡时长、不动入场点与 native 参数，且量化到整拍后夹在 ±1 拍内
  —— 最坏情况只是过渡长短差不到一拍（8 小节约 19 秒里的 2.5%），不会破坏对拍本身。

### 修复
- **native 构建本来就是坏的**：`build_so_v8118.ps1` 传全局 `-fno-exceptions -fno-rtti`，
  但 Rubber Band（`Allocators.h` 用 throw）**和 oboe_bridge 自身**（`codecCallTimed` 等用
  try/catch 包 AMediaCodec 超时保护）都需要异常 → 根本编不出 `.so`。已从脚本去掉该开关，
  并在 CMakeLists 给 rubberband target 单独开 `-fexceptions -frtti`。
- **`liboboe_bridge.so` 重新生成**：1,889,352 → **893,440** 字节（hidden visibility 与
  `--gc-sections` 这次才真正生效，即 V8.118 脚本原本想要的配置）。P2 的 native 字段由此接通。
- **P3 修正静默失效**：`Song.filePath` 并非总是真实路径（`SongRepository` 有
  `fileUri.toString()` 的来源），而 `BpmKeyCache` 以真实文件路径为 key，导致查不到 BPM、
  整个调整静默返回 0。改为回退 `MasterSyncShadow.currentBpmF`，并在每个提前返回点补 warning 日志。
- **P3 折算基准错误**：原先用固定的 `masterBpmF` 把过渡时长换算成拍数，但过渡期间音频按
  **A 轨速度**走；A 轨偏离 master 时（MASTER SKIP 的曲子实测偏 10~21%）误差单向累积
  （真机首轮 7 个样本 err 几乎全为正、均值 1.24 拍）。改为用 A 轨真实拍长折算。

### 工程
- **`CMakeLists.txt` 从未进过版本库**：`.gitignore` 的 `*.txt` 规则把 app 与 analyzer 两个
  `CMakeLists.txt` 一起忽略了，导致新克隆无法重建 native。已加 `!**/CMakeLists.txt` 例外
  并把两个文件纳入跟踪；`cpp_build_v83/` 放宽为 `cpp_build*/`。
- `Crossfade: grid-quantize` 日志的 `useBpmF=%.2f` 因 `"a" + "b".format(x)` 的运算符优先级
  问题原样输出，已改为整体 `String.format`。

### 真机验证（Master Sync，两轮共 16 个样本）
- 第一轮（master=81.6，7 样本）：暴露上述「折算基准」与「静默失效」两个问题。
- 第二轮（master=72.1，9 样本，同一会话）：`err` 方向 3 正 / 6 负（首轮 5 正 2 负且都 >1.3 拍），
  **单向累积消失**；`|err|` avg 1.127 → 修正后 `|残留|` avg **0.362** 拍（改善 68%），
  残留 7/9 在半拍以内、无一超过 1 拍。
- 限幅维持 ±1 拍：放宽到 ±2 拍只能把最大残留从 0.74 压到约 0.15 拍，代价是过渡时长波动
  ±0.75s→±1.5s（8 小节过渡的 6.7%），不划算。
- 结论：P3 第一步达标。剩余误差主要来自 `MASTER SKIP`（BPM 偏离超 ±8% 的曲子锁不住），
  要进一步压低需做 P3 第二步（native 落点交棒，PLL 跨曲目持续锁相）。

---

## 8.36 (2026-09-09)

### 新增
- **液态进度条**：播放进度改为液态填充动效
- **文件夹批量加入歌单**：目录视图支持一次把整个文件夹的歌曲加入指定歌单

### 优化
- 歌单 BPM 扫描结果清理，剔除脏数据
- 灭屏 / 锁屏恢复时主动补推媒体元数据，避免桌面歌词与媒体卡片封面、歌名空白
- 代码整洁第一轮：移除死代码 `syncSessionMediaItem`、恒为真的 elvis 分支、冗余强转、未使用 scope

### 其他
- 仓库清理：移除误入库的本地备份文件，补充 `.gitignore` 规则

---

## 8.32 (2026-09-08)

### 新增
- 33d8 DAC 型号进白名单
- 歌单相关三项增强

### 优化
- DAC 连接改为状态机管理，拔出 / 重插不再爆音或卡死
- 壁纸自适应文字配色
- 音量步进与包体体积优化

### 修复
- FLAC seek 精度修正
- 蓝牙场景预加重处理（BT pre-emphasis）

---

## 8.6 (2026-08-26)

### 新增
- 交叉淡化时的封面过渡效果
- 播放队列自动滚动到当前曲目
- MSEB 预设支持删除

### 优化
- 多处交互动效打磨

### 修复
- VU 表数值抖动

---

## 8.3 – 8.5 (2026-08-22 ~ 2026-08-23)

> 这几个版本当时没在提交信息里写具体版本号，按提交时间归并如下。

### 音频
- MSEB 升级为 **10 段滤波器** + M/S 空间处理 + 瞬态整形（Transient Shaper） + 压缩器
- DAC **AutoEQ** 补偿曲线支持
- **UAC1 DAC 支持**（Qudelix-5K、Moondrop Chu II DSP），并修正 UAC1 描述符解析
- 移除旧的 DSP 预设体系，APK 瘦身

### 界面
- 浅色 / 深色 Material You 主题
- 文件夹浏览、多歌手拆分、UI 打磨

### 工程
- 新增独立的 NDK `.so` 构建脚本，忽略本地构建 / 备份目录

---

## 8.2 (2026-08-21)

### 新增
- **浅色模式**：设置内新增「外观」区段，一键切换浅色/深色主题（持久化），状态栏图标随主题深浅切换
- **文件夹多级浏览**：主界面新增「目录」视图，按卷根 → 子文件夹逐级下钻，子文件夹在上、歌曲在下分区展示，点顶栏 ▶ 递归播放整个文件夹（含子目录）

### 优化
- **多歌手拆分**：一首歌多个歌手（`/`、`、`、`,`、`&`、`feat.` 等分隔）可在播放界面逐一点击，分别查看对应歌手歌曲
- **播放界面背景**：封面模糊光晕更透明柔和，暗色压光更自然
- **迷你播放条弹出动画**：进入播放器时从底部上滑过渡，消除闪一下
- **深色模式开关可读性**：设置页开关关闭态轨道色由近黑改为浅灰，看得清

### 修复
- 文件夹浏览到第四级闪退（文件夹名含 `%` 导致 URL 解码异常）
- 全屏歌词页在浅色模式下文字/开关看不清（锁定深色）

---

## 8.1 (2026-08-19)

### 新增
- **全屏歌词界面升级**：平滑滚动（450ms 缓动 + 亚像素位移）、上下渐隐遮罩、右侧进度条
- **歌词显示自定义**：设置内新增「歌词显示」区段，字号可调（24/28/32）、可见行数可调（5/7/9）

### 优化
- **歌词当前行高亮**：由固定金色改为跟随主题 accent 色，视觉更统一
- **全屏歌词标题**：左上角由显示歌手名改为显示歌名（无歌名时回退歌手名），长歌名自动省略
- **边缘灯**：改为真实封面取色（红封面显示红色系，不再锁冷色）、流速 25 秒一圈、去光斑柔和过渡、低饱和呼吸
- **封面旋转动画**：切歌不再重置旋转角度，连续推进，暂停/熄屏时冻结当前角度

### 修复
- 歌词来源选择入口在「内嵌歌词读不到」时无法弹出的死循环问题

---

## 8.0 (2026-08-16)

### 新增
- **多语言支持**：设置内新增语言切换，支持 6 种语言（中文 / English / Español / 日本語 / 한국어 / Français），点一下即切，后续语言可扩展
- **应用更名**：应用名由「Moto 音乐」升级为 **Moto Music Premium**

### 优化
- **USB DAC 硬件音量**：对齐 Salt Player 实测适配，硬件 Feature Unit 衰减走通（TTGK 33C0 / Realtek 4BA6），不损 bit-depth 动态范围
- **无缝切歌**：修复 48k 歌曲切换卡顿 + 电流音（EOS 排空循环加 gRunning 判断、claim vs stream 状态分支修正）
- **主界面标题自适应**：长标题自动省略号截断，不再被操作按钮遮挡

### 修复
- 切歌多次闪退（MediaCodec looper 冲突 / 解码线程未退出即删底层对象）
- 同采样率切歌杂音（stopDecode 后 native 流指针错位）
- 电话/视频中断后音乐自动恢复（统一请求音频焦点）
- 固定媒体卡片播放/暂停按钮失效（playerCommands 缺失 PLAY_PAUSE）

---

## 7.2 及更早

（历史版本从略）
