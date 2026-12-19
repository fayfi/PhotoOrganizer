# PhotoOrganizer（拾光分类）v1.0

面向 **REDMI K Pad（HyperOS 平板横竖屏）** 与 Android 手机的原生离线照片自动分类、中文 OCR 以文搜图与重复照片清理应用。

## 核心特性
- **三层混合分类引擎**：
  - **第一层（规则引擎，0 Token）**：识别小米/HyperOS 截屏包名（`Screenshot_..._<pkg>.jpg`）、小红书（`Camera_XHS_` / `Camera_1040g`）、美图（`MEITU_`）、微信、小米互传与相机 EXIF，默认跳过 `.globalTrash` / `.thumbnails` / `.gs*` / `.tmfs` / `.android`。
  - **第二层（端侧离线 AI，0 Token）**：内置 Google ML Kit 中文 OCR 与图像标签模型，对 8 大类 25 子类（可在设置中增删改关键词并瞬间本地重分类）进行加权打分；默认开启**隐私保护盾**，身份证/证件照/证书/简历/银行卡/凭证绝不上传云端。
  - **第三层（可选云端 4×4 拼图兜底）**：默认关闭，支持一键填入通义千问 VL、豆包视觉、Gemini、智谱 GLM-4V 等 OpenAI 兼容接口，每次最多将 16 张低置信度非隐私图拼成单张 4×4 编号图发送以节省 Token。
- **虚拟预览 → 一键同步系统相册（支持一键撤销）**：扫描绝不移动原图；同步时按一级大类归档到 `Pictures/拾光分类/<一级大类名称>/` 并记录 `sync_history`，随时可一键撤销还原。
- **以文搜图**：Room FTS4（CJK 二元分词索引）+ `LIKE` 混合检索，支持搜图中中文文字、文件名、来源应用与分类。
- **重复与相似清理**：MD5 完全重复（默认保留最早原图）+ 64 位 dHash 相似连拍聚类（汉明距离 ≤ 8，默认保留最高清原图）。
- **平板与手机自适应界面**：宽度 ≥ 600dp 自动切换 `NavigationRail` + 双栏网格，手机使用底部 `NavigationBar`。

## 本地构建
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
编译产物：`app/build/outputs/apk/debug/app-debug.apk`（本项目已复制至 `dist/PhotoOrganizer-v1.0-debug.apk`）。

## REDMI K Pad 安装指南（3 步）
1. **传输或 ADB 安装**：将 `dist/PhotoOrganizer-v1.0-debug.apk` 通过数据线/小米互传拷贝到平板并点击安装（首次需在 HyperOS 中允许「安装未知应用」）；或连接电脑开启 USB 调试后执行：`adb install -r dist\PhotoOrganizer-v1.0-debug.apk`。
2. **授予相册读取权限**：打开「拾光分类」，点击「一键扫描」并允许读取图片权限（Android 13+ 为 `READ_MEDIA_IMAGES`），即可离线完成虚拟分类与以文搜图（此时不移动任何原图）。
3. **按需开启所有文件访问权限**：当你需要使用「一键同步到系统相册」「撤销同步」或「重复清理」真实移动/删除文件时，按弹窗提示前往系统设置开启「所有文件访问权限」即可。
