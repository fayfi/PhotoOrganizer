# PhotoOrganizer（拾光分类）

[![Android CI](https://github.com/fayfi/PhotoOrganizer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/fayfi/PhotoOrganizer/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/fayfi/PhotoOrganizer)](https://github.com/fayfi/PhotoOrganizer/releases)

面向 Android 手机与平板（含 REDMI K Pad 8.8" 16:10 横竖屏三区深度适配）的原生智能相册应用，支持**解法 3 纯净画廊**、**AI 动态子标签**、**两层沉浸看图**、**视觉模型防呆配置与真实看图校验**、**离线中文 OCR 以文搜图**、**重复与相似照片清理**、**虚拟预览 + 一键同步与撤销**以及**设置页一键检查 GitHub 更新**。

---

## v1.3.0 智能归类校准、动态拼图与清理体验升级

- **通用 6 分类默认基线（去过拟合）**：全新安装默认预置「人像与日常」「风景与美食」「聊天与截图」「笔记与资料」「票据与证件」「壁纸与素材」6 大通用分类，并将游戏、求职、AI 学习、小说穿搭等垂类移至可选场景预设包按需导入；从 v1.2.2 覆盖升级时自动补充 6 大通用分类并清理未使用的旧内置规则，同时完整保留已有照片的相册与自定义分类。
- **冷启动三层校准路由与批量抽查（Room v3 → v4 无损迁移）**：端侧保留 ML Kit 真实图像标签置信度并引入多类竞争边际校准，经真实样本校准锁定自动归档阈值 `0.85`（误分率 `0.00%`）；高把握照片自动归档并支持首页抽查条「点此抽查 / 单张改类 / 全部退回待整理」；收件箱一键采纳升级为精确计数「采纳推荐项 (N)」（仅采纳 `confidence >= 0.60` 且非未分类项）。
- **动态云端网格拼图与本地 OCR 隐私脱敏**：`ContactSheetBuilder` 引入 EXIF 方向校正、`aspectFit` 无裁剪留白以及按图幅/文本密度自动分流 `4×4 / 2×2 / 单图高清`；上传云端前通过 `OcrPrivacyRedactor` 本地脱敏手机号、身份证号、银行卡号、验证码与精确金额。
- **前置清理引导与客观保留依据**：新增扫描期精确 MD5 内容复用优化、24 小时相似连拍窗口与防链式合并；首页新增可关闭的重复清理引导条，清理页移除模糊的「最清晰」标签，改为「分辨率最高 / 原图体积最大 / 最早拍摄 / 保留原图」客观参数展示，并支持随时点击「保留这张」自由切换保留项。

## v1.2.2 核心可靠性与安全加固

- **MediaStore 原地无损同步与撤销（Android 10+）**：系统相册同步与一键还原全面切换为 `ContentResolver.update(RELATIVE_PATH)` 原地移动，完整保留媒体 `_ID`、`DATE_ADDED` 与 `DATE_TAKEN`，不打乱微信选图与系统相册「最近」时间线；已授「所有文件访问权限」时静默 0 弹窗完成批量同步，未授权时在 Android 11+ 自动合并为单次批量 `MediaStore.createWriteRequest` 授权（杜绝逐张弹窗）。
- **三态双账本同步对账（Room v2 → v3 无损迁移）**：引入 `UNSYNCED / SYNCED / OUT_OF_SYNC` 三态同步状态与原始相对路径记录；已同步照片改类、重命名或删除分类后自动标为待更新同步，重新扫描亦能识别系统相册内的外部移动与逐条可重试撤销。
- **Android 11+ 系统回收站安全清理与扫描性能修复**：重复清理改用单次批量 `MediaStore.createTrashRequest`「移入回收站（30 天可恢复）」取代不可逆物理删除；修复扫描期间重复图 `O(N²)` 聚类频繁触发问题，改为扫描结束后单次计算。

## v1.2.1 极简体验打磨

- **首页顶栏方案 C 极简收口**：未开启云端识别时隐藏首页 AI 胶囊，开启后仅以克制的「云端识别」状态徽章呈现；全局统一「智能识别 / 云端识别」自然中文文案，去除英文标签与技术术语。
- **14 项 P0 克制交互与信息降噪**：重构设置页分区与收纳层级、精简首页收件箱与画廊视觉噪音、统一大图查看器隐私标识展示与按需详情抽屉。
- **关键交互修复**：补全删除分类二次确认并将关联照片自动移回「待整理收件箱」，以及清理页删除确认与空选态保护；沿用 v1.2.0 固定正式签名，支持无缝覆盖升级。

## v1.2.0 亮点更新

- **REDMI K Pad 8.8" 16:10 横竖屏三区深度适配**：全新 `Compact / Medium / Expanded` 三档自适应布局，平板竖屏（~595dp）与横屏（~950dp）自动匹配导航栏、分栏网格与内容阅读宽度。
- **解法 3 纯净画廊与下拉刷新**：重构首页顶栏为极简纯净画廊布局，原生支持下拉刷新扫描，主视觉聚焦相册墙与顶部待整理收件箱。
- **AI 动态子标签（去写死）**：取消硬编码子分类，由端侧特征与云端视觉模型动态归纳精准场景子标签，并支持随时手动编辑。
- **两层沉浸看图体验**：第一层纯看图无文字/卡片遮挡，轻点底部 `ⓘ` 呼出第二层按需详情抽屉，查看分类依据、OCR 文本、子标签与快捷改类操作。
- **视觉模型防呆配置与真实 16×16 看图校验**：重构 AI 视觉引擎配置面板，内置 4 层参数防呆校验，测试连接直接发送真实 16×16 多模态图片实测视觉能力（拒绝纯文本假通）。
- **固定正式签名与一键检查更新**：CI 构建全面切换为固定正式签名发布（`PhotoOrganizer-v1.2.0-release.apk`），设置页新增一键检查 GitHub Releases 更新并直达 APK 下载。

---

## 核心特性

### 1. 待整理收件箱与动态非空相册（方案 C）
- 扫描完成后自动分流高把握照片至相册（支持抽查与一键退回），其余照片进入**待整理收件箱**按把握度由低到高排列，支持单张确认、改类或精确计数「采纳推荐项 (N)」。
- 首页相册墙仅展示**动态非空相册**（自动折叠空分类），默认提供 6 大通用分类，并可在分类管理中按需切换场景预设包（求职学习、游戏二次元、创作穿搭）或自定义分类。

### 2. 三层混合分类、自定义分类与 AI 自动聚类
- **第一层 · 规则引擎（离线 / 0 Token）**：解析小米/HyperOS 截屏包名（`Screenshot_..._<pkg>.jpg`）、小红书（`Camera_XHS_` / `Camera_1040g`）、美图（`MEITU_`）、微信、小米互传与相机 EXIF，默认跳过 `.globalTrash` / `.thumbnails` / `.gs*` / `.tmfs` / `.android` 等系统缓存与回收站目录。
- **第二层 · 端侧离线 AI（离线 / 0 Token）**：内置 Google ML Kit 离线中文 OCR 与图像标签模型进行加权打分；支持**自定义分类**（输入名称与自然语言描述即可自动推导视觉标签与关键词并实时本地重分类）。
- **第三层 · 可选云端 4×4 拼图与自动聚类（默认关闭）**：首页直达 **AI 引擎配置弹窗**，支持通义千问 VL、豆包视觉、Gemini、智谱 GLM-4V 或任意 OpenAI 兼容多模态接口，提供**一键测试连接**；除 4×4 编号拼图低 Token 兜底分类外，还可对未归类照片执行 **AI 自动聚类并提议新分类**。

### 3. 三套主题与平板 / 手机自适应布局
- 提供**宣纸暖白**、**极简纯白**与**暗夜深色**三套主题配色。
- 基于 Material 3 自适应导航：屏幕宽度 ≥ 600dp（如平板横竖屏）自动切换 `NavigationRail` 与多栏网格视图；手机端使用底部 `NavigationBar`。

### 4. 虚拟预览与一键同步（支持撤销）
- 扫描与分类过程**绝不修改原图路径**，先在应用内以虚拟相册视图预览与手动微调。
- 确认后可一键按**一级大类**同步至系统相册 `Pictures/拾光分类/<一级大类名称>/`，并记录完整 `sync_history`，支持随时一键撤销还原。

### 5. 离线中文 OCR 以文搜图
- 端侧自动提取图片中文/英文文本，结合 **Room FTS4 + CJK 二元分词索引** 与 `LIKE` 混合检索，快速按图中文字、文件名、来源应用或分类定位照片。

### 6. MD5 与 dHash 重复 / 相似图清理
- **完全重复（MD5）**：识别字节级一致的重复照片，默认保护最早原图。
- **相似连拍（64 位 dHash）**：基于感知哈希汉明距离（≤ 8）聚类相似连拍与微调图，默认保留最高清原图，一键释放存储空间。

### 7. 隐私保护盾（默认开启）
- 自动识别身份证、证件照、各类证书、个人简历、银行卡与财务凭证等敏感图片，强制标记为仅本地处理，**绝不参与云端拼图上传**。

---

## 技术栈

- **语言与构建**：Kotlin 2.0、Gradle 8.10（AGP 8.7、KSP）、minSdk 26 / targetSdk 35
- **UI 框架**：Jetpack Compose、Material 3、Material 3 Adaptive Navigation Suite、Coil 2
- **端侧 AI**：Google ML Kit Chinese Text Recognition、Google ML Kit Image Labeling
- **数据与后台**：Room + FTS4 全文检索、DataStore Preferences、WorkManager 增量后台扫描、ExifInterface
- **网络与序列化**（可选云端兜底）：OkHttp 4、Kotlinx Serialization

---

## 下载与安装（Releases）

1. 前往 [**GitHub Releases**](https://github.com/fayfi/PhotoOrganizer/releases) 下载最新正式签名 APK（例如 `PhotoOrganizer-v1.3.0-release.apk`），或直接在应用内「设置 → 检查更新」一键检测并下载。
2. 在 Android 手机或平板上直接点击安装（首次需在系统设置中允许「安装未知应用」），或使用 ADB 安装：
   ```bash
   adb install -r PhotoOrganizer-v1.3.0-release.apk
   ```
   > **从 v1.0 / v1.1 Debug 版升级提示**：v1.2.0 起切换为固定正式签名，首次升级需先卸载旧版 Debug APK 再安装；从 v1.2.0 起后续版本均支持无缝覆盖升级。
3. **权限说明**：
   - 首次扫描仅需授予相册读取权限（Android 13+ 为 `READ_MEDIA_IMAGES`），即可离线完成虚拟分类与以文搜图。
   - 使用「一键同步到系统相册」「撤销同步」或「重复清理」执行真实文件移动/删除时，按应用引导授予「所有文件访问权限」即可。

---

## 本地构建

### 环境要求
- **JDK 17**（如 Eclipse Temurin 17）
- **Android SDK**（包含 `platforms;android-35` 与对应 `build-tools`）

### 构建与测试
1. 在项目根目录创建 `local.properties`（已被 `.gitignore` 忽略），指向本机 Android SDK 路径：
   ```properties
   sdk.dir=/path/to/your/android-sdk
   ```
2. 运行单元测试与 Debug APK 构建：
   - **macOS / Linux**：
     ```bash
     ./gradlew testDebugUnitTest
     ./gradlew assembleDebug
     ```
   - **Windows (PowerShell)**：
     ```powershell
     .\gradlew.bat testDebugUnitTest
     .\gradlew.bat assembleDebug
     ```
3. 编译产物位于：`app/build/outputs/apk/debug/app-debug.apk`
