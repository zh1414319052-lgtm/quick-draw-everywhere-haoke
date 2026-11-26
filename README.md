# 随处速画（Quick Draw Everywhere · 浩科优化版）

[![Download on Haoke Tools](https://img.shields.io/badge/Download-Haoke%20Tools-2563EB.svg)](https://www.haoke.org/software/64345406b33e1ee5?platform=android)

> **正式安装包下载 / Official Release Download**：请前往浩科工具站本软件详情页获取 👉 [https://www.haoke.org/software/64345406b33e1ee5?platform=android](https://www.haoke.org/software/64345406b33e1ee5?platform=android)

本项目是基于 [Tomer Rosenfeld / Quick-Draw-Everywhere](https://github.com/rosenpin/quick-draw-everywhere)（基线 `1.9`，提交 `3d0639a`）的 Android 社区体验优化版，提供随时随地悬浮呼出的轻量画板、屏幕透视涂鸦、图片标注打码、多页自动草稿与作品库管理，全程**纯本地运行、无 `INTERNET` 权限、无广告与遥测**。

---

## 当前正式版本（Release `1.9-haoke.2`）

- **版本号 / Version**：`1.9-haoke.2`（`versionCode 121`）
- **应用包名 / Application ID**：`com.tomer.draw.haoke`（独立包名，可与上游 `com.tomer.draw` 共存，数据独立保存）
- **系统要求 / Requirements**：Android 4.1+（`minSdk 16`，`targetSdk 35`，无原生 ABI 限制）
- **正式安装包校验 / Artifact Checksum**：
  - 文件名：`随处速画_1.9-haoke.2_正式版.apk`
  - 文件大小：`2,075,553` 字节
  - APK SHA-256：`8E7448F566C69C45C950BA760A7FC3C2AF63358998BC54FB785CA030C663CB68`
  - 专用 RSA-3072 签名证书 SHA-256：`ae86e5dd04069bca3d44635271f0f2102056c073b989e67cdee5909d2fcd052a`（v1 / v2 验签通过）

---

## 本版优化与新增功能（中文）

1. **中英文与系统首选语言适配**：严格按系统语言列表第一项自动切换简体中文（所有 `zh` 变体）或英文（其余语言回退英文），覆盖应用名、界面、工具、对话框与通知；内置可商用字体 **Noto Sans SC（SIL OFL 1.1）**。
2. **底图与涂鸦双层分离 & 绘图工具扩展**：
   - 修复旧版 `DrawMove` 静态单例串数据及每帧重复解码底图卡顿；导入底图后橡皮擦仅擦涂鸦层，不再破坏原图。
   - 新增/开放 **自由画笔（圆头平滑）、荧光笔（半透明高亮）、直线、箭头、矩形、圆形、椭圆、马赛克打码笔、吸管取色**，支持实心/空心、虚线与马赛克块大小调节。
   - 新增**可撤销一键清空**、**双指捏合缩放（1x–6x）与平移（右上角一键复位）**、**自由框选裁剪与 90° 顺时针旋转**、**手写笔压感与仅手写笔防误触**。
3. **增强文字标注**：支持多行输入、12sp–48sp 字号调节、5 种文字背景标签底色，支持画布上直接拖动微调位置、轻点修改或删除。
4. **屏幕透视涂鸦、纸张底纹与按需截屏**：
   - 支持 **0%–100% 画布背景不透明度**与顶部一键切换透明透视涂鸦（零新增权限即可覆盖屏幕圈画/临摹）。
   - 内置 6 种纸张底纹：**空白纸、护眼黑板、方格纸、横线纸、点阵纸、透明底（支持导出透明 PNG）**。
   - 支持按需触发的**截取底层屏幕**（点击时通过短期 `ScreenCaptureService` 申请一次系统投屏授权，抓取单帧载入画布后立刻停止释放）。
5. **分享闭环、多页草稿与快捷唤起**：
   - 支持画布与图库**一键分享**、**复制图片到剪贴板**，以及接收其他 App（相册/系统截屏）的**“分享 / 编辑 → 随处速画”**直达标注。
   - 支持**跨进程本地自动保存与多页草稿本**（新建页、切页、删页），防止后台杀进程丢失草稿。
   - 新增系统下拉通知栏**快捷开关磁贴（Quick Settings Tile）**，以及悬浮球**长按快捷菜单**、大小/空闲透明度调节与靠边空闲自动半隐藏。
6. **现代工作室视觉 UI、全幅大画板与全局触感反馈**：
   - 全新 **Studio Ink（深炭墨 + 活力钴蓝 + 柔雾灰卡片）** 视觉重设，默认悬浮画布提升至可用安全区高度 **94%**（支持一键切换 **100% 全屏画布**），底部工具栏悬浮叠在画布底部且收起时触摸透传，彻底消除底部留白，大幅扩展实际作画空间。
   - 全应用按钮与卡片统一接入原生 **Ripple 水波纹 + 按压微缩回弹 + 轻触觉震动 + 顶部工具状态轻提示**（涵盖顶栏、底栏、底部面板色块与工具按钮、主页三联卡、作品卡片及悬浮铅笔球）。
   - 作品库支持 **JPG / PNG 双格式角标**、**按日期分组**、单项重命名/分享/复制/编辑/删除及**多选批量分享/删除**；数据保存于 `Pictures/Quick Draw Everywhere`，适配 Android 10+ MediaStore。

---

## What's New & Features (English)

- **Primary-Language Localization**: Automatically selects Simplified Chinese for any `zh*` primary system locale and English otherwise across launcher name, UI, dialogs, and notifications; bundles commercial-safe **Noto Sans SC (SIL OFL 1.1)**.
- **Layered Drawing Engine & Full Toolset**: Separates background images from the stroke layer so the eraser never damages imported photos. Includes Pen, Highlighter, Line, Arrow, Rectangle, Circle, Ellipse, Mosaic pixelation brush, Eyedropper, fill/dashed toggles, undoable clear, pinch zoom/pan (1x–6x) with one-tap reset, free crop, 90° rotation, and stylus pressure / stylus-only palm rejection.
- **Rich Text Annotations**: Multi-line text, 12sp–48sp sizing, 5 pill background styles, drag-to-reposition, and tap-to-edit/delete.
- **See-Through Overlay, Paper Templates & On-Demand Screen Capture**: 0%–100% canvas opacity slider and one-tap see-through drawing over other apps; 6 templates (Blank, Blackboard, Grid, Lined, Dotted, Transparent PNG export); optional one-shot MediaProjection screen capture (`ScreenCaptureService`) that releases immediately after capturing a single frame.
- **Sharing, Multi-Page Auto Drafts & Quick Access**: Share/copy directly from canvas or gallery, receive external `ACTION_SEND`/`ACTION_EDIT` images, auto-saved multi-page local drafts across process restarts, Quick Settings Tile, long-press bubble shortcuts, customizable bubble size/opacity/edge half-hide, and redesigned Studio Ink UI with date-grouped batch gallery management.
- **Privacy**: Completely offline with **no `INTERNET` permission**, no telemetry, no remote popup, and no cloud sync.

---

## 本地构建说明 / Building from Source

- **环境要求**：JDK 21、Android SDK 37（`compileSdk 37` / `targetSdk 35` / `minSdk 16`）、随库自带 Gradle `9.7.1` Wrapper（AGP `9.4.1`）。
- **调试版构建与单元测试**：
  ```powershell
  .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
  ```
- **正式版签名构建**：签名密钥与密码保存在仓库外部受保护目录，不随源码提供。构建正式签名包时通过进程环境变量传入：
  - `QDE_KEYSTORE`：正式 PKCS12/JKS 密钥库路径
  - `QDE_KEY_ALIAS`：密钥别名
  - `QDE_STORE_PASS` / `QDE_KEY_PASS`：密钥库与私钥密码
  ```powershell
  .\gradlew.bat :app:testDebugUnitTest :app:assembleRelease :app:lintRelease
  ```

---

## 验证结果与已知边界 / Verification & Boundaries

- **自动化检查**：JVM 单元测试 2 项通过；`lintRelease` **0 错误**；MuMu 模拟器 18 项仪器测试通过（涵盖撤销/重做、橡皮擦底图保护、可撤销清空、透明 PNG 导出与吸管、多页草稿持久化、MediaStore 读写重命名、主语言资源选择等）。
- **运行时检查**：正式 R8 混淆签名包已在 **OnePlus PKG110（Android 17 / API 37）物理真机** 与 MuMu 模拟器（Android 12）完成全流程实测（冷启动、首页、大画布与全屏切换、方格纸、实时选色、矩形/箭头/荧光笔/马赛克/防擦穿橡皮擦、透明透视涂鸦、保存回流与分组设置页），无崩溃日志；Android 9 及以下旧存储分支、平板手写笔真实压感及各厂商 ROM 通知栏磁贴表现尚未覆盖真机全量验证。
- **在线更新通知**：本版暂未启用联网与客户端更新通知（保持纯离线无 `INTERNET` 权限），待后续网站渠道完善后另行评估。

---

## 上游归属与许可 / Upstream Attribution & Licensing

- **上游项目 / Upstream**：[rosenpin/quick-draw-everywhere](https://github.com/rosenpin/quick-draw-everywhere)（原作者 Tomer Rosenfeld）
- **许可说明**：
  - 上游 Tomer Rosenfeld 自有代码提供额外 MIT 授权，同时保留历史 GPL-3.0 声明（见 [LICENSE](LICENSE)）。
  - 第三方组件与字体保留各自归属与许可：`DrawView`（Oscar G. Medina Cruz，Apache-2.0）、`TapBarMenu`（Michal Drabik）、`Noto Sans SC`（SIL OFL 1.1），详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
