# ADM → COUI 界面迁移 + 真实下载引擎

把本机 **ADM 9.0（com.dv.adm，versionCode 90023）** 的界面按 COUI（ColorOS 风格 Compose 组件库）重写，并补上可用的下载内核。

- 反编译产物：`/workspace/adm/decoded`（apktool 2.7，含 res 与 smali）
- 新工程：`/workspace/adm-coui`
- 应用包名：`com.dv.adm.coui`（debug 为 `.debug` 后缀）
- 版本：`9.0-coui`（versionCode 90023）
- 技术栈：Kotlin + Compose（AGP 9.5.1 / Kotlin 2.4.21 / compileSdk 37 / minSdk 26）
- UI：COUI 1.1.0（`coui-ui` + `coui-icons` + `coui-preference`）
- Release APK：`app/build/outputs/apk/release/app-release.apk`，工程根目录另存 `ADM-COUI-9.0.apk`（1.5 MB，R8 + dev 签名，SHA-256 `fa73d472…00dd`）
- 附加：内置浏览器、悬浮窗、中英双语（跟随系统 / English / 中文）
- 已安装到本机 `com.dv.adm.coui` 并完成真机下载、浏览器与悬浮窗验证

## ADM 原始界面结构（反编译结论）

| 原始文件 | 关键结构 |
| --- | --- |
| `AndroidManifest.xml` | `Main`、`Pref`、`AEditor`、`AProp`、`ASite`、`APath`、`ANote`、`Web` 等 Activity |
| `activity_main.xml` | `DrawerLayout` + 左右抽屉 + `CoordinatorLayout` + `TabLayout`/`ViewPager` + Toolbar + FAB + 底部上下文按钮栏 |
| `item_down.xml` | 下载行：文件图标、名称、进度条、已下载/信息/时间、分隔线 |
| `back_left.xml` | 左侧设置抽屉：Downloading / Notifications / Options / Interface / Tools / App 六组 |
| `back_right.xml` | 右侧抽屉：分类、排序、过滤 |
| `activity_editor.xml` | Link / Name / 类型 / 路径 / 线程 / 限速 / UA / 校验 / 计划等字段 |
| `activity_prop.xml` | 状态、名称、类型、路径、URL、大小、剩余、速度、时间、消息 |
| `activity_site.xml` | 站点档案列表 |
| `dialog_about.xml` 等 | 关于、路径、颜色、计划、进度对话框 |
| `values/strings.xml` | 文案为 `s000`–`s744` 英文键值；res 中没有 values-zh，但运行时抽屉可出现中文（来源不在资源层），新应用自行提供中英双语 |

## 迁移映射

| ADM | COUI 实现 |
| --- | --- |
| Toolbar + TabLayout + ViewPager | `Scaffold` + `TopAppBar(title="ADM", subtitle=下载中数量/速度)` + `TabRow(All/Downloading/Queue/Finished)` + `LazyColumn` |
| `item_down.xml` | `Card` + `KindIcon` + `Text` + 分片进度条 + 大小/速度/剩余时间；点击已完成的条目用系统默认应用打开文件，未完成才进属性 |
| FAB | `FloatingActionButton` + `COUIIcons.Add` |
| `back_bottom.xml` | `Scaffold(floatingToolbar=...)` + `FloatingToolbar`（删除 / 重新开始 / 分享 / 复制链接 / 打开文件目录）；删除确认框仍提供「连同文件」；分享在所选任务全部完成且文件存在时发送文件（单文件 `ACTION_SEND`、多文件 `SEND_MULTIPLE`，带读权限），否则退化为分享链接 |
| 左抽屉 | `SettingsScreen`：`SmallTitle` 分组 + `Card` + `Switch/Slider/Arrow/List/ButtonPreference` |
| 右抽屉 | `FilterScreen`：`CheckboxPreference` 分类 + `ListPreference` 排序/时间 |
| `activity_editor` | `EditorScreen`：`TextField`、`ArrowPreference`、`SwitchPreference`(Advanced)、primary `Button`；链接与名称单行，文件名/类型随链接自动识别（去 query、解码），手动修改后不再覆盖 |
| `activity_prop` | `PropScreen`：`BasicComponent(title, endActions=value)` |
| `activity_site` | `SiteScreen`：`ArrowPreference` + `OverlayDialog` + `DialogButtonBar` |
| `activity_web` | `BrowserScreen`：COUI 地址栏 + WebView |
| `back_topwin` | `FloatingWindowService`：`TYPE_APPLICATION_OVERLAY` 悬浮卡片 |
| `dialog_about` / 确认框 | `OverlayDialog` + `DialogButtonBar` |
| Material 1 主题 | `COUITheme(controller = ThemeController(...))`，System/Light/Dark 可切换 |

