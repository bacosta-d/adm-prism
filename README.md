# ADM 9.0-prism

把本机的 **ADM 9.0（Advanced Download Manager）** 用 Kotlin + Compose 重写，界面基于 **prism** 设计系统（FlClash `prism_ui` 的 Compose 实现），并带一个可用的多线程下载内核。

- 应用名：ADM　包名：`com.dv.adm`（与本机原版同证书，可直接覆盖安装、保留数据）
- 版本：`9.0-prism`（versionCode 90024）
- 技术栈：Kotlin 2.4.21 / AGP 9.5.1 / compileSdk 37 / minSdk 26 / Compose BOM 2026.09.00
- 产物：`app/build/outputs/apk/release/app-release.apk`，工程根目录另存 `ADM-PRISM-9.0.apk`（约 1.8 MB，R8 + dev 签名）
- 语言：中英双语（跟随系统 / English / 中文）

![ADM 9.0-prism 下载页](docs/screenshot.png)

## 目录结构

```
adm-prism/
├── app/                    应用模块（com.dv.adm.coui）
│   └── src/main/java/com/dv/adm/coui/
│       ├── MainActivity.kt      根导航（三个底栏页 + 二级页 + 编辑器面板）
│       ├── ui/                  界面层
│       │   ├── Common.kt        RootPage / DetailPage / 标题栏按钮 / 弹窗 / 类型图标
│       │   ├── Prefs.kt         设置页控件（分组、开关、步进器、选择、勾选、主题色、输入框）
│       │   ├── MainScreen.kt    下载列表
│       │   ├── DownloadSettingsScreen.kt  引擎设置页
│       │   ├── SettingsScreen.kt          设置页
│       │   ├── EditorScreen.kt  新建 / 编辑下载（底部面板）
│       │   ├── PropScreen.kt    属性页
│       │   ├── FilterScreen.kt  分类与排序
│       │   ├── SiteScreen.kt    站点管理
│       │   └── SegmentedProgress.kt  分片进度条
│       ├── download/            下载服务、MediaStore 落盘、悬浮窗、APK 安装、链接拦截
│       ├── settings/            SettingsStore（SharedPreferences）
│       ├── model/               DownloadItem / FileKind / 格式化工具
│       └── i18n/                英文 key → 中文表
└── prism/                  prism 设计系统库（源码快照，module `:prism`）
```

## 构建与安装

```bash
. /workspace/android-env.sh
cd adm-prism
gradle :app:assembleRelease --offline
```

- 本机 aapt2 是 qemu/x86_64 wrapper，release 必须 `isShrinkResources = false` 且 `android.enableResourceOptimizations=false`（R8 仍开启），否则产物缺 AndroidManifest。
- 安装给 `pm` 用 `/data/local/tmp` 路径（`/sdcard` 是 fuse，system_server 读不了）。

## 界面结构

### 底栏（PrismDock，不透明漂浮胶囊）

| 页面 | 内容 |
| --- | --- |
| **下载** | 下载列表 |
| **引擎** | 下载引擎参数（目录、并发、线程、限速、分片、错误重试……） |
| **设置** | 通知 / 选项 / 界面 / 应用 四组 |

底栏三项固定，`TAB_DOWNLOADS` / `TAB_DOWNLOADING` / `TAB_SETTINGS`；内容区拿到的 `PaddingValues.bottom` 已扣掉 dock 高度，列表可以滚到底。

### 标题栏

没有独立的顶部工具栏：

- 左侧是 `PrismType.LargeTitle`（34 sp 粗体）标题 + 一行副标题；
- 右侧按钮都有底：多个动作收在一颗胶囊里（`BarActionGroup`），单独那颗用圆底（`BarCircle` / `BarCircleIcon`）；
- 下载页的选项是「搜索 + 更多」胶囊 + 圆形「＋」；多选时左侧出现圆形「×」，右侧变成「全选 + 更多」；
- 二级页（属性 / 分类与排序 / 站点管理）左侧是圆底返回箭头。

### 下载列表

- 一张卡里的多行：首行圆上角、末行圆下角，行间发丝线从文字起点画到卡片右缘；
- 行首是类型字形（视频 / 音乐 / 图片 / 文档 / 压缩包 / 程序 / 其他），**与正文同色**，不铺色块；
- 文件名半粗，第二行是「已下载 / 总大小」（下载中为速度 · 剩余时间 · 大小）；
- 右侧是状态：「下载中」显示百分比、「队列」「已暂停」为文字、「已完成」是一颗主色圆形勾；
- 非完成任务在文字下方有 3 dp 分片进度条（分段数 = 本次连接数）；
- 长按进入多选，选中时行首换成主色勾选块，dock 上方浮出操作条：删除 / 重新开始 / 分享 / 复制链接 / 打开目录；
- 删除确认是 prism 的 alert，三个动作：删除 / 连同文件 / 取消。

**单列表**开关（设置 → 选项）：开 = 一张卡；关（默认）= 按「下载中 / 已完成」分成两张卡，各自带段标题。

### 编辑器面板

新建 / 编辑下载不再是整页，而是底部面板：标题、链接与文件名输入框、目录 / 类型 / 高级三行、底部「取消 / 开始」。属性页里的「编辑」也开这个面板，保存或取消就关掉。

### 二级页

