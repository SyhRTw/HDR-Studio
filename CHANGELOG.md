# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 结构，版本号遵循语义化版本。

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
