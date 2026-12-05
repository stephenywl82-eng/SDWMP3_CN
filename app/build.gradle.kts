import java.util.Properties

plugins {
    // [M3 Expressive · Path A 2026-10-27] gradle.properties 已关 android.builtInKotlin/android.newDsl，
    // 回退外部 Kotlin 插件模型（Kotlin 2.4.20 暂无对应 KSP，且 kapt 与内置 Kotlin 不兼容），故恢复该插件。
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.dagger.hilt.android")
    id("kotlin-parcelize")
    // [K2 migration 2026-10-24] Compose K2 编译器插件（替代旧 composeOptions 方式）
    id("org.jetbrains.kotlin.plugin.compose")
    // [Phase 3 回退] KSP 在 K2/Hilt 2.52 下存在非确定性 flake（Hilt 多轮生成只跑首轮即中止，
    // 报 Expected @AndroidEntryPoint）。切回稳定的 kapt 处理 Hilt 注解，彻底绕开该 flake。
    id("org.jetbrains.kotlin.kapt")
}

// Load keystore properties
val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { stream -> keystoreProps.load(stream) }
}

android {
    namespace = "com.sdw.music.player"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.sdw.music.player.cn"
        minSdk = 24
        targetSdk = 35
        // 【版本号说明】沙箱拒覆写旧 BuildConfig.java(1017)，本次 V11.1/V11.2 沿用 versionCode 1017
        // 以让 generateBuildConfig 保持 UP-TO-DATE；功能改动正常编译，版本号待可写环境再递增。
        versionCode = 1017
        // 【V11.2 · 2026-12-04 DJ队列「接下来怎么接」预览跳动修复】用户反馈DJ模式播放队列里
        // "接下来怎么接"列表一直跳动。根因:PlayerScreen打开队列时用produceState每5s重算upNext,
        // 而previewUpNext内部pickHarmonic用带随机抖动的weightedRandom(JIT_MIN=0.4),同一当前曲
        // 每轮随机出的三首都不同→列表每5秒跳变(老虎机)。修:去掉5s定时循环,改为切歌时算一次并锁定
        // (produceState key=showQueue+currentSongId+currentSongFilePath);V8.251担心的交叉淡化下
        // currentSongId不更新已由PlayerConnection.reconcile守护兜底。不动真实切歌的随机选曲逻辑。
        // 【V11.1 · 2026-12-04 DJ Master Sync 治本A：统一节拍时钟】
        // MasterSyncShadow 残留误差(真机0.36拍)主因:flushTo按当前曲目BPM累加masterBeats,
        // MASTER SKIP曲目(偏离master 10~21%)按自身速度走→master时间线在曲目切换处断层、小节线不等长。
        // 修:masterBeats固定按masterBpmF累加(一条均匀时间线),suggestDurationAdjustMs折算/量化同口径
        //   (clockBeatMs=60000/masterBpmF)保证自洽——旧教训"用masterBpmF折算误差单向累积"根因是
        //   当时flushTo按A轨累加却用master折算、两套尺子不一致,而非masterBpmF本身不能用。
        // 加开关crossfade_master_unified(默认true新口径,false回退旧口径AB对比),设置页DJ折叠内、
        //   仅Master Sync开启时显示;MusicService每次过渡前从settings同步。solvePhase影子观测不动。
        // 【V11.0 · 2026-12-04 POCO扫描死锁根治(A+B)】POCO日志:START后仅cursor=271,无progress无SUMMARY,
        // 20+次SKIPPED全返回0首——V10.9的AtomicBoolean CAS锁被卡死的首轮永久占用,后续全被挡。
        // A(扫描零本地IO):OEM机型扫描阶段彻底不碰File.lastModified/probeDurationMs(8s)/containsVideoStream/
        //   WavCoverReader(本地路径在scoped storage下挂死),并集携带旧歌只走内存判据,duration/BPM用MediaStore
        //   值或缓存,读不到给0保留;变纯游标遍历,秒级完成物理上不可能卡。
        // B(看门狗+首曲埋点):AtomicBoolean换成带token的时间锁+lastScanTouchMs(每首刷新),新一轮发现停滞>20s
        //   判定陈旧锁强制抢占接管,release CAS校验 token 防旧协程误清新锁;SKIPPED返回已有缓存;每50首+首3首
        //   明细埋点(路径尾/dur/oemLenient)便于定位卡在第几首。moto/非OEM逻辑不变。
        // 【V10.9 · 2026-12-04 POCO扫描跑不完根治+埋点】POCO F6日志:机型/权限/cursor=282全正常,
        // 但8次START无一次SCAN SUMMARY——扫描每首歌走duration探测(2.5s)+readBpmAndKey(本地路径RandomAccessFile
        // scoped storage读不到→2.5s超时),282首×5s≈十几分钟跑不完,用户反复下拉触发叠罗汉;
        // 根因BpmKeyCache扫描路径从未init→get()查空map→缓存形同虚设;修:扫描前init缓存+缓存前置命中跳过探测,
        // OEM机型跳过本地路径探测(交BPM后台分析补),并发CAS去重(已有扫描直接返回缓存);
        // 埋点:每50首进度+SUMMARY加durCacheHits/durProbes/bpmCacheHits/bpmProbes;vc1016
        // 【V10.8 · 2026-12-04 手机横屏歌词当前行被裁修复】手机横屏(isTablet=false,20sp/2dp)歌词区高度
        // 有限(约150dp)，7行占位~210dp被clipToBounds裁掉底部，当前高亮行贴在VU表处被切一半(用户截图);
        // 可见行数7→5让占位~150dp完整放下，字号/行距不变，平板仍26sp/8dp/6行不变;vc1015
        // 【V10.7 · 2026-12-03 平板歌词字号/行距优化】用户反馈平板歌词字偏小行距太近;给LandscapeLayout加
        //   isTablet(screenWidthDp>=600):平板字号20→26sp、行距2→8dp、行数7→6(保证完整放下);手机横屏保持原值。
        // 【V10.6 · 2026-12-03 平板底部走带键缩小去背景圆】平板横屏 PlayerControlBar 传 compact=true
        //   (播放/切歌键缩一档)+flatIcons=true(容器透明只留封面色图标,不再是大块亮圆);只影响横屏,竖屏不传。
        // 【V10.5 · 2026-12-03 平板歌词最后一行被裁修复】平板歌词区字号20sp但行间距沿用全屏的16dp,
        //   每行~58dp、7行~400dp远超歌词区高度,clipToBounds后最后一行被裁一半(用户截图反馈);
        //   LyricViewCompose加linePadding参数(默认16dp不影响全屏),平板传2dp让7行完整放下。
        // 【V10.4 · 2026-12-03 平板歌词分割线/重叠修复】LyricViewCompose 外层 Box 加 clipToBounds:
        //   歌词 graphicsLayer translationY 平滑滚动不裁剪时上移会画到标题后面重叠(用户反馈);
        //   平板横屏调用关掉 showTopFade/showBottomFade:实色渐变遮罩在模糊封面上显出上下两条矩形分割线。
        //   [点击回归] V10.3 换多行歌词组件时 onLineClick 误写成 onSeekTo,导致点歌词进不了全屏歌词页;
        //   改回 onNavigateToLyrics(播放页歌词是预览,点进全屏;全屏页里再点行 seek);无歌词占位也加点击。
        // 【V10.3 · 2026-12-03 平板横屏歌词布局重排】V10.2 用 Arrangement.Bottom 把标题/歌手/歌词/VU
        //   一起沉底→歌名歌手也下来了、上半屏空一片(用户反馈);改为标题/歌手回顶部固定,中间用 LyricViewCompose
        //   多行歌词 weight(1f) 撑满剩余空间(平板大屏多显示歌词),VU+DAC条贴底部进度条上方;容器去 verticalScroll。
        // 【V10.2 · 2026-12-03 封面下载工具串图修复】downloadCover 缓存 key 原只用 cacheName(artist,album),
        //   artist 为空 + album 是 Music/Download/WeChat/Telegram 等通用文件夹名时,多首不同的歌算出同一 key,
        //   全部命中同一张旧缓存(用户反馈「给新歌下载总写入上次那张 k-pop 封面」,实测 a6906106 被20首共享、
        //   4b7c5e5a5e07 被4首共享);改为每首歌用 title+filePath 的 hash 做独立缓存 key(song_ 前缀),互不串图;
        //   搜索词 artist 空时用歌名补全、忽略通用 album 文件夹名,避免空词搜到无关热门专辑。
        //   [平板布局] LandscapeLayout 左栏信息区(标题/歌词/VU/DAC条)加 Arrangement.Bottom 沉底,
        //   紧贴下方进度条/控制键,不再贴顶空出一大块。
        // 【V10.1 · 2026-12-03 修复 Lyrico 编辑大封面后播放页不更新】MP3 编辑返回后刷新封面走
        //   MediaMetadataRetriever.embeddedPicture,对 ID3v2.4 + 大 APIC(3000x3000)返回 null → 误判无封面清空播放页;
        //   实测日志 picBytes=-1 但文件含 ID3v2.4 头 + APIC 帧;改 MP3 也走 WavCoverReader.coverUriForFile
        //   自解析 ID3 APIC(synchsafe/unsync),失败再退回 MMR。
        // 【V10.0 · 2026-12-03 bit-perfect 标识修正 + 播放位置记忆】
        //   ①诊断页 banner 绿标原用"源采样率==DAC输出率"判定,切到不同采样率的歌就灭标,误以为 bit-perfect 被禁用
        //   (实际开关是持久化的没关);改读 UsbDacManager.isBitPerfectEnabled() 真实开关,Resampling Analysis 区
        //   仍保留真实采样率匹配判定如实显示重采样。②播放位置恢复原绑定"启动时自动播放"(默认关)→永远从0开始;
        //   改与自动播放解绑:非自动播放时记住 songId+pos,用户点播该首歌时在 currentSong.collect(Service已prepare)里
        //   seek续播并回写存储,自动播放沿用即时seek并消费pending避免重复。不动音频核心链路。
        // 【V9.99 · 2026-12-03 扫描诊断日志】新增 ScanLog(filesDir/scan_diagnostic.log,500行/64KB封顶,同步落盘不丢冷启动现场),
        //   SongRepository扫描关键链路(权限/机型/oemLenient/cursor count/FS命中/超时)接入并写汇总行;设置页扫描分组加"扫描诊断日志"
        //   入口(查看/复制/清除Dialog);反馈者无需adb即可贴日志;仅中英文文案。
        // 【V9.98 · 2026-12-03 全盘扫描补全 artist/album 标签 + 缓解发热】全盘深度扫描绕开 MediaStore 直接读文件,
        //   构造 Song 时写死 artist=""/album=""→艺术家/专辑视图全空(反馈);改一次轻量 MediaStore 批量查询建 path→标签映射
        //   (title/artist/album/albumArt/duration),纯SQLite游标遍历不读文件不起线程;补标签+封面,并用媒体库 duration 省掉大量
        //   逐首 probeDurationMs 起线程探测(发热主因);WAV 用内嵌标签兜底;其他扫描逻辑不变。
        // 【V9.97 · 2026-12-03 全盘扫描点击反馈】全盘深度扫描点击后扫描在后台跑但设置页无任何反馈(无进度无提示),
        //   用户误以为没触发要手动刷新;加扫描中状态(按钮禁用+标题改"扫描中")+完成Toast(扫了多少首/失败);
        //   PlayerViewModel.fullDiskScan加完成回调(结果数回传设置页);10语言文案。
        // 【V9.96 · 2026-12-03 全盘扫描过滤短音频】全盘深度扫描原完全不看时长,会把第三方App通知音/
        //   自定义铃声等短音频(<30s)扫进曲库;改为30s兜底阈值:明确读得出且<30s的跳过,读不出(=0)的保留
        //   (避免误伤小米时长读不出的真歌)。常规扫描逻辑不变。
        // 【V9.95 · 2026-12-03 手动全盘扫描 + 宽松模式开关】新增：①设置页「宽松扫描模式」开关
        //   (scan_lenient_mode持久化,机型判断OR用户强制,让V9.94的宽松扫描可被手动开启,覆盖机型漏判);
        //   ②设置页「全盘深度扫描」按钮(需MANAGE_EXTERNAL_STORAGE,绕开MediaStore直接walk文件系统+忽略时长过滤);
        //   ③扫描卡住界面LibraryEmptyState加逃生按钮(开启宽松模式并立即重扫)。不做取消机制(旧扫描自然结束)。
        // 【V9.94 · 2026-12-03 小米/OEM宽松快速扫描版】小米/红米/POCO/黑鲨 ROM 上 MediaStore
        //   duration常为0且DATA路径scoped storage下不可读→逐首setDataSource(path)挂死8s,进度每10首才更新,
        //   读不出时长的歌被150s门槛全丢→卡在"扫描中"界面+0首歌。OEM机型改用contentUri读时长、读不出不丢弃、
        //   探测超时8s→2.5s、进度按首更新;其他机型(如Moto)逻辑不变。
        // 【V9.93 · 2026-12-02】默认磁饱和大幅调低(0.18/0.30/0.45→0.05/0.08/0.12)：
        //         sat 越高 native drive=1+sat*3 削波越重、谐波失真像噪音；参数迁移v4刷新旧值。不动so。
        // 【V9.92 · 2026-12-02】歌词屏改为智能显示：歌词能完整放下就静态居中显示(不裁切，
        // 解决短句/行尾总被框切掉)，只有超长歌词才跑马灯滚动(标准marquee行为)。
        // 【V9.91】段间空格8→1、去掉右端暗角、段数余量。
        // 【V9.90】复古电平灯按低音节拍跳：低频[16]加权+快起慢落包络+峰值保持。不动so。
        // 【V9.89】补全多语言：滤镜开关按钮、三种磁带类型名、插入封面占位走stringResource。
        // 【V9.88】跑马灯文字垂直居中 + 按视口宽度动态生成重复段，滚动不留空白。
        // 【V9.87】去掉切歌动画倾斜/透视改纯垂直；歌词改复古LED跑马灯无缝循环左滚。
        // 【V9.86】动画过渡优化：抽出/插回改弹簧，顶点淡出到0.08避免换封面突变。
        // 歌名右侧新增单行歌词：导航层传 state.currentLyrics，页内用 LrcParser+播放进度找当前行。
        // 【V9.85 · 2026-12-02】切歌动画：切歌时磁带本体抽出(上移+透视+淡出)→在顶点换封面贴纸→插回，
        // 用 Animatable 三段式，只作用于卡带本体不影响电平灯/歌名/按键；首次进入直接贴好不放动画。
        // 【V9.84 · 2026-12-02】修正两卷之间磁带窗偏左：原以左卷右缘(cxL+reelR)为基准算偏移，
        // 改为以两卷中点(cxL+cxR)/2 为中心，小窗正好在两卷正中间。
        // 【V9.83 · 2026-12-02】1:1复刻真实卡带几何(量自实物俯拍图)：用 BoxWithConstraints 按百分比
        // 绝对定位卷轴——直径≈封面区宽19%(≈卡带全宽11%)、圆心横向30%/72%(圆心距42%)、纵向封面区居中。
        // 卷轴/磁带窗组件改为接受尺寸参数。解决 V9.82 太近、V9.81 太散。
        // 【V9.82 · 2026-12-02】齿轮收紧：两卷轴由 SpaceBetween 分列两端改为居中紧凑排列
        // (间距约一个卷轴直径，仿实物)，中间小磁带窗 46→30dp、卷轴 60→56dp，更贴近参考图。
        // 【V9.81 · 2026-12-02】照三张实物图重做卡带正面：封面占满正面主体(能看到人物脸和文字，
        // 解决"下半部没有封面")，两个卷轴窗嵌在封面上，两卷之间夹一个 TapeBandWindow 小窗露磁带。
        // 【V9.80 · 2026-12-02】封面标签压低 72→50dp（真实卡带封面只是上头一条，卷轴仓才是主体），
        // 标签黑条 padding 收紧，多出的高度给中部透明磁带仓。
        // 【V9.79 · 2026-12-02】修复后台切回齿轮旋转变慢：InfiniteTransition 的 animationSpec
        // 运行中改动不会重启，原来 tween(if(playing) 2400 else 60000) 在重建时 playing=false
        // 用 60000ms 慢速启动、之后 playing=true 仍慢；改为 spec 固定正常速度，停止冻结交给
        // `if(playing) angle else 0f`。
        // 【V9.78 · 2026-12-02】磁带结构按参考图修正：改为三段式——上部纸标签贴封面 /
        // 中部透明磁带仓(两个卷轴窗+中间可见的深褐色磁带绷带，齿轮之间不再显示封面) /
        // 底部塑料带(磁头开口/定位孔/防滑纹)；外壳带主题色透明感。
        // 后台返回恢复：SDWNavigation 持久化"是否停留在磁带页"标记，Activity/进程重建后
        // 自动恢复到磁带页(原来回到主界面)；用户主动按返回键离开则不恢复。
        // 【V9.77 · 2026-12-02】照周杰伦《范特西》黑卡磁带实物重构：封面铺满正面上部(非米白标签)，
        // 两个小卷轴窗嵌在封面上、曲目信息条、底部黑塑料带(磁头开口/定位孔/防滑纹) — 解决"不像真磁带"。
        // 【V9.76 · 2026-12-02】真卡带正面重构：透明塑料外壳 + 上部纸标签(留白边贴封面/色带/书写线) +
        // 中下部两个88dp大卷轴窗(深褐磁带+齿轮) + 两卷间绷磁带 + 底部磁头窗/定位孔，用 Column 分区替代绝对坐标。
        // 【V9.75 · 2026-12-02】封面/电平灯修正：卷轴从封面上移到下半部机械区圆窗(封面完整不再被切成三段)，
        // LED电平灯停止/暂停时强制归零(原来STOP还亮-16dB残留值)。
        // 【V9.74 · 2026-12-02】卡带本体按真实 Compact Cassette 结构重做：上半部一整张标签纸贴封面，
        // 两个卷轴窗口嵌在标签上(深褐磁带缠绕+米白6齿齿轮盘，随播放同向转)，下半部机械区含磁带暴露窗
        // (褐色带纹理)/左右驱动轴孔/压带轮方孔/四角螺丝/标签书写横线与彩色边条 —— 解决"不像真磁带"。
        // 【V9.73 · 2026-12-02】VU表替换为复古LED电平灯(14颗:绿10/黄3/红1)，数据直接
        // 对接音频诊断的readBandLevels([21]rmsL [22]rmsR)，dBFS映射-60..0，带dB读数。
        // 【V9.72】齿轮转速回调2.4s；VU改用nativeGetTapeRms。
        // 【V9.71】磁带染色大幅增强(解决"没效果")：饱和drive1→1+3×sat、
        // wow用0.6Hz音量抖动(±8%)代替延迟线、嘶声0.004×noise；预设LPF调低
        // (铁8k/铬5k/金属3.2k)+sat提高(0.18/0.30/0.45)；参数迁移v3。仍全在独立output段。
        // 【V9.70】删除"播放试听"按钮；增强磁带染色(饱和drive 1→1.6+极轻hiss)，
        // 预设LPF调低(铁12k/铬8k/金属5k)+sat提高，让磁带味可听；参数迁移v2。
        // 【V9.69】齿轮转速/播放暂停独立/停止冻结/VU灵敏度/布局重排。
        // 【V9.69 · 2026-12-02】齿轮转速加快(4.2s→1.4s)；播放/暂停键拆成独立回调(原来都绑toggle导致反)；
        // 停止时冻结齿轮角度真正停住；VU表灵敏度×6跟随音乐摆动；磁带布局重排为
        // 左卷轴|封面|右卷轴三段并排(原来卷轴压到封面)。播放状态只用isPlaying判定。
        // 【V9.68】根治白噪音(磁带移出DSP块)。
        // 【V9.68 · 2026-12-02】根治白噪音(真正根因)：原来 g_tapeEnabled 加入 dspHasActiveEffects()
        // 会连带激活一直默认开着的 DTS/EQ/限幅等节点，它们未初始化状态产生白噪音淹没歌声。
        // 现在磁带滤镜完全移出 DSP 块，在 output 最终输出处独立做单极点低通，绝不碰那条复杂链。
        // 【V9.67】BYPASS 按钮语义修正。
        // 点它是开旁通(原声)，实际是开启滤镜，是"开启bypass从没正常出声"的真凶。
        // 按钮文字改为随状态显示"开启滤镜/关闭滤镜"。V9.66 极简DSP+UI重做保留。
        // 【V9.66 · 2026-12-02】磁带滤镜根治白噪音 + UI 重做：
        // native DSP 彻底重写为极简稳定版(单极点RC低通+极轻tanh饱和，无任何随机源/延迟线/复杂IIR)，
        // 从结构上杜绝"开启后全是白噪音没歌声"；封面只放两卷轴之间，卷轴改实心盘不显示封面；
        // VU表纯RMS驱动，歌停齿轮/VU都停；90年代录音机机械琴键(◀◀ ▶ ❚❚ ▶▶)；
        // 机身主题首次按语言自动选(中文→复古红/日文→午夜黑/英文→银)。
        // versionCode 999 > 998，可直接覆盖安装。
        versionName = "10.9"
        // 【V9.27 歌曲信息】长按菜单/三点菜单新增「歌曲信息」入口，展示歌名/歌手/专辑/时长/格式/位深/采样率/码率/BPM/调性/流派/文件大小/路径。
        // 【V9.26 歌曲行尾三点菜单】主界面列表行时长右侧新增三点按钮，点击弹出与长按相同的操作面板（加入歌单/删除/Lyrico 编辑），把隐藏手势变成显式入口。
        // 【V9.25 长按菜单模糊背景】AddToPlaylistSheet 弹出时用 API31+ 窗口级 setBackgroundBlurRadius 把背后主界面虚化成毛玻璃；低版本保留原 scrim。
        // 【V9.24 减少分类】音频输出分区 6 个碎板块头合并为 3 个：蓝牙输出/响度统一管理/自动增益 → 统一「音效增强」板块（消除标题与开关同名）。承 9.23：板块头统一 primary 主色 + 卡片不透明度 0.52→0.92。
        // 【V9.23 设置页去杂乱】板块头三色轮换→统一 primary 主色；壁纸下卡片不透明度 0.52→0.92 消除背景透出干扰文字。全站 M3 Expressive 合规审计通过。
        // 【V9.22 reTONE 音质内核嫁接】重采样窗函数 Blackman→Kaiser(β=12.265,A=120dB)、抽头 33→85(对标 reTONE 86)，阻带 ~-74dB→~-120dB；历史缓冲 64→96 帧。移植自 reTONE 0.92.80 HiResPlayer$Resampler。新增 retone_src.c 高质量 SRC 模块（Kaiser 多相+半带）。

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        // Signing config from keystore.properties
        val ksStoreFile = keystoreProps.getProperty("storeFile")
        val ksStorePassword = keystoreProps.getProperty("storePassword")
        val ksKeyAlias = keystoreProps.getProperty("keyAlias")
        val ksKeyPassword = keystoreProps.getProperty("keyPassword")
        signingConfigs {
            create("release") {
                if (ksStoreFile != null && file(ksStoreFile).exists()) {
                    storeFile = file(ksStoreFile)
                    storePassword = ksStorePassword ?: ""
                    keyAlias = ksKeyAlias ?: ""
                    keyPassword = ksKeyPassword ?: ""
                } else {
                    // Fallback for CI / missing keystore.properties
                    storeFile = file("debug.keystore")
                    storePassword = "android"
                    keyAlias = "androiddebugkey"
                    keyPassword = "android"
                }
            }
            // Same fallback keystore for debug 锟?debug APKs install -r over the
            // release build (shared signing) without an uninstall.
            getByName("debug") {
                storeFile = file("debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            // 【V9.01】关闭资源收缩：R8 收缩器在激进优化下会把部分只被 Compose stringResource 引用的
            // 多语言字符串（如 settings_engine_dsp / settings_dac_mseb 的 values-zh 变体）误判为不可达而裁掉，
            // 仅保留英文默认，导致中文缺失。关掉资源收缩可保住全部 locale 字符串（仅 APK 略增，对本播放器无碍）。
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
                proguardFiles(
                    // [M3 Expressive · Path A 2026-10-27] AGP 9.x 不再支持 proguard-android.txt（含 -dontoptimize，
                    // 会阻止 R8 优化）。改用 proguard-android-optimize.txt；若 R8 激进优化导致运行时问题，
                    // 可在 proguard-rules.pro 临时加 -dontoptimize 兜底。
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
        }
        create("benchmark") {
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
        // prefab disabled: oboe is linked via the prebuilt liboboe.so in jniLibs
        // (the published oboe 1.8.0 prefab only carries NDK r21 artifacts and
        // rejects newer NDKs). Keep the oboe dependency for completeness but do
        // not process its prefab.
        prefab = false
    }

    /* [K2 migration 2026-10-24] composeOptions 已移除：
       Compose 编译器改由 org.jetbrains.kotlin.plugin.compose 插件提供（版本与 Kotlin 对齐）。
       原配置：composeOptions { kotlinCompilerExtensionVersion = "1.5.15" } */

    /* CMake disabled in Gradle to avoid OOM on this 8GB box. liboboe_bridge.so
       is compiled STANDALONE via NDK r25b (E:\SDWMP3\cpp_build) from the current
       cpp sources (16 URBs, kPacketsPerUrb=64, claimInterface(1) forces alt=1 on
       the OUT interface) and shipped via jniLibs. Rebuild: cmake -G Ninja with
       the NDK android.toolchain.cmake, then llvm-strip, then copy into jniLibs. */
    /*
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    */
}

dependencies {
    // Compose BOM 锟?unified versions
    // [M3 Expressive · Path A 2026.10.27] compose-bom 2025.10.00 (Compose 1.9.x) 与 material3 1.5.x 不兼容
    //（1.5.x 要求 Compose 1.12.x）。升到 2026.09.00（Compose 1.12.1）对齐，否则 BOM 版本错位。
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)

    // Compose Core
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // [M3 Expressive · Path A 2026-10-27] material3 1.5.0-alpha22：Expressive API
    //（MaterialExpressiveTheme / expressive*ColorScheme / MotionScheme）在此版本公开（@OptIn(ExperimentalMaterial3ExpressiveApi)）。
    // 注：用户提出的 1.5.0-beta02 不在本地缓存且可能要求不同 BOM；alpha22 与 beta02 API 面一致且已验证依赖可解，先用它点亮官方 Expressive。
    implementation("androidx.compose.material3:material3:1.5.0-alpha22")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.8.0")
    // [V8.97] navigation-compose 2.8.0 璧疯繍琛屾湡渚濊禆 kotlinx-serialization-core锛?    // 鏄惧紡閿佺増鏈紝閬垮厤浼犻€掍緷璧栨紓绉诲埌涓?Kotlin 1.9.25 涓嶅尮閰嶇殑鐗堟湰銆?    implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.6.3")

    // Hilt（注解处理切回 kapt 以绕开 KSP 2.x + Hilt 多轮生成 flake；2.60.1 以匹配 AGP 9.x
    // 内置 Kotlin 并去掉对 AGP 已删除 BaseExtension 的硬依赖）
    implementation("com.google.dagger:hilt-android:2.60.1")
    kapt("com.google.dagger:hilt-android-compiler:2.60.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")

    // Media3 (Phase C: media3-exoplayer removed; session+common kept for MediaSession)
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media:media:1.7.0")

    // Coil (Compose image loading)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Palette (dynamic color from album art)
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Oboe (via prefab)
    implementation("com.google.oboe:oboe:1.8.0")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.0.0")

    // Core
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")

    // Glide (for some bitmap ops)
    implementation("com.github.bumptech.glide:glide:4.16.0")

    // Debug
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Audio Quality Analyzer
    implementation(project(":analyzer"))
}