- **属性**：状态、名称、类型、路径、URL、大小、已下载、剩余、速度、创建 / 开始 / 完成时间、消息；
- **分类与排序**：类型多选、排序方式、升降序、时间范围（右上「重置」）；
- **站点管理**：每站点一行（host · 线程数 · 是否授权），右上「＋」新建，点行编辑，删除在面板里。

## 主题

- 深浅色：跟随系统 / 浅色 / 深色（设置 → 界面 → 主题）。
- 主题色：蓝 / 紫 / 粉 / 绿四颗色点，分别对应 prism 的 `iOSBlue` / `Purple` / `Pink` / `Green` 调色板（明暗两套都由同一 seed 生成）；切换即时生效，存于 `EngineSettings.accent`。
- 层级只由 prism 的 `LocalPrismSurface` 下发（page → card → block → inset），卡片无边框无阴影。

## 设置项

**设置页**

| 分组 | 项 |
| --- | --- |
| 通知 | 通知、弹出消息、服务图标、振动、声音 |
| 选项 | 自动启动服务、仅 Wi-Fi、记住此目录、完成后退出、单列表 |
| 界面 | 主题色、主题、语言、悬浮按钮、悬浮窗、保持屏幕常亮 |
| 应用 | 关于 |

**引擎页**：文件保存目录、同时下载数（1–8）、线程数（1–16）、下载速度（0–20 MB/s，0=不限）、最小分片（16–1024 KB，步长 16）、最大错误数（1–20）、出错后暂停（0–60 s）、自动续传、创建空文件、智能下载。

数值项用步进器「− 值 ＋」，一次一个刻度、到边界按钮变灰；限速 / 分片 / 暂停点中间的值可弹出预设清单。

## 下载引擎

`download/` + `settings/SettingsStore`：

- **前台服务** `DownloadService`：`dataSync` 常驻通知（channel `adm_downloads` / id 9100），一任务一协程，最多同时 `simultaneous` 个（默认 3），其余排队显示 Queued。
- **分片**：固定 4 MiB 一块，写 `<文件>.partN`，默认 8 个 worker（1–16 可调），每块独立 Range 请求；线程数变化不破坏已有分片。
- **断点续传**：每块按 `.partN` 现有长度发 `Range: bytes=start+offset-end`；暂停 / 进程被杀后从分片续传，完成后按序合并并删除分片。
- **限速**：全局每任务令牌节流（`speedLimitMbps`，0 = 不限），多线程共享。
- **速度显示**：最近 3 秒滑动平均，ETA 同源。
- **文件名**：优先 `Content-Disposition`（含 `filename*=`），其次重定向后的 URL，缺失扩展名用 `Content-Type` 或 `?format=` 补；用户手改过的名字不覆盖；同名自动 `name (1).ext`。
- **落盘**：公共目录走 MediaStore（`IS_PENDING`，完成后发布）；应用目录直接写。分片临时文件在 `files/work/`，完成后清理。
- **进度条分段 = 线程数**：分段数取 `min(设置线程数, 文件分片数)`，文件不足 4 MiB 或服务器不支持 Range 时为单段。

## 链接拦截与系统默认

- `VIEW` http/https（含 MIME 与 `*/*`）、`SEND` text/plain 与 `*/*`、`EXTRA_HTML_TEXT`、ClipData、`SEND_MULTIPLE`；会从中文句子里正则捞出 URL。
- `adm://download?url=…` 直接建任务。
- activity-alias `com.dv.adm.AEditor` / `.Main` 保留（Via 之类的外部浏览器会记住 `AEditor`）。
- 声明了 `VIEW_DOWNLOADS`，可作为系统「下载器」；APK 安装优先走隐式 `ACTION_VIEW`（尊重系统的默认安装器），失败再回退 PackageInstaller 会话。

## 悬浮窗

`FloatingWindowService`（`specialUse`，`TYPE_APPLICATION_OVERLAY`，280 dp，最多 3 个任务），在 设置 → 界面 → 悬浮窗 里开关，需要悬浮窗权限。

## 已知限制 / 未迁移

- 桌面小组件、计划任务、批量导入导出、书签/历史、广告位。
- 设置里的通知 / 选项 / 界面等开关多数仍是界面状态（只有引擎、目录、语言、主题、单列表、悬浮窗真正被消费）。
- 站点管理、分类排序的数据仅存在于界面内，尚未接入下载请求。

## 关于 prism

`prism/` 是 [prism_ui](https://github.com/chen08209/prism_ui)（FlClash 的 Android 设计系统，GPL-3.0）的 Compose 移植快照：iOS 27 度量、四级表面、无涟漪按压层、自绘字形、Dock 滑动透镜、可选 AGSL 液态玻璃。本仓库里它作为 `:prism` 模块直接参与编译；上游开发工程在同机的 `prism-compose`。

同机的 `coui-icons` 只被用作图标包（ImageVector 定义，跟随 prism 色调染色）。

## 版本历史

- `9.0-prism`（当前）：界面全面改用 prism；底栏三个根页面；取消顶部工具栏与分段标签；下载列表改「一卡多行」；编辑器改底部面板；新增主题色与单列表开关；删除内置浏览器与设置里的「工具」组。
- `9.0-coui`：第一版，COUI（ColorOS 风格）界面 + 多线程下载内核。
