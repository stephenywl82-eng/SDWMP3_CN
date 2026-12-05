# Moto Music Premium（中文版 / 多语言）

> Android 高保真本地无损音乐播放器，主打 **USB DAC 独占直通** 的 Bit-Perfect 输出。
> 当前推荐安装 **`releases/apks/SDWMP4_自动调音R8版_v13.0_vc1017_20261205.apk`**（R8 混淆正式版，新增「自动调音」——按输出设备自动匹配 EQ：USB DAC 按型号匹配 AutoEQ 曲线、蓝牙按 codec 补偿、扬声器/有线走保守通用曲线，手动调 EQ 时自动让位；含智能电台全套（4 种能量弧线/种子歌单/Set 存档/跨轮去重）、DJ 队列不跳、Master Sync 统一节拍、POCO 扫描根治，versionCode 1017 / versionName 10.9，详见「版本与更新日志」）。上一代 R8 正式版 `releases/apks/SDWMP4_智能电台弧线风格R8版_v12.1_vc1017_20261205.apk` 仍保留作回退。

## 定位

面向发烧友的本地音乐播放器，核心是绕过 Android 系统 SRC 重采样，用手写 USB Host API 直连 DAC，实现无损、逐比特的输出；非 DAC 场景走 Oboe/AAudio 直连，全程不经过系统混音器。

它不是在线音乐 App：没有曲库推荐、没有电台，曲库就是你自己拷进手机的文件。换来的是**对音频链路每一个环节的完全控制**。

---

## 快速事实

| 项目 | 值 |
|------|------|
| `applicationId` | `com.sdw.music.player.cn` |
| `versionName` / `versionCode` | 10.9 / 1017（推荐产物 v13.0 R8 版，见 `releases/apks/`） |
| `minSdk` / `targetSdk` / `compileSdk` | 24 / 35 / 37 |
| 语言 | 9 种（10 个 locale：简中、繁中、English、Español、日本語、한국어、Français、Português、हिन्दी） |
| 模块 | `:app`（主工程，约 188 个 Kotlin 文件）、`:analyzer`（音频分析） |
| 播放核心 | 自研 native 引擎（`liboboe_bridge.so`），**已彻底移除 ExoPlayer** |
| UI | Jetpack Compose + Material You + MVI + Hilt + StateFlow |
| 媒体框架 | Media3 `MediaSessionService`（`MusicService`） |

---

## 主要功能

### 一、音频输出

- **USB DAC 独占 Bit-Perfect**：手写 USB Host API（USBDEVFS_CLAIM + ISO URB），44.1k/48k 双时钟切换，支持 16/24/32-bit
- **UAC1 / UAC2 双支持**：含 UAC1 描述符解析修正，已接入 Qudelix-5K、Moondrop Chu II DSP 等设备
- **已知 DAC 白名单 + 状态机**：按 VID/PID 识别并建立连接状态机，避免拔出/重插时的爆音与卡死
- **Oboe / AAudio 直连**：未知 DAC 的默认路径
- **硬件音量优先**：DAC 带 Feature Unit 音量时直接调 DAC，不在软件里削信号

### 二、解码

| 格式 | 解码方式 | 备注 |
|------|---------|------|
| FLAC | libFLAC 硬解（native） | 避开系统解码器把 24bit 强转 16bit 造成的字节错位与杂音 |
| ALAC | Apple 官方 ALAC 解码器（native） | Apple Lossless 直通 |
| WAV | dr_wav 直读 | 原生无损 |
| MP3 / AAC / M4A / Opus / OGG | MediaCodec | 有损格式走系统解码 |
| DSD (dsf/dsd/dff/dxd) | ❌ 不支持播放 | 仅识别格式标签，无 DSD 解码器 |

### 三、DSP 与调音

- **MSEB 心理声学 EQ**：主观维度（温度 / 厚度 / 人声远近 / 空气感 / 瞬态…）映射到 **10 段 native Biquad**，而非传统频段增益
- **13 维预设 + DSP 快照**：预设不再只是一组滑块，切换时压缩器 / 等响 / Crossfeed / DTS 环绕 / HRIR 空间化 / SpaceReverb 等模块开关一起跟着走
- **处理链路模块**：M/S 空间处理、瞬态整形（Transient Shaper）、压缩器（阈值/压缩比/启动/释放/补偿增益）、等响补偿、Crossfeed、DTS 环绕（M/S 旧路径）/ HRIR 空间化（实测双耳环绕）、空间混响
- **AutoEq 补偿曲线**：针对已收录机型的自动 EQ 修正（`AutoEqPresetManager`）
- **32 位浮点全链路**：解码 → float 环形缓冲 → float 域 EQ/音量 → 最后一刻才量化，中途不落地成整数