## 下载引擎（多线程分片）

`com.dv.adm.coui.download` + `settings.SettingsStore`：

- **前台服务** `DownloadService`：`dataSync`，常驻通知（channel `adm_downloads` / id 9100），一任务一协程，最多同时 `simultaneous` 个（默认 3，1–8 可调），其余排队显示 Queued。
- **分片**：固定 4 MiB 一块，写入 `<文件>.partN`；默认 8 个 worker（1–16 可调），每块独立 Range 请求。线程数变化不会破坏已有分片。
- **速度显示**：取最近 3 秒的滑动平均（不是 400 ms 瞬时值），连接重连和调度抖动不会再造成大幅跳动；ETA 同源。
- **文件名解析**：优先 `Content-Disposition`（支持 `filename*=`），其次重定向后的最终 URL 最后一段，缺失扩展名用 `Content-Type` 补全；所以链接以 `/export` 结尾也能得到服务器给的真实文件名。没有 `Content-Disposition` 时，用 `Content-Type`（含 `text/markdown → md`、`application/json → json` 等补全表）或链接里的 `?format=md` 补扩展名；用户手动改过的名字不会被覆盖。
- **进度条分段 = 线程数**：列表里的分段数取 `min(设置中的线程数, 文件分片数)`，与本次实际启用的连接数一致；完成后整条填充。文件不足 4 MiB 或服务器不支持 Range 时为单段。
- **为什么看不到“预处理 / 合并”**：不做目标文件预分配，最终文件要等所有分片到齐后由本地顺序拼接生成；分片默认放在应用私有 `files/work/`（公共目录任务）或目标目录（应用目录任务），文件管理器不可见。合并是纯本地 I/O，速度远高于网络下载，因此界面上通常表现为“100% → 已完成”，没有单独的合并界面。
- **断点续传**：每块按 `.partN` 现有长度发 `Range: bytes=start+offset-end`；暂停/进程被杀后直接从分片续传，完成后按序合并并删除分片。
- **限速**：全局每任务令牌节流（`speedLimitMbps`，0=不限，0–20 可调），按已写字节与时间差 `delay`，8 线程共享 1 MB/s 实测有效。
- **健壮性**：不信任服务端 Range 结束位置（按块边界截断）；服务端拒绝 Range 时自动回退单线程；落盘前校验大小；旧版单文件残留自动清理。
- **持久化**：任务元数据、状态、进度每 ~5 秒落盘；进度重启后按分片长度校正。进程死亡时“下载中”恢复为 Paused。
- **重试与重名**：同 URL 的失败/暂停任务会直接重启；已完成或旧失败任务占用同名路径时，新任务自动改名 `name (1).ext`，不再被静默丢弃。
- **链接拦截**：`VIEW http(s)`（含浏览器附带的 MIME 类型）、`SEND text/plain` / `*/*`、`EXTRA_HTML_TEXT`、`ClipData`、`SEND_MULTIPLE` 都能提取链接；共享文本里夹在中文句子中的链接也能识别（正则扫描、去掉尾部标点、裸 `www.` 补 https）。同 URL / 同路径去重。
- **MIME 过滤**：浏览器/Via 常给链接带上 `video/mp4`、`application/octet-stream` 等类型；Android 只把带类型 Intent 匹配到声明了 mimeType 的过滤器，所以 manifest 里额外声明了 `http/https + */*` 的 VIEW 与 `SEND */*`，否则会出现“有时能拉起、有时没反应”。
- **权限**：`INTERNET`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC`、`WAKE_LOCK`；`usesCleartextTraffic=true`。

## 内置浏览器

`BrowserScreen`（对应 `activity_web`）：

- COUI `TopAppBar` + 地址行（后退 / 前进 / 主页 / 地址栏 / 前往）+ `LinearProgressIndicator` + 系统 `WebView`。
- 刷新/停止、下载当前页（交给 `DownloadIntents`，完成后回主列表）、外部浏览器打开（自动排除自身，避免回环）。
- `BackHandler` 优先网页后退；页面内非 http(s) scheme 交给系统处理。
- 地址栏强制单行（`singleLine = true` + 清除按钮），超长 URL 横向滚动，不再换行挤压 WebView；进入页面时 WebView 取焦，避免键盘自动弹出。
- 支持 `adm://browser?url=…` 深链直接打开指定网址。
- 主页：中文环境用百度，英文环境用 Bing；入口在「设置 → 工具 → 浏览器」和主界面「更多」。

