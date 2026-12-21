# 开发文档（DEVELOPMENT）

> 项目：自研零广告安卓文件管理器（对标 FV 文件管理器专业版）
> 仓库：https://github.com/l2593995179/FileManager
> 当前版本：v2.3（versionCode 11）

## 1. 技术栈

| 项 | 选型 |
| --- | --- |
| 语言 | Kotlin 1.9.24 |
| UI | Jetpack Compose（compose compiler 1.5.14，BOM 2024.06.00，Material3） |
| 架构 | 单 Activity + Compose，MVVM（`FileViewModel` 持有全部页面状态） |
| 构建 | AGP 8.5.2 + Gradle 8.7 + JDK 17 |
| SDK | minSdk 26 / compileSdk 34 / targetSdk 34 |
| 图片加载 | Coil 2.6.0 |
| 视频播放 | AndroidX Media3 ExoPlayer 1.3.1 |
| 扫码 | zxing core 3.5.3 + zxing-android-embedded 4.3.0 |
| 测试 | JUnit 4.13.2 + Robolectric 4.12.2 + androidx.test:core 1.6.1 |

**零广告原则**：不引入任何广告 SDK（如优量汇、穿山甲、AdMob 等），不申请联网以外的无关权限；浏览器内“广告拦截”为本地 URL 规则，不依赖第三方服务。

## 2. 工程结构

```
FileManager/
├── README.md                     # 项目介绍、功能列表、构建说明
├── local.properties.example      # 本地 SDK 路径模板（复制为 local.properties）
├── docs/
│   ├── CHANGELOG.md              # 更新日志
│   └── DEVELOPMENT.md            # 本文档
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/
        │   └── java/com/example/filemanager/
        │       ├── MainActivity.kt              # 唯一 Activity，edge-to-edge + 根 Composable
        │       ├── browser/AdBlocker.kt         # 广告 URL 拦截规则
        │       ├── data/
        │       │   ├── FileItem.kt              # 文件模型（路径、大小、扩展名、类型）
        │       │   ├── FileRepository.kt        # 文件 I/O 仓库（增删改、压缩、回收站、保险库、哈希、存储信息）
        │       │   └── BrowserRepository.kt     # 浏览器数据（书签、历史、脚本、设置）
        │       ├── preview/
        │       │   ├── DocumentText.kt          # docx / xlsx / pptx 纯文本提取
        │       │   └── Subtitles.kt             # 字幕探测、编码转 UTF-8、MIME
        │       ├── server/HttpServer.kt         # 局域网 HTTP 文件共享 + WebDAV
        │       ├── ui/
        │       │   ├── MainScreen.kt            # 主框架：抽屉、顶栏、路由、双窗格、各类确认弹窗
        │       │   ├── HomeScreen.kt            # 首页：存储卡片、分类入口、功能宫格
        │       │   ├── FileListScreen.kt        # 文件列表/宫格、右窗格、空态
        │       │   ├── ScanScreen.kt            # 扫一扫（相机权限 + 解析结果处理）
        │       │   ├── VaultScreen.kt           # 保险库（设置密码、解锁）
        │       │   ├── PreviewScreen.kt         # 内置预览（文本/图片/音频/文档）
        │       │   ├── VideoPlayerScreen.kt     # 全屏视频播放器
        │       │   ├── BrowserScreen.kt         # 内置浏览器
        │       │   ├── SettingsScreen.kt        # 设置（主题、排序、版本信息）
        │       │   ├── AppsScreen.kt            # 应用管理
        │       │   ├── HttpServerScreen.kt      # HTTP 共享 / WebDAV 页面
        │       │   ├── Dialogs.kt               # 新建、重命名、详情等通用弹窗
        │       │   ├── BatchRenameDialog.kt     # 批量重命名
        │       │   ├── DetailsDialog.kt         # 文件详情（哈希）
        │       │   └── components/
        │       │       ├── FileTypeIcon.kt      # 按扩展名映射图标与类型文案
        │       │       ├── Theme.kt             # 浅色/深色 Material3 配色、Accent 主色
        │       │       └── Thumbnails.kt        # 图片/视频/APK/App 目录图标、内存缓存、占位块
        │       └── viewmodel/FileViewModel.kt   # 全局状态、导航栈、粘贴冲突、忙碌锁
        └── test/java/com/example/filemanager/  # 7 个测试类，共 28 项单测
```

## 3. 核心设计