### 四、响度与 ReplayGain

- 读取 ReplayGain / 标签增益（`LoudnessTags`、`TagGainCache`），由 `LoudnessNormalizer` 统一目标响度，换专辑不再忽大忽小
- 分析结果带本地缓存（`LoudnessCache`），二次扫描秒开

### 五、元数据、封面、歌词

- **封面嵌入**：iTunes API 优先 + MusicBrainz Cover Art Archive 兜底；FLAC 写 PICTURE block、MP3 写 ID3v2 APIC 帧
- **封面读取**：FLAC / WAV 内嵌封面直接抽帧（`FlacCoverReader`、`WavCoverReader`）
- **FLAC 内嵌歌词**：读写 Vorbis Comment `LYRICS` 字段
- **歌词四级优先级**：`.lrc` → FLAC 内嵌 → 在线 LRCLIB → 手动编辑，可内嵌回音频文件
- **歌词页玻璃浮层**（V9.0）：全屏歌词 + 平滑滚动 + 渐隐遮罩 + 字号/可见行数可调

### 六、曲库与歌单

- 曲目扫描与排序（艺术家 / 专辑 / 曲目号）、A-Z 快速索引
- 歌单管理：新建、编辑、删除，文件夹递归播放、**文件夹批量加入歌单**
- 多歌手拆分：一首歌多位艺术家可分别点击查看
- 播放队列：自动滚动到当前曲目、交叉淡化过渡
- 播放状态与「最近播放」持久化，冷启动接着上次的位置继续

### 七、交叉淡化与 DJ 混音

- **交叉淡化总开关**：曲目间无缝过渡，过渡时长可调（默认 5 秒），另有最小间隔保护（`crossfade_min_gap_sec`，默认 25 秒）
- **小节数混音**：按「混几小节」而非「几毫秒」来设定过渡长度，跟着音乐走而不是跟着秒表走
- **智能对齐（Smart Align）**：预扫曲目的静音段与副歌位置，自动挑更自然的过渡落点
- **落点策略**：二选一 —— 自然间隙淡出（默认）/ 吸附到拍点（DJ 交接）
- **DJ 混音模式**：切换专用的 DJ 效果链路
- **切歌音效**：scratch / sweep / drop 等。
- **低频交接（Bass-Swap）**：出场曲低频先退、入场曲低频顶上，避免两首歌低频叠在一起发糊
- **乐句级 Automix 对齐**：按乐句而非小节做入口对齐
- **过渡音效智能选择**：不再八选一随机——按 A/B 两首歌的 **BPM 差 / 时长 / 调性 / 能量** 挑效果（参考 djay Automix 的思路）
- **独立 DJ 界面**：DJ 模式是横屏 / 竖屏两套专用界面（`DjLandscapeSurface` / `DjPortraitSurface`），与普通播放界面**不共用控件**
- **Master Sync（影子模式）**：跨曲目 master 相位连续性的观测与解算，当前只记录数据、**不改变播放行为**，用于验证后续 native 落点交棒的可行性
- 整套调音设置（交叉淡化 / DSP EQ / MSEB / 音效）支持导出 JSON 备份，换手机直接载入

### 八、分析与扩展

- **BPM / 音乐调性扫描**（`BpmScanner`、`BpmKeyCache`）
- **曲式结构分析**（`SongStructureAnalyzer`）、波形缓存（`WaveformCache`）、能量取色（`EnergyColor`）
- **STEM 插件接入**：通过 AIDL 总线对接外部 `com.sdw.stem.plugin`，做音轨分离（插件不可用时不影响主流程）
- `:analyzer` 独立模块负责离线分析任务
- 蓝牙编解码追踪（`BtCodecTracker`）

### 九、界面与系统

- 浅色 / 深色 Material You 主题、壁纸自适应文字取色
- 折叠屏分屏布局、壁纸自适应取色（背景光晕与文字配色随封面/主题调整）
- 桌面小部件、通知栏媒体卡片、媒体按键接管
- 无缝切歌（Gapless）、睡眠定时器、灭屏播放、音频焦点管理
- **播放时常亮**：设置开启后，播放页与全屏歌词页保持屏幕常亮（按 window 引用计数，两页共用同一窗口不互相清 flag）

### 十、封面流（Cover Flow）

Apple / iTunes 风格的真 3D 封面浏览（曲库「更多」菜单入口）：