## 悬浮窗

`FloatingWindowService`（对应 `back_topwin`）：

- `TYPE_APPLICATION_OVERLAY` + `SYSTEM_ALERT_WINDOW`，280dp 深色圆角卡片；可拖动、× 关闭、点击打开应用。
- 最多显示 3 个进行中任务（名称 + 百分比 + 进度条），空闲时自动隐藏；`specialUse` 前台服务（id 9200，channel `adm_floating`）。
- 「设置 → 界面 → 悬浮窗」开关；未授权时跳系统「显示在其他应用上层」页面，返回后自动生效；`MainActivity.onResume` 兜底启动。

## 中英双语

- `i18n/I18n.kt`：以英文原文为 key 的翻译表，`LocalI18n` 提供全局字符串，缺词回退英文。
- 「设置 → 界面 → 语言」：跟随系统 / English / 中文，写入 `SettingsStore.language`，切换即时重组，无需重启。
- 覆盖主界面、设置、编辑器、属性、站点、分类排序、浏览器、悬浮窗；服务端返回的错误原文保持原样。
- 系统语言为中文时默认显示中文。

## 验证记录（真机）

本地 HTTP 服务 `/workspace/testserve/server.py`（支持 Range，每连接 1 MB/s），64 MB 文件：

| 测试 | 结果 |
| --- | --- |
| 多线程 | 访问日志 8 条并发 Range（4 MiB 分片），8 个 `.partN` 同时增长；聚合约 8.8 MB/s |
| 暂停 | 分片停在 2,105,344 B/块，界面 20% / Paused / No active downloads |
| 续传 | 分片继续，合并后 67,108,864 B，MD5 `d6d0b84e…42dd7f` 与源文件一致，分片自动删除 |
| 限速 1 MB/s | 3 秒 2.7 MB、6 秒 5.9 MB，界面 1.0 MB/s |
| 并发 1 | 第二个任务排队显示 Queued / waiting in queue，第一个完成后自动开始 |
| 前台服务/通知 | `isForeground=true foregroundId=9100`，channel `adm_downloads` |
| Release（R8） | 重新安装后完成 64 MB 多线程下载，MD5 一致，无崩溃 |
| force-stop 重启 | 任务、进度与完成状态保留 |
| 内置浏览器 | 打开 `https://www.baidu.com` 正常渲染；页面内「下载当前页」生成 16.7 KB 文件 |
| 超长 URL | release 用 `adm://browser?url=…` 打开 130+ 字符地址：地址栏保持单行，WebView 占据剩余全屏，无键盘弹出 |
| 悬浮窗 | `dumpsys window`：`ty=APPLICATION_OVERLAY`、`appop=SYSTEM_ALERT_WINDOW`、840×wrap；`FloatingWindowService isForeground=true foregroundId=9200`；有任务时显示，空闲隐藏 |
| 中英双语 | 系统中文时默认中文；`language=en/zh` 分别核对主界面、设置、浏览器、悬浮窗；语言选项在设置中可见 |
| Release 中文 | 系统中文启动，64 MB 下载完成，MD5 一致 |

测试服务与文件在 `/workspace/testserve/`（`server.py`、`adm-test.bin`、`access.log`），当前已停止。

## 构建与安装

```bash
cd /workspace/adm-coui

./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# Android 侧安装路径
pm install -r /data/local/tmp/eta/adm-coui/app/build/outputs/apk/release/app-release.apk
```

签名：`/workspace/android-toolkit/dev-release.jks`（alias `dev`，口令 `android`，仅本地调试）。

构建注意：本机 `aapt2` 是 qemu/x86_64 wrapper，开启 release 资源优化时会产出缺少 `AndroidManifest.xml` 的坏包（Gradle 仍报成功）。因此 `isShrinkResources = false` 且 `android.enableResourceOptimizations=false`；R8 代码压缩仍然开启。

## APK 安装

