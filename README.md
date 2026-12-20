# PhotoOrganizer（拾光分类）

[![Android CI](https://github.com/fayfi/PhotoOrganizer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/fayfi/PhotoOrganizer/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/fayfi/PhotoOrganizer)](https://github.com/fayfi/PhotoOrganizer/releases)

面向 Android 手机与平板（含 HyperOS 横竖屏适配）的原生离线智能相册应用，支持**三层混合自动分类**、**离线中文 OCR 以文搜图**、**重复与相似照片清理**以及**虚拟预览 + 一键同步与撤销**。

---

## 核心特性

### 1. 三层混合分类引擎
- **第一层 · 规则引擎（离线 / 0 Token）**：解析小米/HyperOS 截屏包名（`Screenshot_..._<pkg>.jpg`）、小红书（`Camera_XHS_` / `Camera_1040g`）、美图（`MEITU_`）、微信、小米互传与相机 EXIF，默认跳过 `.globalTrash` / `.thumbnails` / `.gs*` / `.tmfs` / `.android` 等系统缓存与回收站目录。
- **第二层 · 端侧离线 AI（离线 / 0 Token）**：内置 Google ML Kit 离线中文 OCR 与图像标签模型，对 8 大类 25 子类进行加权打分，支持在设置页自定义增删改分类关键词并实时本地重分类。
- **第三层 · 可选云端 4×4 拼图兜底（默认关闭）**：按需接入通义千问 VL、豆包视觉、Gemini、智谱 GLM-4V 或任意 OpenAI 兼容多模态接口，最多将 16 张低置信度**非隐私**照片拼成单张 4×4 编号图批量分类，大幅节省 Token。

### 2. 虚拟预览与一键同步（支持撤销）
- 扫描与分类过程**绝不修改原图路径**，先在应用内以虚拟相册视图预览与手动微调。
- 确认后可一键按**一级大类**同步至系统相册 `Pictures/拾光分类/<一级大类名称>/`，并记录完整 `sync_history`，支持随时一键撤销还原。

### 3. 离线中文 OCR 以文搜图
- 端侧自动提取图片中文/英文文本，结合 **Room FTS4 + CJK 二元分词索引** 与 `LIKE` 混合检索，快速按图中文字、文件名、来源应用或分类定位照片。

### 4. MD5 与 dHash 重复 / 相似图清理
- **完全重复（MD5）**：识别字节级一致的重复照片，默认保护最早原图。
- **相似连拍（64 位 dHash）**：基于感知哈希汉明距离（≤ 8）聚类相似连拍与微调图，默认保留最高清原图，一键释放存储空间。

### 5. 隐私保护盾（默认开启）
- 自动识别身份证、证件照、各类证书、个人简历、银行卡与财务凭证等敏感图片，强制标记为仅本地处理，**绝不参与云端拼图上传**。

### 6. 平板 / 手机自适应布局
- 基于 Material 3 自适应导航：屏幕宽度 ≥ 600dp（如平板横竖屏）自动切换 `NavigationRail` 与多栏网格视图；手机端使用底部 `NavigationBar`。

---

## 技术栈

- **语言与构建**：Kotlin 2.0、Gradle 8.10（AGP 8.7、KSP）、minSdk 26 / targetSdk 35
- **UI 框架**：Jetpack Compose、Material 3、Material 3 Adaptive Navigation Suite、Coil 2
- **端侧 AI**：Google ML Kit Chinese Text Recognition、Google ML Kit Image Labeling
- **数据与后台**：Room + FTS4 全文检索、DataStore Preferences、WorkManager 增量后台扫描、ExifInterface
- **网络与序列化**（可选云端兜底）：OkHttp 4、Kotlinx Serialization

---

## 下载与安装（Releases）

1. 前往 [**GitHub Releases**](https://github.com/fayfi/PhotoOrganizer/releases) 下载最新版本 APK（例如 `PhotoOrganizer-v1.0.0-debug.apk`）。
2. 在 Android 手机或平板上直接点击安装（首次需在系统设置中允许「安装未知应用」），或使用 ADB 安装：
   ```bash
   adb install -r PhotoOrganizer-v1.0.0-debug.apk
   ```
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