- **立体 CD 盒子**：中心封面正对，两侧封面绕「靠中心的那条边」旋转约 70° 露出书脊厚度，组成一个带厚度的 3D 盒子，而非平面贴图
- **走廊透视**：两侧封面向中心汇聚、纵深渐远，形成 Cover Flow 标志性的「走廊」景深；近黑沉浸式背景 + 高斯模糊衬底
- **中间封面恒在最前**：z 层级按「距中心步数」分级，中心最高、两侧递减，右侧封面永远不会压在中间之上
- **跟手手势**：左右滑动切封面、实时跟手；松手后弹簧吸附到最近封面（临界阻尼、零过冲），停住后中间封面不跳动
- **窗口化渲染**：只组合中心 ±N 步封面，曲库很大也不卡
- 顶部保留专辑详情行、底部保留迷你播放器，只重做中间的封面流与背景

---

## 技术架构

```
文件 → 解码 → Ring Buffer(32768 帧 lock-free) → 32bit float 域处理 → 输出
```

### 输出路径（三层）

| 路径 | 说明 |
|------|------|
| Path 1 | USB Host Exclusive Bit-Perfect（已知 DAC 走白名单） |
| Path 2 | Oboe / AAudio 直连（未知 DAC 默认） |
| Path 3 | SimpleBasePlayer 兜底（仅做 MediaSession 外壳） |

### Native 层（liboboe_bridge.so）

> 原生音频引擎（C++）源码**不随本公开仓库发布**，存放于私有子模块 `SDWMP3_CN_native` / `SDWMP3_CN_analyzer_native`（见 `.gitmodules`）。公开仓库仅含预编译产物 `app/src/main/jniLibs/<abi>/liboboe_bridge.so`，直接随 APK 发货。

- `usb_audio_driver.cpp` — USB 音频驱动：12 URB 预队列 + phase accumulator（5/6 帧交替精确 44100Hz），16-bit TPDF 抖动
- `oboe_audio_engine.cpp` — Oboe/AAudio 播放引擎（解码调度、交叉淡化、输出回调）
- `flac_decoder_jni.cpp` — FLAC 硬解 + 内嵌歌词读取
- `alac_decoder_jni.cpp` — Apple Lossless 官方解码器
- `biquad_filter.h` — Biquad 滤波器组（10 段）
- `bpm_detector.*` — BPM 检测

### 架构模式

MVI + Hilt DI + StateFlow + Media3 MediaSession。

---

## 构建

```bash
# Debug（快速验证）
./gradlew assembleDebug

# Release（R8 混淆，约 20-25 分钟）
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`（约 11MB，R8 混淆；对应推荐产物 `releases/apks/SDWMP4_自动调音R8版_v13.0_vc1017_20261205.apk`）。

> Release 编译提示：R8 完成后 AGP 的 `mergeReleaseComposeMapping` 会写约 90MB 的 `mapping.txt`，偶发「拒绝访问」时删掉 `app/build/outputs/mapping/release/mapping.txt` 再增量重跑即可（R8 产物已缓存，约 4 分钟）。

> Release 编译前提：`proguard-rules.pro` 的 JNI keep 必须与 JNI 类真实 package 一致（当前为 `core.audio.engine.*` / `core.audio.analysis.*`），否则 R8 后播放会 `UnsatisfiedLinkError`；`mapping.txt` 里这几个类应显示「原名 -> 原名」。首次 release 编译会联网拉取 `org.jetbrains.kotlin:compose-group-mapping`（在 Maven Central，不在 Google Maven），需保证 Gradle 代理端口可用。

> 注意：本公开仓库**不含 C++ 源码**，原生引擎位于私有子模块（见上文）。日常构建只需打 Kotlin/Compose 应用壳，预编译的 `liboboe_bridge.so` 已在 `jniLibs/` 中随 APK 发货。若需改动 native，须在取得私有子模块访问权后，用对应 NDK 构建脚本（NDK r25b）独立编译 `.so` 并拷回 `jniLibs/` 再打 APK；Gradle 的 `externalNativeBuild{cmake}` 目前为注释禁用状态。

---

## 版本与更新日志