### 3.1 状态管理
- 全应用只有一个 `FileViewModel`（在 `MainActivity` 中 `remember { FileViewModel(applicationContext) }` 创建），通过参数向下传递，避免多实例状态不一致。
- `Screen` 枚举描述当前页面：`HOME / FILES / IMAGES / VIDEOS / AUDIO / DOCS / DOWNLOADS / HTTP / VAULT / APPS / FAVORITES / RECENT / TRASH / ANALYZE / SETTINGS / PREVIEW / BROWSER / SCAN`。
- `NavSnapshot` 记录路径快照，形成前进/后退栈：
  - 顶栏返回统一走 `vm.handleBack()` → `vm.goUp()`：同页面路径回上一级；否则回退历史快照；到首页再按返回由系统退出。
  - 预览页、浏览器页、`BrowserDialog`、搜索栏各自优先拦截返回键，最后才交给 `vm`。

### 3.2 抽屉导航（QQ 式）
- `ModalNavigationDrawer` + `DrawerState`：左缘手势滑出 + 顶栏汉堡按钮两种方式。
- `gesturesEnabled` 在 `Screen.PREVIEW`、`Screen.BROWSER`、`Screen.SCAN` 时为 `false`，避免与视频手势、网页横滑冲突。
- 侧栏头部为蓝色圆角文件夹图标 + “文件管理器 / v2.3 · 本地文件管理 · 无广告”；条目点击后 `vm.exitToScreen(s)` 并关闭抽屉。

### 3.3 双窗格
- 通过 `BoxWithConstraints` 判断 `maxWidth >= 600.dp`：宽屏左右并排（1dp 分隔线），窄屏单栏 + 顶栏“左右窗格切换”按钮。
- 右窗格状态（`rightPath` / `rightItems` / `enterRight` / `rightGoUp` / `refreshRight`）独立于左窗格，两个窗格都能滚动、进入子目录、返回上一级、刷新。

### 3.4 文件安全
- 删除进应用私有回收站，可还原/彻底删除/清空；彻底删除与清空均有确认弹窗。
- 粘贴前检查目标剩余空间；同名冲突弹窗选择“覆盖”或“保留两者”（自动追加 (1)、(2)…）。
- 保险库密码仅存哈希（`repo.setPin` / `repo.checkPin` / `repo.vaultPin`）；密码错误只提示“密码错误，请重试”，**不限次数、不锁定**；按产品要求不提供“忘记密码清空保险库/重置密码”入口，代码中也不保留 `resetVault` 方法。
- 耗时操作通过 `busy` 状态防重入并显示半透明遮罩。

### 3.5 视频播放器要点（`VideoPlayerScreen.kt`）
- 手势由单个 `pointerInput` + `awaitEachGesture` 状态机实现，模式：未定 → 快进快退 / 亮度 / 音量 / 缩放 / 长按倍速。
- 长按 420ms 进入临时倍速（档位持久化在 `SharedPreferences("fm_prefs")` 的 `longpress_speed`），松手调用 `setPlaybackSpeed(speed)` 恢复。
- 全屏：进入隐藏系统栏，退出恢复系统栏、屏幕方向与窗口亮度。
- 续播位置每 2 秒保存一次，切换字幕时保留当前进度重新 `setMediaItem`。
- 字幕：`SubtitleUtil.prepare()` 将非 UTF-8 字幕转码到缓存目录后交给 ExoPlayer。

### 3.6 浏览器要点（`BrowserScreen.kt`）
- `BrowserState` 封装全部 WebView 逻辑，Compose 只读状态并调用方法。
- `shouldInterceptRequest` 命中 `AdBlocker.shouldBlock(url)` 返回空响应实现拦截。
- 用户脚本在 `onPageFinished` 自动注入；夜间模式通过注入 CSS filter 实现。
- 下载交给系统 `DownloadManager`，保存到公共 Download 目录。
- `BrowserScreen(vm, initialUrl, onExit)`：扫一扫识别到链接时通过 `vm.openBrowserWith(url)` 设置 `pendingBrowserUrl`，进入后自动加载并清空该值。

### 3.7 扫一扫（`ScanScreen.kt`）
- 使用 `ScanContract` + `ScanOptions`（QR 码 + 常见一维条码，开启可能缺失的摄像头）。
- 启动前检查并申请 `CAMERA` 权限；拒绝后展示说明与“我已授权，重试”“去设置开启”按钮；无相机设备给出提示。
- 结果处理：http(s) 链接 → 内置浏览器；其它文本 → 可复制卡片 + 百度搜索入口；另有手动输入框兜底。

### 3.8 缩略图（`Thumbnails.kt`）
- 图片：按目标尺寸 `inSampleSize` 采样解码；视频：`MediaMetadataRetriever` 取首帧并叠加播放角标；APK 与 `Android/data|obb/<包名>` 目录读取应用图标。
- `ThumbCache` 内存 LRU，key 含 `lastModified + size`，文件替换自动失效；任何异常返回 `null` 由 UI 回退占位图标。
- `PlaceholderTile` 统一占位样式。

