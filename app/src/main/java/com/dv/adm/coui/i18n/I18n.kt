package com.dv.adm.coui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * Lightweight runtime i18n keyed by the English source string.
 *
 * English is the key language (ADM has no Chinese resources of its own); Chinese lookups fall
 * back to English when a key is missing, so a new string never crashes or disappears.
 */
class I18n(val language: String) {
    val isChinese: Boolean = language.startsWith("zh")

    fun t(text: String): String = if (isChinese) ZH[text] ?: text else text

    fun f(template: String, vararg args: Any): String {
        val translated = t(template)
        return try {
            String.format(Locale.getDefault(), translated, *args)
        } catch (_: Exception) {
            translated
        }
    }
}

val LocalI18n = staticCompositionLocalOf { I18n("en") }

fun resolveLanguage(setting: String): String = when (setting) {
    "zh", "en" -> setting
    else -> Locale.getDefault().language
}

private val ZH: Map<String, String> = mapOf(
    // Common
    "Back" to "返回",
    "Cancel" to "取消",
    "Delete" to "删除",
    "With file" to "连同文件",
    "Save" to "保存",
    "Close" to "关闭",
    "More" to "更多",
    "Search" to "搜索",
    "Reset" to "重置",
    "Start" to "开始",
    "Edit" to "编辑",
    "Up" to "上移",
    "Down" to "下移",

    "Path, threads, UA, checksum" to "路径、线程、UA、校验值",
    "Engine" to "引擎",
    "Engine settings" to "下载引擎参数",
    "Engine, folder and retries" to "引擎、目录与重试",
    "Accent color" to "主题色",

    // Main / tabs
    "Downloads" to "下载",
    "Download" to "下载",
    "General" to "常规",
    "Advanced" to "高级",
    "All" to "全部",
    "Downloading" to "下载中",
    "Queue" to "队列",
    "Finished" to "已完成",
    "No active downloads" to "无活动下载",
    "No link found" to "未识别到链接",
    "File not found or no app can open it" to "文件不存在，或没有可打开它的应用",
    "Share" to "分享",
    "Copy link" to "复制链接",
    "Open folder" to "打开文件目录",
    "Links copied" to "已复制链接",
    "Folder not found" to "目录不存在",
    "Private folder; path copied" to "应用私有目录无法用文件管理器打开，路径已复制",
    "Allow ADM to install unknown apps" to "请先允许 ADM 安装未知应用",
    "Install failed" to "安装失败",
    "Installed" to "已安装",
    "%d downloading · %s" to "%d 个下载中 · %s",
    "Menu" to "菜单",
    "Start all" to "全部开始",
    "Stop all" to "全部停止",
    "%d selected" to "已选 %d 项",
    "Select all" to "全选",
    "Add download" to "添加下载",
    "Restart" to "重新开始",
    "List is empty" to "列表为空",
    "Nothing found" to "未找到",
    "Tap + to add a download" to "点按 + 添加下载",
    "Options" to "选项",
    "Clear successful" to "清除成功",
    "Clear failed" to "清除失败",
    "Category & sorting" to "分类与排序",
    "Site manager" to "站点管理",
    "Settings" to "设置",
    "Delete download?" to "删除下载？",
    "The download will be removed from the list. You can also delete the file from the folder." to
        "该任务将从列表中移除，也可以同时删除已下载的文件。",
    "Completed" to "已完成",
    "Queued" to "排队中",
    "Paused" to "已暂停",
    "Creating" to "创建中",
    "waiting in queue" to "等待队列",
    "stopped at %d%%" to "已暂停 %d%%",
    "unknown error" to "未知错误",
    "creating file" to "正在创建文件",
    "left %s" to "剩余 %s",
    "%s of %s" to "%s / %s",
    "%s · left %s" to "%s · 剩余 %s",
    "Selected" to "已选择",
    "Error" to "错误",
    "Finished" to "已完成",

    // File kinds
    "Video" to "视频",
    "Music" to "音乐",
    "Images" to "图片",
    "Documents" to "文档",
    "Archives" to "压缩包",
    "Programs" to "程序",
    "Others" to "其他",

    // Editor
    "Editor" to "编辑器",
    "New download" to "新建下载",
    "Properties" to "属性",
    "Link" to "链接",
    "Name" to "名称",
    "Folder for files" to "文件保存目录",
    "Choose a folder" to "选择目录",
    "Type" to "类型",
    "Advanced (path, speed, etc.)" to "高级（路径、速度等）",
    "Path, threads, speed limit, User-Agent, checksum" to "路径、线程、限速、User-Agent、校验值",
    "Path" to "路径",
    "User-Agent" to "User-Agent",
    "Checksum" to "校验值",
    "file name" to "文件名",
    "full path" to "完整路径",
    "custom User-Agent" to "自定义 User-Agent",
    "Threads and speed limit follow Settings → Downloading." to "线程数与限速跟随「设置 → 下载」。",

    // Properties
    "Status" to "状态",
    "Url" to "链接",
    "Size" to "大小",
    "Downloaded" to "已下载",
    "Remaining" to "剩余",
    "Speed" to "速度",
    "Creation time" to "创建时间",
    "Starting time" to "开始时间",
    "Finishing time" to "完成时间",
    "Message" to "消息",

    // Site manager
    "%d sites" to "%d 个站点",
    "Add site" to "添加站点",
    "Sites" to "站点",
    "Profiles store User-Agent, threads and authorization per host, matching ADM's site manager." to
        "按主机保存 User-Agent、线程与授权，对应 ADM 的站点管理。",
    "New site" to "新建站点",
    "Edit site" to "编辑站点",
    "Per-host threads, User-Agent and authorization" to "按主机设置线程、User-Agent 与授权",
    "Host" to "主机",

    // Filter
    "List filter" to "列表筛选",
    "Category" to "分类",
    "Sorting" to "排序",
    "Sort by" to "排序方式",
    "Ascending order" to "升序",
    "A → Z, small → large, old → new" to "A → Z，小 → 大，旧 → 新",
    "Z → A, large → small, new → old" to "Z → A，大 → 小，新 → 旧",
    "Time" to "时间",
    "Period" to "时间范围",
    "Categories combine with the All tab: no selection shows every file type." to
        "分类与「全部」标签配合：不选则显示所有类型。",
    "Date" to "日期",
    "Status" to "状态",
    "All time" to "全部时间",
    "Today" to "今天",
    "Yesterday" to "昨天",
    "Week" to "本周",
    "Month" to "本月",
    "Year" to "今年",

    // Settings
    "Simultaneous downloads" to "同时下载数",
    "%d downloads" to "%d 个下载",
    "Threads per download" to "线程数",
    "%d threads" to "%d 线程",
    "Download speed" to "下载速度",
    "Unlimited" to "不限速",
    "Minimum size of thread" to "最小分片大小",
    "%d kbyte" to "%d KB",
    "Maximum number of errors" to "最大错误数",
    "%d errors" to "%d 次",
    "Pause after error" to "出错后暂停",
    "%d sec." to "%d 秒",
    "Auto-resume" to "自动续传",
    "after error occurs and break connection" to "出错或连接中断后",
    "Create empty file" to "创建空文件",
    "to accelerate downloading" to "以加速下载",
    "Smart download" to "智能下载",
    "Multi-threading · automatic retry" to "多线程 · 自动重试",
    "Notifications" to "通知",
    "Pop-up messages" to "弹出消息",
    "after finishing" to "完成后",
    "Service icon" to "服务图标",
    "in Notification Bar" to "通知栏中",
    "Vibration" to "振动",
    "Sounds" to "声音",
    "Auto-start service" to "自动启动服务",
    "after turning on phone" to "开机后",
    "Only via Wi-Fi" to "仅 Wi-Fi",
    "ignore mobile internet" to "忽略移动网络",
    "Sort files" to "文件分类",
    "into folders by category" to "按类别放入文件夹",
    "Remember this folder" to "记住此目录",
    "Exit after finishing" to "完成后退出",
    "one card; off splits into in-progress and finished" to "开：一张卡；关：分进行中 / 已完成",
    "Single list" to "单列表",
    "combine Queue and Finished" to "合并队列与已完成",
    "Interface" to "界面",
    "Theme" to "主题",
    "System" to "跟随系统",
    "Light" to "浅色",
    "Dark" to "深色",
    "Language" to "语言",
    "English" to "English",
    "中文" to "中文",
    "Floating button" to "悬浮按钮",
    "in right-bottom corner" to "右下角",
    "hidden" to "隐藏",
    "Keep the Screen On" to "保持屏幕常亮",
    "Tools" to "工具",
    "Site-specific headers, threads and authorization" to "按站点设置请求头、线程与授权",
    "Filter by type, time and order" to "按类型、时间和顺序筛选",
    "Batch loading" to "批量下载",
    "Generate links using \$ placeholders" to "使用 \$ 占位符生成链接",
    "Export list of downloads" to "导出下载列表",
    "Save the list to a txt file" to "保存为 txt 文件",
    "Import downloads from txt file" to "从 txt 导入下载",
    "App" to "应用",
    "About" to "关于",
    "Send feedback" to "发送反馈",
    "Send" to "发送",
    "Report a problem to the developer" to "向开发者反馈问题",
    "Rate this App" to "评价应用",
    "Disable Ads" to "移除广告",
    "Remove advertising from the list" to "移除列表中的广告",
    "Version 9.0 · COUI 1.1.0" to "版本 9.0 · COUI 1.1.0",
    "Author: Dmitrij Voronoj" to "作者：Dmitrij Voronoj",
    "UI migration: Compose + COUI" to "界面迁移：Compose + COUI",
    "An interface-only migration of Advanced Download Manager 9.0 to the COUI (ColorOS) Compose design system." to
        "将 Advanced Download Manager 9.0 的界面迁移到 COUI（ColorOS）Compose 设计体系。",
    "An interface-only migration of Advanced Download Manager 9.0 to the prism design system." to
        "把 Advanced Download Manager 9.0 的界面重做成 prism 设计体系（只换界面）。",
    "Version 9.0 · prism" to "版本 9.0 · prism",
    "Floating window" to "悬浮窗",
    "Show downloads over all windows" to "在所有窗口上层显示下载进度",
    "Overlay permission is required" to "需要悬浮窗权限",
    "Grant" to "去授权",
    "Overlay permission denied" to "未获得悬浮窗权限",
    "Browser" to "浏览器",
    "Open browser" to "打开浏览器",
    "Preparing download…" to "准备下载…",
    "Floating download monitor" to "悬浮下载监视",
    "Open browser" to "打开浏览器",
    "%d active" to "%d 个进行中",

    // Browser
    "Url" to "网址",
    "Reload" to "刷新",
    "Stop" to "停止",
    "Forward" to "前进",
    "Home" to "主页",
    "Download this page" to "下载当前页",
    "Open in external browser" to "用外部浏览器打开",
    "Enter a URL" to "输入网址",
    "Page load failed" to "页面加载失败",
    "Bookmarks" to "书签",
    "History" to "历史",
)