- **当前推荐安装**：`releases/apks/SDWMP4_自动调音R8版_v13.0_vc1017_20261205.apk`（11MB，R8 混淆正式版，versionCode 1017 / versionName 10.9，debug keystore 签名，与 debug 版共享签名可覆盖安装，签名已验证）。
  - R8 混淆后 8 个磁带 JNI native 方法（nativeSetTapeEnabled / nativeSetTapeParams / nativeResetTape / nativeIsTapeEnabled / nativeSetTapeTestSignal / nativeGetTapeTestLevel / nativeGetTapeRms 等）经 dex + so 符号双重确认原名保留，`-keepclasseswithmembernames native` 保底；设备实测 so 加载正常、无 `UnsatisfiedLinkError`。
  - 内置 `liboboe_bridge.so` 含磁带滤镜独立输出段（详见下方 v9.61–v9.93）；native 源码仅在本地私有目录构建，不入库。
  - 上一代 R8 正式版 `releases/apks/SDWMP4_R8混淆正式版_v9.60_20261130_2027.apk`（内置隐藏符号版 so，versionCode 967）仍保留作回退。
- 仓库 `versionName` / `versionCode`：10.9 / 1017（沙箱限制沿用，功能为 v13.0 自动调音全套）；git log 有逐次修复记录。
- 完整更新记录见 **`CHANGELOG.md`**（最新见 9.22，8.2 及更早同样收录）。其中几个值得注意的节点：

  - **v13.0**：自动调音（DSP 从手动调变自动调）—— 新增 `AutoDspEngine` 决策层，按当前输出设备自动给 EQ：USB DAC 拿 productName 模糊匹配 AutoEQ 全量型号库（真修正曲线）、蓝牙按 codec 档位（SBC 砍高频/AAC 轻提/高码率近直通）、扬声器/有线走 ≤2dB 保守通用曲线；强度可选轻柔/完整，preamp 按最大提升补偿防削波，切歌/换设备后台重算。手动调 EQ（图形/参数/AutoEQ 型号）时自动层让位，关掉开关恢复用户原曲线。逐曲响度补偿沿用已有 `LoudnessNormalizer`（AUTO 模式按曲库均值），不重复造轮子。全部经现成 `applyAutoEq` 双路下发，不碰 native/音频链路，日志记一句人话理由可解释。
  - **v12.1**：智能电台弧线风格可切换 + 两项打磨 —— 能量弧线支持 4 种风格（经典暖场到高峰 / 平稳背景 / 渐进走高 / 过山车大起伏），算法与 UI 共用同一曲线函数（看到的弧线就是听到的能量走向），设置页切换后即时重规划；另含**跨轮去重**（最近 60 首黑名单，续接不再绕回上一批歌）与**手动点歌同步**（队列点歌后游标同步、后续接在点的歌之后，幂等设计不误伤自动切歌）。✨ 键改为即时响应（点击立刻规划+Toast+高亮），DJ 走带键去圆形背景，弧线美化为主题色平滑曲线。
  - **v12.0**：新增「智能电台」—— 选一首种子歌（或限定某个歌单），一次规划整场无缝 Set，交给现成 crossfade 引擎逐首消费，引擎零改动、只换「下一首从哪来」。`SetPlanner` 按 Camelot 和声兼容 + BPM 平滑 + LUFS 能量弧线（暖场→爬升→高峰→收尾）综合打分，全局去重、确定性规划（同种子同序列）；**P1** 核心编排 + DJ 模式 ✨ 一键入口；**P2** DJ 走带键上方极简能量弧线指示（游标 + 阶段名 + 进度）；**P3** 种子歌单限定曲库 + Set 存档保存/加载复用（存路径，重排后仍可还原）。电台模式与 shuffle/普通逻辑完全独立，关掉即回原行为。
  - **v11.2**：DJ 队列「接下来怎么接」预览不再跳动 —— 去掉打开面板后每 5 秒用随机算法重算（同一首歌每轮随机出的三首都不同，像老虎机），改为打开时算一次即锁定、只在真正切歌时更新；真实切歌的随机选曲逻辑不变。
  - **v11.1**：DJ Master Sync 统一节拍时钟（治本 A）—— `masterBeats` 按固定 master BPM 累加，SKIP 曲目（偏离主速 10~21%）不再让 `masterBeat % 4` 小节线断层，落点折算同口径自洽；设置页 DJ 折叠新增「统一节拍时钟」开关（默认开、可关掉回退旧口径做 AB 对比）。
  - **v11.0**：POCO 扫描死锁根治（A+B）—— OEM 机型扫描阶段零本地 IO（跳过 `File.lastModified`/`probeDurationMs`/`containsVideoStream`/WAV 标签读取），退化成纯游标遍历；扫描锁改为带 token 的时间锁 + 20s 看门狗抢占陈旧锁，SKIPPED 返回已有缓存而非 0 首；新增首曲/每 50 首明细埋点。A/B 特化均在 `oemLenient` 分支内，正常机型（非 OEM）路径不受影响。
  - **v10.9**：POCO/小米扫描跑不完根治 —— 扫描前 `BpmKeyCache.init` 前置（原来空 map 缓存形同虚设）、缓存命中跳过逐首 duration/BPM 探测、OEM 机型跳过本地路径探测、CAS 并发去重（重复下拉直接返缓存）；每 50 首进度 + SUMMARY 增加 `durCacheHits/durProbes/bpmCacheHits/bpmProbes/cost` 埋点，设置页「扫描日志」可查看/复制。含 v10.0–v10.8（bit-perfect 标识/播放位置记忆、Lyrico 大封面回刷、封面串图修复、平板/手机横屏歌词布局与裁切修复）。
  - **v9.93**：磁饱和默认过高导致噪音 —— native `drive=1+sat×3`，sat 越高 tanh 削波越重、谐波失真像噪音；三档预设 sat 从 0.18/0.30/0.45 降到 0.05/0.08/0.12（drive 2.35→1.36），自定义默认 0.16→0.08，参数迁移 v4 强制刷新旧值。不动 so。
  - **v9.92**：歌词屏智能显示 —— 能完整放下就静态居中不裁切，超长才跑马灯滚动；段间空格收紧、去右端暗角。
  - **v9.90**：复古电平灯按低音节拍跳 —— 低频段能量加权 RMS + 快起慢落包络 + 峰值保持，L/R 独立；不动 so。
  - **v9.89**：磁带页多语言补全 —— 滤镜开关按钮、三种磁带类型名、插入封面占位全走 `stringResource`，10 个语言文件补齐。
  - **v9.87**：切歌动画去掉倾斜/透视改纯垂直；歌词改复古 LED 跑马灯无缝循环；R8 版已出。
  - **v9.78–v9.86**：卡带 1:1 实物几何复刻（双卷轴窗 + 封面标签 + 磁头开口 + 定位孔）、机械琴键、全屏沉浸、后台返回恢复磁带页、切歌抽出/放入动画；根治后台切回齿轮转速变慢。
  - **v9.73–v9.77**：VU 表替换为复古 LED 电平灯（直接对接音频诊断 `readBandLevels`，[21]/[22] 为 L/R RMS、[16] 为低频能量）。
  - **v9.68–v9.72**：根治开启滤镜后全是白噪音没歌声 —— 根因是 `g_tapeEnabled` 加入 `dspHasActiveEffects()` 连带激活默认开着的 DTS/EQ/限幅等未初始化节点；改为磁带滤镜完全独立 output 段，绝不碰复杂 DSP 链。VU/RMS 同步修复。
  - **v9.61–v9.67**：新增磁带滤镜（低通 + 底噪 + wow/flutter + 磁饱和），默认关闭、旁路不影响原音链；独立磁带机页面（双卷轴、VU/LED、磁带类型预设、BYPASS、参数滑块、播放控制）；修正 JNI `extern "C"` 符号导出与 R8 keep。
  - **v9.60**：外部 app（Lyrico 等）以 MediaStore content URI 调起播放时封面空白 —— `buildSongFromUri` 原来把 `albumArtUri` 写死为空，改为从 `ALBUM_ID` 构造 albumart URI。
  - **v9.59**：QRC 方括号逐字歌词 `[mm:ss.mmm]词…` 解析错乱 —— `LrcParser` 新增方括号逐字识别，兼容 Lyrico 写入格式。
  - **v9.58**：Lyrico 编辑保存歌词后播放页不刷新 —— 编辑返回后重新加载内嵌歌词。
  - **v9.56**：畸形空壳 covr 被当封面显示 —— 封面字节加魔数校验（JPEG/PNG/WebP/GIF/BMP）。
  - **v9.55**（native so）：单声道音频变快变尖（ch=1 上混为立体声）；配套 v9.53/9.54 的 48k/跨采样率切歌变快修复。音频链详情见 `SDWMP3_CN_音频链_v9.60_20261130/音频链说明.md`。
  - **v9.52**：横屏沉浸模式双封面修复。
  - **9.22**：重采样滤波器升级（Blackman 33 抽头 → Kaiser 85 抽头，对标 reTONE 的 86 taps，思路来自其公开技术资料）。小比例换算（44.1→48）提升有限，大比例换算优势更明显；新增独立 Kaiser 多相+半带模块 `retone_src.c/.h` 供后续复用；重采样留 1dB headroom 防削波。
  - **9.21**：3D 封面流（Cover Flow 立体 CD 盒子 + 走廊透视）、播放时常亮（window 引用计数，播放页/全屏歌词页共用）、oboe 交叉淡化落点音量台阶修复（B 轨 preGain 平滑爬坡，不再「音量一下大一下」）
  - **9.19**：HRIR 空间化（真·双耳环绕，实测 HRIR 替换 DTS）、core/audio 分包重构、死代码清理
  - **9.01**：修复切歌时的两声"哒"（B 进场 23ms 音频坑 / A 退场 7% 变速弹回）
  - **9.0**：ReplayGain 响度归一化、歌词页玻璃浮层
  - **8.36**：液态进度条、文件夹批量加入歌单、灭屏元数据补推
  - **8.32**：DAC 连接状态机、FLAC seek 修正、33d8 DAC 白名单、蓝牙预加重
  - **8.3–8.5**：MSEB 10 段 + M/S 空间 + 瞬态整形 + 压缩器、DAC AutoEQ、UAC1 DAC 支持、APK 瘦身