## 4. 权限说明

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 内置浏览器、局域网 HTTP 共享 |
| `ACCESS_NETWORK_STATE` | 网络状态判断 |
| `CAMERA` | 扫一扫（运行时申请，可拒绝） |
| 存储权限（按系统版本） | 文件浏览与管理 |

`android.hardware.camera`、`android.hardware.camera.autofocus` 均声明 `required="false"`，无摄像头设备也可安装。

## 5. 本地构建与测试

### 5.1 准备
```bash
cp local.properties.example local.properties
# 编辑 local.properties：sdk.dir=/你的/Android/Sdk
```
要求 JDK 17、Android SDK Platform 34、Build-Tools 34.x。

### 5.2 命令
```bash
# 编译 Debug APK
./gradlew assembleDebug

# 运行全部单元测试（28 项）
./gradlew testDebugUnitTest

# 静态检查
./gradlew lintDebug

# 一条命令：构建 + 测试 + Lint
./gradlew assembleDebug testDebugUnitTest lintDebug
```
产物：`app/build/outputs/apk/debug/app-debug.apk`。
测试报告：`app/build/reports/tests/testDebugUnitTest/index.html`；Lint 报告：`app/build/reports/lint-results-debug.html`。

### 5.3 测试覆盖（7 个测试类 / 28 项）
| 测试类 | 覆盖内容 |
| --- | --- |
| `FileRepositoryTest` | 新建/重命名/压缩/解压、回收站删除还原彻底删除、保险库移入还原、粘贴复制剪切、MD5 与大小格式化、PIN 哈希校验 |
| `HttpServerTest` | HTTP 索引与文件下载、WebDAV PROPFIND 207 Multi-Status |
| `ThumbnailsTest` | App 目录包名识别、图片缩略图解码与缓存、损坏视频返回 null 不崩溃 |
| `SubtitleTest` | 同名字幕优先匹配、UTF-8 保留原文件、GBK 转 UTF-8、MIME 映射、时间格式化 |
| `DocumentTextTest` | docx / xlsx / pptx 文本提取、损坏文件返回“解析失败” |
| `BrowserTest` | 广告拦截规则、书签/历史/脚本 CRUD、设置持久化、地址归一化与搜索引擎 |
| `MainActivitySmokeTest` | Robolectric 启动 Activity 并走完生命周期不崩溃 |

> 说明：云端无 KVM/真机，无法运行 Android 模拟器；UI 行为以 Robolectric + JVM 单测 + Lint 验证，真机安装包由用户侧验证。

## 6. 发版流程（版本迭代规范）

1. 修改 `app/build.gradle.kts`：`versionName` 按语义化递增（新功能 +0.1，修复 +0.1），`versionCode` 必 +1。
2. 更新 `docs/CHANGELOG.md`：新增 `## vX.Y（versionCode N）` 段，按“新增 / 优化 / 修复 / 工程”分类。
3. 更新 `SettingsScreen` 中显示的版本文字与 `README.md` 的版本记录。
4. 运行 `./gradlew assembleDebug testDebugUnitTest lintDebug`，确认：单测 0 失败、Lint 0 errors。
5. 复制产物为 `FileManager-vX.Y.apk` 并交付用户。
6. 提交代码到 GitHub：`main` 分支，提交信息格式：
   - `feat(scope): 描述` 新功能
   - `fix(scope): 描述` 修复
   - `docs: 描述` 文档
   - `test: 描述` 测试
   - `chore: 描述` 工程配置
7. 在 GitHub 仓库的 Releases 页面（手动或用 `gh release create`）打 tag `vX.Y` 并附上 CHANGELOG 对应段落与 APK。

## 7. 常见问题

- **构建提示找不到 SDK**：检查 `local.properties` 的 `sdk.dir` 是否为本机路径（该文件不入库）。
- **Gradle 下载慢**：`settings.gradle.kts` 已配置阿里云镜像 + google()/mavenCentral()，可按需调整仓库顺序。
- **新增页面**：在 `Screen` 加枚举 → `FileViewModel` 加状态/入口 → `MainScreen` 的 `when(screen)` 与抽屉条目各加一支 → 如需拦截返回键在 `handleBack()` 中加入。
- **新增浏览器弹窗**：在 `BrowserDialog` 加枚举 → `when (state.dialog)` 加分支 → 写对应 Composable。
- **不要引入广告 SDK 或统计 SDK**。
