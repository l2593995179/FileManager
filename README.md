# 文件管理器（FileManager）

一款对标 FV 文件管理器（FolderV）的**零广告**本地安卓文件管理器，使用 Kotlin + Jetpack Compose 编写。
本项目为自研实现，不包含任何第三方广告 SDK。

当前版本：**v2.3**（versionCode 11，minSdk 26 / targetSdk 34）

- 更新日志：[docs/CHANGELOG.md](docs/CHANGELOG.md)
- 开发文档：[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)
- v2.3 APK 下载：https://aka.doubaocdn.com/s/USSm2PXm77

## 主要功能

- **首页**：内部存储卡片（总容量 / 已用 / 剩余 / 使用比例，读取失败有兜底与重试）、分类入口（图片、视频、音频、文档、下载）、常用功能宫格
- **文件管理**：列表 / 宫格双视图、类型 + 大小 + 时间副标题、图片缩略图、视频首帧封面、APK 应用图标
- **返回 / 前进**：多级返回栈，恢复路径、选中状态与滚动位置
- **双窗格**：左右独立两栏（宽屏并排，窄屏 < 600dp 自动切单栏并提供左右窗格切换）
- **侧边导航抽屉**：QQ 式左侧滑出，支持从左边缘右滑呼出与顶部汉堡按钮打开，覆盖全部功能入口并高亮当前项
- **浏览器**：多标签 / 无痕、主页常用站点、书签、历史、下载、广告拦截、无图模式、夜间模式、桌面 UA、自定义 UA、字号、用户脚本、查看源码、资源嗅探、页面内查找
- **扫一扫**：相机权限申请、zxing 扫码；网址直接进内置浏览器，普通文本可复制 / 搜索；支持手动输入兜底
- **私密保险库**：PIN 码（SHA-256 存哈希），密码错误只提示重试、不锁定；不提供清空保险库入口
- **视频播放器**：基于 Media3 ExoPlayer，双指缩放、拖动、亮度 / 音量手势、长按倍速（档位可选）、倍速菜单（0.5x–4x）、水平 / 垂直镜像、旋转、画面缩放、外挂字幕（自动匹配同目录 + 手动选择，GBK / UTF-16 自动转码）、续播记忆、上一集 / 下一集
- **文件操作**：复制 / 剪切 / 粘贴（同名冲突弹窗：覆盖或自动改名；空间不足提示）、批量重命名、压缩、删除（移入回收站前二次确认）、回收站还原 / 彻底删除（二次确认） / 清空
- **其他**：应用管理（APK 提取）、HTTP 文件共享（局域网下载 / 上传）、收藏、最近访问、空间分析、深浅色主题、设置

## 构建

环境要求：JDK 17、Android SDK（compileSdk 34）、Gradle 8.7。

```bash
# 1. 配置 SDK 路径
cp local.properties.example local.properties
# 编辑 local.properties 中的 sdk.dir

# 2. 打包 Debug APK
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 3. 运行单元测试与 Lint
./gradlew testDebugUnitTest lintDebug
```

工程使用阿里云镜像仓库（见 `settings.gradle.kts`），国内网络可直接构建。

## 工程结构

```
app/src/main/java/com/example/filemanager/
├── MainActivity.kt              入口 Activity（主题、权限）
├── data/
│   ├── FileItem.kt              文件项模型
│   ├── FileRepository.kt        文件系统读写、存储信息、回收站、保险库、粘贴冲突等
│   └── BrowserRepository.kt     浏览器偏好持久化
├── browser/AdBlocker.kt         广告拦截规则
├── server/HttpServer.kt         局域网 HTTP 文件服务
├── preview/
│   ├── DocumentText.kt          文本文档预览
│   └── Subtitles.kt             字幕编码转换 / 匹配
├── viewmodel/FileViewModel.kt   全局状态与所有文件操作
└── ui/
    ├── MainScreen.kt            主框架：侧边抽屉、顶栏、双窗格、底栏、确认弹窗、忙碌遮罩
    ├── HomeScreen.kt            首页
    ├── FileListScreen.kt        列表 / 宫格 / 右侧窗格
    ├── VideoPlayerScreen.kt     视频播放器
    ├── BrowserScreen.kt         内置浏览器
    ├── ScanScreen.kt            扫一扫
    ├── VaultScreen.kt           保险库
    ├── PreviewScreen.kt         图片 / 文本 / 音视频预览
    ├── AppsScreen.kt / HttpServerScreen.kt / SettingsScreen.kt / Dialogs.kt ...
    └── components/              图标与缩略图
```

## 测试

- JVM 单元测试 + Robolectric + Lint，共 28 项：文档文本解析、仓库操作、HTTP 服务（含 WebDAV）、字幕、缩略图、浏览器、界面冒烟测试

## 版本记录

| 版本 | versionCode | 内容 |
| --- | --- | --- |
| v2.3 | 11 | 取消保险库密码错误 5 次锁定 30 秒；移除“忘记密码清空保险库”入口 |
| v2.2 | 10 | 按 SRS V1.0 补全：扫一扫、双窗格、返回/前进栈、滚动记忆、存储卡片重试、粘贴冲突与空间校验 |
| v2.1 | 9 | 内置浏览器（Via 风格全功能） |
| v2.0 | 8 | 内置全屏视频播放器（手势、倍速、镜像、缩放、字幕、续播） |
| v1.6 | 7 | 图片/视频/APK/App 目录缩略图 |
| v1.5 | 6 | 深色主题修复、返回键重写、性能与稳定性 |
| v1.4 | 5 | 核心文件操作、回收站、压缩解压、批量重命名 |
| v1.3 | 4 | 详情/哈希、收藏、最近、搜索、内置预览、文档解析、保险库、HTTP/WebDAV |
| v1.2 | 3 | 首个可安装版本（首页、分类、应用管理、空间分析、设置） |

完整更新日志见 [docs/CHANGELOG.md](docs/CHANGELOG.md)，开发与发版流程见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

## 声明

- 本项目为独立自研实现，与 FolderV / FV 文件管理器无关联，未使用其任何代码或资源。
- Debug 包使用 Android 默认调试签名，仅供测试安装；正式发布请自行配置签名。