- 注：8.2 之后的版本历史上多是以「工作区快照」形式整批提交的，因此 CHANGELOG 里按版本区间归档，逐次提交的粒度无法还原；需要最细粒度请看 `git log`。

---

## 车机互联（当前状态）

- 暂无车机互联能力。
- 曾尝试接入 **Android Auto**，已停止：在测试设备（moto X50 Ultra / 国行 ROM）上无法通过 DHU 完成投影握手（`ActivityNotFoundException`，降级/重装/换模式均无效），判定为设备与 ROM 层面的兼容问题。
- 后续优先考虑 **百度 CarLife+**：该方案需要开发者在 CarLife 开放平台立项并获取官方 SDK，届时才能实施。

---

## 许可

本项目**公开部分**（Kotlin/Compose 应用壳、构建脚本、预编译的 `liboboe_bridge.so`）以 **Apache License 2.0** 发布，完整文本见根目录 [`LICENSE`](LICENSE)。

> 原生音频引擎（C++）**为私有代码、不随本仓库开源**，以 git submodule 形式引用私有仓库 `SDWMP3_CN_native` / `SDWMP3_CN_analyzer_native`（见 `.gitmodules`）。

当前用途为自用 / 本地分发，含 `MANAGE_EXTERNAL_STORAGE` 权限（用于歌词/封面写入共享存储），若上架 Google Play 需评估审核风险。