- `REQUEST_INSTALL_PACKAGES` + `PackageInstaller` 会话安装；不再用 `ACTION_VIEW` 拉起安装器（新系统会拦截）。
- 未授予「安装未知应用」时跳到 `ACTION_MANAGE_UNKNOWN_APP_SOURCES`，返回后再点即可。
- 安装结果通过 `InstallResultReceiver` 回调，成功/失败都有提示；日志标签 `ADMInstall`。
- 公共目录文件重名覆盖时用 `rwt` 打开 MediaStore 文件描述符，避免旧文件尾部残留导致大小校验失败。

## 打开已完成的文件

- 列表点击：下载中/排队 → 暂停；已暂停 → 继续；已完成 → 打开文件；其他状态 → 属性；长按仍是多选。
- 应用私有目录的文件通过 `FileProvider`（`${applicationId}.fileprovider`）授权给目标应用。
- 公共目录（MediaStore 写入）的文件按 `DISPLAY_NAME + RELATIVE_PATH` 反查 `content://` URI，再 `ACTION_VIEW`，无需存储权限。
- MIME 按扩展名映射（mkv/flac/apk/zip 等有单独覆盖）；没有可打开的应用或文件缺失时提示“文件不存在，或没有可打开它的应用”，并回退到属性页。

## 下载目录与存储

- 「设置 → 下载 → 文件保存目录」是唯一来源：编辑器、外链拦截和下载服务都读它。
- 可选应用专属 `ADM/`，或公共 `Download/`、`Documents/`、`Movies/`、`Music/`、`Pictures/`。
- 公共目录通过 **MediaStore** 写入：API 29+ 先插入 `IS_PENDING=1` 的行，边写边显示进度，完成后发布（`IS_PENDING=0`）；API 26–28 先写应用目录再复制，需要 `WRITE_EXTERNAL_STORAGE`。
- 分片临时文件放在应用私有 `files/work/`，完成后清理；暂停/重启可续传。
- 删除/重开任务会同时删除公共文件与 MediaStore 行；同名旧行在新建任务时自动清理，避免残留 pending 条目。

## 仍未迁移

- 桌面小组件（`back_widget`）、计划任务、路径选择、备注、批量导入导出、广告位。
- 设置页的线程数/并发/限速已接入引擎；其余开关（通知、自动重试等）仍是 UI 状态。
- 浏览器只有基础导航，书签/历史/多标签尚未迁移。

## 后续可做

1. 桌面小组件与计划任务。
2. 浏览器书签/历史、悬浮窗位置与样式设置。
3. 用 `coui-navigation3-ui` 替换手写 Screen 栈。

## prism 重构（2026-11-29）

界面从 COUI 换到 prism（FlClash 的 `prism_ui` 的 Compose 实现，源码在 `/workspace/prism-compose/prism`）。

