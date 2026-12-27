# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 结构，版本号遵循语义化版本。

## [1.2.1] — 2026-12-27

### 新增

- 填入「关于 → 我的原仓库」链接：`https://github.com/SyhRTw/HDR-Studio`，首项现在可点击跳转。
- 发布仓库地址：<https://github.com/SyhRTw/HDR-Studio>。

## [1.2.0] — 2026-12-27

### 界面

- 液态玻璃底栏按参考视频重做：深色胶囊底座、玻璃浮空选中滑块、青绿色选中图标与文字。
- 滑块使用独立的 Backdrop 玻璃层绘制，带镜片折射、模糊和色散描边；支持弹簧过渡。
- 触摸底栏时滑块快速跟手，拖动过程中实时切换选中的 Tab，并按速度/位移横向拉伸成液态胶囊；松手后吸附到最近的 Tab。
- 保留「修改 / 设置 / 关于」三个功能入口，仍支持触摸即选、左右滑动选择和 TalkBack 语义操作。

### 预测式返回

- 接入 `PredictiveBackHandler`：二级页面返回和「设置 / 关于」Tab 返回由系统返回手势进度驱动。
- 手势过程中真实渲染下层目标页面；当前页随进度缩放、横向跟随滑动边缘、淡出，并增加圆角与阴影。
- 到二级页面时，约 220 ms 的既有 Crossfade 隐藏在下层预览之下，避免提交瞬间的闪烁。
- 取消手势时用弹簧动画复位并移除目标预览；完成手势后快速补齐进度再执行 `ViewModel.goBack()`。
- 主「修改」页面不拦截返回，交给 Android 13+ 的系统级预测式退出动画（manifest 已启用 `enableOnBackInvokedCallback`）。

## [1.1.0] — 2026-12-27

### 新增

- 修改页实时直方图：RGB 三通道 + 亮度 Y 叠加、SDR/HDR 同步切换、线性/对数计数切换。
- SDR 直方图使用 0–100% 轴；HDR 直方图按当前标签满增益重建，使用 EV 轴并标出 0 EV = SDR 白点。
- 直方图按当前输出 ICC 色彩空间统计（sRGB / Display P3 / Rec.2020），自定义 ICC 会标注按 sRGB 统计。
- 直方图统计：阴影/高光通道溢出、超 SDR 白点比例、峰值、P50、P99。
- 底部液态玻璃 Tab 栏支持左右滑动选择：手指落在哪个 Tab 区域就切换到哪里，拖动经过时即时跳转。
- 关于页新增「关于与致谢」二级页面：
  - 「我的原仓库」位置已预留（`AboutLinks.OWN_REPOSITORY_URL`，当前显示“待填写”）。
  - 「使用的开源项目」标明作者 `Kyant0` 与仓库 `AndroidLiquidGlass`，点击整行跳转 GitHub。
- 预览图上限调整为最长边 1280 px / 160 万像素，使直方图和预览更新更流畅；导出分辨率不变。

### 测试

- 新增直方图 EV 轴、刻度与分位数单元测试，共 20 个 JVM 单元测试。

## [1.0.0] — 2026-12-27

### 新增

- SDR → Ultra HDR（JPEG_R）转换：基础 SDR 图 + 半分辨率增益图。
- 实时 SDR/HDR 预览与并排对比二级页面。
- HDR 参数：质量、Gamma、亮度（EV）、SDR/HDR 亮度比、对比度。
- 自定义液态玻璃底部 Tab 栏，基于 Kyant0/AndroidLiquidGlass（Backdrop 2.0.2）。
- 三个主 Tab：修改、设置、关于（关于页 Logo + 应用名）。
- ICC 配置：sRGB / Display P3 / Rec.2020 内置配置与自定义 `.icc` 导入。
- 元信息保留开关：EXIF/XMP、时间、位置、拍摄参数分组控制。
- 文件名前缀设置与自动时间戳命名。
- IPTC IIM 编辑器（UTF-8）。
- 导入 hdrgm HDR 标签（.xmp 或图片），并可选接管导出标签。
- 设备 HDR 类型、系统版本与机型展示。
- HDR 调度检测：酷安风格左右 SDR/HDR 测试框、窗口 HDR 请求切换、实时 HDR/SDR 比率、屏幕颜色模式与 HDR 类型。
- Ultra HDR 检测：本地 JPEG/MPF/GContainer/hdrgm/ISO 21496-1 解析与系统 Gainmap 交叉验证。
- 导出后自动结构校验；保存到 `Pictures/HDR Studio/`。
- 单位：17 个 JVM 单元测试、GitHub Actions CI、Issue/PR 模板、MIT 协议与第三方声明。

### 已知问题

- 自定义 ICC 仅作为色彩标记嵌入，不做像素转换。
- Android 13 及以下无法读取实时 HDR/SDR 比率。
- 导出分辨率限制为 1600 万像素，超大图会等比缩小。
- 部分社交应用会剥离 Ultra HDR 增益图。