### 第三方组件许可

仓库内打包的第三方开源组件保留各自原有许可，不随本项目 Apache-2.0 而改变：

| 组件 | 用途 | 许可 |
|------|------|------|
| Rubber Band Library（私有 native 子模块 `rubberband/`） | 时间拉伸 / 变速不变调 | **GPL-2.0**（版权方另售商业许可） |
| Oboe（私有 native 子模块 `oboe/`） | Google 低延迟音频引擎 | Apache-2.0 |
| Apple ALAC（私有 native 子模块 `alac/`） | ALAC 解码 | Apache-2.0 |
| dr_flac / dr_wav | FLAC / WAV 解码 | 公有领域（public domain / MIT-0） |
| kissfft、Speex（rubberband 内置） | FFT / 残响等 | BSD-3-Clause |

> ⚠️ **GPL 注意**：Rubber Band Library 以 **GPL-2.0** 发布，并已静态链接进随本仓库公开发布的 `liboboe_bridge.so`。原生引擎 C++ 源码本身为私有、不公开，但 GPL 的义务随**已发布的二进制**生效：若你重新分发包含该组件的应用，须遵守 GPL 的 copyleft 义务（向用户提供对应源码等）。如不愿受 GPL 约束，可移除该组件，或向版权方购买商业许可（breakfastquay.com）。

---

# 通俗解读（给非技术朋友看）

## 一句话定位

**普通播放器，是「把你手机里的歌，经过系统加工后放出来」；这个播放器，是「帮你把手伸进 USB 耳放，把音乐原封不动地喂进去」。**

它不是「音乐 App」，是「USB DAC 的驱动 + 解码 + 调音」一体化的发烧工具。牺牲了曲库和在线功能，换来更接近录音室原声的干净声音。

---

## 一、音质：为什么它放出来「更接近原声」

**核心矛盾就一个：手机默认会「擅自加工」你的音乐。**

你手机里的 FLAC 无损，假设是 44.1kHz 采样率（CD 标准）。但手机系统内部的音频引擎，默认只认 48kHz，于是它会偷偷把 44.1k 的音频「换算」成 48k 再放出来。