- `settings.gradle.kts` 里 `include(":prism")` 指向 `../prism-compose/prism`，`app` 依赖 `project(":prism")`；只保留 `coui-icons` 作为图标包（ImageVector 跟随 prism 色调染色）。`ui/Glass.kt` 与 kyant backdrop 一起删掉。
- 主题：`PrismTheme(palette = …, dark = …)`，不再有 `COUITheme`。深浅色由设置里的「主题」决定；**主题色**由「设置 → 界面 → 主题色」的四个色点切换（蓝 `iOSBlue` / 紫 `Purple` / 粉 `Pink` / 绿 `Green`，存于 `EngineSettings.accent`，实时重绘整套调色板）。
- **顶部不再有独立工具栏**：`PrismScaffold` 的标题栏只有 72 dp 一排——左边大号标题（`PrismType.LargeTitle`，参考 FlClash 配置页）+ 副标题，选项在标题右侧。按钮都有底：一组图标收在一颗胶囊里（`BarActionGroup`），单独那颗用圆底（`BarCircle` / `BarCircleIcon`），返回箭头也是圆底。`ui/Common.kt` 的 `RootPage` / `DetailPage` 统一这颗标题栏。
- 下载页标题栏下面不再有「全部 / 下载中 / 队列 / 已完成」分段控件：列表直接铺开，筛选只留「分类与排序」那一页（类型 / 排序 / 时间）。
- 下载列表按参考图改成「一张卡里的多行」：`listRowShape(first, last)` 只圆首末行，行间发丝线从文字起点画到卡片右缘；行首只留类型字形本身（按类型上色、无底色方块），行内两行（文件名 + 大小/速度），右侧只留状态短词（不再有 chevron），已完成的位置换成一颗主色圆形勾，跑着的任务在文字下加 3 dp 分段进度条。站点管理同样收成一张卡。
- **底部 dock**：`下载 / 浏览器 / 设置` 三个根页面，`RootPage` 里用 `PrismDock(glass = false)` 固定在底部（含导航栏 inset），页面内容拿到的 `PaddingValues.bottom` 已经扣掉 dock 高度，列表可以滚到底。设置页和浏览器页不再是压栈的二级页，返回键从二级页退回下载页。
- 选中多项时浮在 dock 上方一条 `SelectionBar`（删除 / 重新开始 / 分享 / 复制链接 / 打开目录），删除确认用 prism 的 alert（三行动作：删除 / 连同文件 / 取消）。
- 编辑器（新建 / 编辑下载）也从整页改成了底部面板 `PrismModalSheet(skipPartiallyExpanded = true)`：标题、链接 / 文件名、目录 / 类型 / 高级三行、底部「取消 / 开始」。属性页里的「编辑」也从这个面板打开，面板浮在原页面之上，关掉就回去。
- 设置页改写成 `ui/Prefs.kt` 的 prism 偏好件：`PrefGroup` / `PrefSwitch` / `PrefArrow` / `PrefChoice`（弹出清单） / `PrefCheck` / `PrefAccent`（主题色）/ `PrefStepper`（− 值 ＋，一次一个刻度，到边界按钮变灰；限速、分片大小、暂停时间点中间的值弹出预设清单）。原来的滑杆（`PrefSlider` / `PrismSlider`）已删——拖动容易误触，也不精确。
- 顺手修了 prism 库：`PrismGlyphs` 按密度缩放（原来 24 px 路径直接画在 24 dp 画布上，3× 屏只有 1/3 大）；`PrismSwitch` 改成 iOS 尺寸（51×31、27 dp 白点、弹簧位移）；`PrismPressSurface` / `PrismCard` 增加 `onLongClick`（列表长按多选靠它）。
- 构建：`gradle :app:assembleRelease --offline`，产物 `app/build/outputs/apk/release/app-release.apk`，另有 `ADM-PRISM-9.0.apk`（versionName 9.0-prism，versionCode 90024）。签名仍是 `android-toolkit/dev-release.jks`，可直接覆盖原 ADM。

## 2026-12-01 结构收窄

- 浏览器整块删掉：`ui/BrowserScreen.kt` 删除，dock 的第二格改成「下载中」，manifest 里 `adm://browser` 的 data 与 `browserUrlOf()` / `initialBrowserUrl` 一并去掉（`adm://download` 保留）。
- 设置页的「下载中」分组搬成独立的底栏页面：`ui/DownloadSettingsScreen.kt`（`TAB_DOWNLOADING`，标题「下载中」，副标题「引擎、目录与重试」）：目录、并发、线程、限速、分片、错误数、暂停、自动续传、创建空文件、智能下载。页面内不再重复一段同名分组标题。
- 设置页的「工具」分组删除（浏览器/站点管理/分类排序/批量加载/导出/导入）。站点管理和分类排序仍可从下载页右上「⋮」进。
- 设置页现在只剩：通知 / 选项 / 界面 / 应用。

## 2026-12-01 视觉微调（第二轮）

- 底栏第二格从「下载中」改名「引擎」（`i.t("Engine")`，页面标题同名、副标题「下载引擎参数」）；原分组里 `Threads per download` 的中文缩短为「线程数」，避免被步进器挤成省略号。
- 下载列表：文件名用 `PrismType.BodyEmphasized`（半粗），左侧类型图标统一染成 `onSurface`（不再按类型上色），只靠字形区分类型。
- 引擎页与设置页的每一行都加了 20 dp 前置图标（`PrefSwitch` / `PrefArrow` / `PrefStepper` / `PrefChoice` / `PrefAccent` 新增可选 `icon` 参数，统一走 `RowIcon`，和文字同色）。

## 2026-12-01 单列表生效 / 删文件分类

- 「单列表」原来只是页面里的一个局部开关，列表根本没读它；现在写进 `EngineSettings.singleList`（SharedPreferences `single_list`，默认关）。**开**=一张卡；**关**=按「下载中 / 已完成」分成两张卡，各自有段标题，滚动、选中、长按都跟着分段走。
- 「文件分类」（Sort files into folders）从设置里删掉——下载服务的目录策略并没有读它。
- 暂停项的副标题只留大小 / 总量，状态由右侧「已暂停」表达，不再重复百分比。