打个比方：

> 你拍了一张 4K 高清照片，系统为了省事，先把它压缩成 1080p，再拉伸回 4K 给你看。分辨率数字没变，但细节已经丢了。

这个「换算」叫 **重采样（SRC）**，是所有普通播放器（包括 QQ 音乐、网易云）都在干的事。它引入的失真虽然小，但对发烧友来说，就是「数码味」「不够干净」的来源。

**这个播放器做的事，就是绕过这个加工环节。**

它自己写了一套 USB 驱动，直接跟你的 USB 解码耳放（DAC）对话，音乐数据一个比特都不改，原样送出去。这叫 **Bit-Perfect（位完美）**：44.1k 就按 44.1k 出，96k 就按 96k 出，16/24/32bit 各是各的，绝不动一个比特。

**一句话：普通播放器在「翻译」你的音乐，它是在「原样搬运」你的音乐。**

### 音质上几个「较真」的细节

- **舍入误差**：24bit 打包时，普通做法「直接砍小数」会让负半周波形整体偏一点点（-0.5 LSB 直流偏置），长期听会发死。它用银行家舍入（lrintf），四舍六入五取偶，消除偏置。
- **抖动（Dither）**：24bit 塞进 16bit 时，硬砍会出「量化毛刺」，它加极微小的随机噪声（TPDF 抖动）把毛刺抹匀。而且只在「降位」时才加，16bit 转 16bit 绝不画蛇添足。
- **硬件音量**：普通播放器调音量是在软件里「削」数字信号，损失动态范围；它发现 DAC 自带音量芯片时直接调硬件音量，信号全程不衰减。

---

## 二、播放架构：一条「不排队、不卡顿」的流水线

普通播放器的数据要经过好几层（App → 系统混音器 → 声卡驱动 → 耳机），每一层都可能插一脚。这个播放器把关键链路收拢成自己的一条流水线：

```
音乐文件 → 解码 → 环形缓冲区 → 播放核心 → USB DAC（耳机）
```

**环形缓冲区（Ring Buffer）** 是整个架构的「蓄水池」：

> 想象一个 740 毫秒的「水库」。上游解码器往里面注水，下游 DAC 匀速放水。就算解码偶尔快一下慢一下，水库里有存货，耳机这边就永远不断流、不卡顿。

而且这个水库是 **无锁（lock-free）** 的——上游注水、下游放水互不干扰，不需要排队等锁，延迟极低。

**精确时钟**：44.1kHz 意味着每秒要精确输出 44100 个采样点。它用「相位累加器」做小数帧分配（一会儿 5 帧、一会儿 6 帧交替），长期平均精确锁死在 44100Hz，不会越播越快或越慢。

**实时优先级**：播放线程优先级调到系统最高（-19），别的 App 再卡，音乐这条线也优先跑，减少爆音。

**ExoPlayer 被彻底删了**——主流播放器用 ExoPlayer 当播放核心，它已弃用，因为这层东西跟 Bit-Perfect 的目标冲突。

---

## 三、解码特点：格式怎么「解」出来的

| 格式 | 解码方式 | 为什么 |
|------|---------|--------|
| FLAC | libFLAC 硬解（C++ 层） | 不经过系统解码器，避免系统把 24bit 擅自转成 16bit 造成字节错位、噪音 |
| ALAC | Apple 官方解码器（C++ 层） | 苹果无损同样走原生直通 |
| WAV | dr_wav 直读 | 原生无损，直接读 |
| MP3 / AAC / M4A / Opus / OGG | MediaCodec 系统解码 | 有损格式，解出来就是有损，无所谓 |
| DSD | ❌ 不支持播放 | 只识别格式标签，没有 DSD 解码器 |

**FLAC 硬解是解码上最关键的一步。** 系统默认的 MediaCodec 解码器，会把 24bit FLAC 强行转成 16bit，这中间「三个字节装进两个字节」的错位，正是很多人用普通播放器放 24bit 无损时听到「左声道杂音、右声道跑调」的元凶。它用 libFLAC 在 native 层直接解，从源头避开这个坑。

---

## 四、32 位浮点全链路：从头到尾「不落地」

这是专业录音软件（DAW）和顶级 HiFi 播放器的标配架构。整条链路从解码到输出前，数据始终保持在 32 位浮点域，绝不中途落地成整数：

```
解码 → float 环形缓冲 → float 域 EQ/音量 → 最后一刻才量化成 16/24/32bit 送 DAC
```

好处：中间每一步都不丢精度、不产生累积误差、不会中途削顶；只有最后交给 DAC 那一刻才做一次「浮点 → 整数」转换。与 Salt Player 的「32 位浮点引擎」同一档架构。

---

## 五、调音：不让你拧旋钮，让你描述「听起来什么感觉」

普通均衡器给你 10 个频率滑块，但「温暖一点」「人声近一点」到底要拧哪个？

**MSEB** 的思路不是调频率，而是调主观感受：温度、厚度、人声远近、空气感、瞬态这些维度，每个滑块背后是一整套滤波器联动。你描述「想要什么样的声音」，它负责翻译成频响曲线。

再往上一层是**预设快照**：换一个 preset 时，压缩器、等响补偿、Crossfeed、空间混响这些模块的开关一起跟着切换 —— 过去你得手动再拨一遍四个开关，现在一步到位。

还有一个容易被忽略但很实用的：**ReplayGain 响度归一化**。不同专辑母带电平差异巨大，听完一张再切下一张常常要重新摸音量键；它读出音频里的响度标签，自动把每张专辑拉到同一条听感电平线上。

---

## 六、DJ 混音：不只是「声音淡进去淡出来」

普通播放器的交叉淡化，本质是「A 歌音量渐小、B 歌音量渐大」。听起来能接上，但两首歌的鼓点是各走各的，交接处总有一种「两张皮」的错位感。

这个项目做的是**真的去对拍**：

- **按小节混**，不按毫秒混 —— 你说「混 8 小节」，它就按这首歌的速度算长度，慢歌自然长一点、快歌自然短一点，而不是固定 5 秒一刀切。
- **智能挑落点** —— 预先扫一遍歌的结构，找自然的静音段或副歌结束处当作交接点；也可以选择直接吸附到拍点上，做成 DJ 交接的效果。
- **低频交接** —— 两首歌的低音同时响会发糊、发浑浊。它让 A 歌的贝斯先撤，B 歌的贝斯顶上，低音区始终只有一路在响，干净得多。
- **按「两首歌的关系」选效果** —— 早期版本是八种音效里随机抽一个，结果经常不合时宜（BPM 差 20% 时来个变调下扫，听着像磁带坏了；慢歌用半拍切片，节奏被切碎）。现在的做法是先看两首歌的速度差、调性、能量，再决定用哪种过渡音效。

另外有个容易被外行忽略的设计：**DJ 模式是独立于普通播放界面的一套界面**，两者不共用控件。这看着是「多写了一套 UI」的笨功夫，实际上解决了大量状态打架 —— 硬切和交叉淡化共用同一个「下一首」入口时，A 逻辑清掉的状态会被 B 逻辑用到，反之亦然，历史上一连串莫名其妙的切歌问题都源于此。

---

## 附加亮点

- **9 种语言**：简体 / 繁体 / English / Español / 日本語 / 한국어 / Français / Português / हिन्दी，点一下切换，无需重启。
- **封面系统**：iTunes + MusicBrainz 双源下载，FLAC 写 PICTURE block、MP3 写 ID3v2 APIC 帧嵌入。
- **3D 封面流（Cover Flow）**：Apple/iTunes 风格的真立体封面浏览，两侧封面转出书脊厚度、向中心汇聚成走廊，中间封面永远最前。
- **歌词系统**：四级优先级取词，支持编辑并内嵌回音频文件。
- **分析能力**：BPM / 调性 / 曲式结构 / 波形，还能接外部音轨分离插件。
- **交叉淡化与 DJ 混音**：小节数混音、智能落点对齐、拍点吸附交接、低频交接、按 BPM/调性/能量智能选效果。
- **无缝切歌 / 睡眠定时 / 灭屏播放 / 桌面小部件 / 媒体按键接管**。

---

## 短板（客观说明）

- 纯本地播放器，无曲库、无在线功能，跟流媒体体验完全不同。
- DAC 兼容性靠「磨型号」，UAC1 已可解析但调通的型号仍然有限。
- 不支持 DSD 播放（仅识别标签）。
- 异步 DAC 的 feedback 闭环尚未接入（目前纯开环扛着，真·XMOS/Amanero 异步 DAC 才需要）。
- **暂无车机互联**：Android Auto 适配已停止（设备端投影握手失败），百度 CarLife+ 需等官方 SDK 到位。
- 单机自研，成熟度不如商业产品，音质由用户耳朵验收。

---

*对标 Salt Player / USB Audio Player Pro 这一类专业 HiFi 播放器，而非 QQ 音乐 / 网易云。*
</content>
