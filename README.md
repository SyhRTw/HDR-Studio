<div align="center">
  <img src="docs/icon.png" width="112" alt="HDR Studio logo">
  <h1>HDR Studio</h1>
  <p><strong>把普通 SDR 图片转换为真正的 Ultra HDR（JPEG_R）</strong><br>全程本地算法 · 实时 HDR 直方图 · 可编辑元信息 · 屏幕 HDR 调度检测</p>

  <p>
    <img src="https://img.shields.io/badge/License-MIT-1677FF?style=flat-square" alt="MIT License">
    <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 10+">
    <img src="https://img.shields.io/badge/Kotlin-2.5-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
    <img src="https://img.shields.io/badge/Compose-BOM%202026.12-4285F4?style=flat-square" alt="Compose">
    <img src="https://img.shields.io/badge/Internet%20permission-none-12B76A?style=flat-square" alt="No Internet permission">
  </p>
</div>

HDR Studio 是一个开源的 Android 图片工具：选择一张标准 SDR 图片，调整 HDR 增益与曝光，生成兼容 Android 14+ 的 **Ultra HDR JPEG**。文件在普通看图软件里退化为 SDR 基础图，在支持 HDR 的屏幕和相册中则可以触发真实高光。

所有算法、元数据解析与检测都在手机本地完成。应用**不申请 INTERNET 权限**，不上传照片。

> 界面语言：简体中文 · `minSdk 29`（Android 10） · `targetSdk 37` · 版本 1.2.1

---

## 界面与底部 Tab

底部使用三个 Tab，方便单手在主流程中切换：

| Tab | 内容 |
| --- | --- |
| **修改** | 选图、实时 SDR/HDR 预览、实时 HDR 直方图、HDR 质量、HDR Gamma、HDR 亮度、SDR/HDR 亮度比、HDR 对比度、导出 Ultra HDR |
| **设置** | ICC 配置、文件名前缀、元信息保留、IPTC、HDR 标签导入、HDR 类型、系统版本与机型、HDR 调度检测、Ultra HDR 检测 |
| **关于** | 居中偏上的 HDR Studio Logo 与应用名，以及「关于与致谢」二级页 |

设置页顶部有 **「SDR / HDR 对比」** 二级页面：左侧显示标准 SDR 基础图，右侧显示 HDR 版本，并用大号数字显示**当前图片最高亮度比**（例如 `400%`）。这个比例随「SDR / HDR 亮度比」滑块或导入的 HDR 标签实时变化。

「HDR 调度检测」页沿用酷安 HDR 检测页那种**左右对比框**布局：左边是 `SDR` 面板，右边是 `HDR` 面板；右框通过系统 Gainmap 管线绘制真正的 4× 白色标签。如果右侧明显更亮，说明系统已经在为 HDR 内容分配额外亮度。面板下方并排显示 HDR/SDR 比率、屏幕颜色模式支持与 HDR 类型支持。

底部栏使用开源项目 **Kyant0/AndroidLiquidGlass**（Maven 坐标 `io.github.kyant0:backdrop:2.0.2`，Apache-2.0）实现真正的液态玻璃效果：页面内容先被绘制进 `layerBackdrop`，底栏再对其进行 vibrancy、blur 与 lens 折射，而不是用半透明渐变冒充玻璃。Android 13+ 会启用折射，Android 12 会启用模糊，较低版本自动降级为可读的玻璃底色。

当前底栏采用参考视频中的**深色液态玻璃胶囊**风格，仍保留「修改 / 设置 / 关于」三个功能入口：黑色玻璃底、青绿色选中图标与文字、带镜片折射和色散描边的浮空滑块。滑块与选中态通过弹簧动画移动；按住并左右滑动时滑块会跟随手指并横向拉伸，松手后吸附到最近的 Tab，点击时则滑向目标位置。旧版的白色玻璃底栏与纯色选中块已被替换。

底栏支持**触摸即选**与**左右滑动选择**：手指落在哪个 Tab 区域就切换到哪个位置，按住并左右滑动时会随手指经过的位置连续跳转。

系统返回手势已接入**预测式返回**（Predictive Back）：

- 从二级页面返回，或在「设置 / 关于」主 Tab 按系统返回时，目标页面会真实渲染在当前页下层；当前页随手指进度缩放、横移、淡出并出现圆角，下层页面预先可见。
- 取消手势时页面会弹性回到原位；完成手势后快速补齐剩余动画并切换页面，避免闪烁。
- 在「修改」主页面不拦截返回，交由系统处理；Android 13+ 支持系统级退出预测，manifest 已开启 `enableOnBackInvokedCallback`。Android 13 以下仍保留系统返回行为。
- 顶栏的返回按钮继续使用原有的 Crossfade 过渡。

**关于与致谢**二级页面有仓库位置：第一个「我的原仓库」指向本项目的 GitHub 仓库 [SyhRTw/HDR-Studio](https://github.com/SyhRTw/HDR-Studio)；第二个列出本项目实际使用的 `Kyant0 / AndroidLiquidGlass`，标明作者与仓库，整行可点击打开 GitHub。

---

## 功能清单（对应需求 1–15）

| # | 需求 | 实现位置 |
| --- | --- | --- |
| 1 | 编辑 ICC 配置 | 设置 → ICC 配置：输出 sRGB / Display P3 / Rec.2020 / 自定义 `.icc`；内置配置写入 JPEG APP2，P3/Rec.2020 会做像素色域转换 |
| 2 | 调节 HDR 质量 | 修改 → HDR 质量（50–100%，控制基础 JPEG 与增益图压缩质量） |
| 3 | HDR Gamma | 修改 → HDR Gamma（0.5–2.0；同时影响增益曲线与 `hdrgm:Gamma` 标签） |
| 4 | HDR 亮度 | 修改 → HDR 亮度（−2.00 ～ +2.00 EV，线性曝光） |
| 5 | SDR/HDR 亮度比 | 修改 → SDR / HDR 亮度比（1–8×，即 100%–800%）；对比二级页同步显示最高亮度比 |
| 6 | 展示机型支持的 HDR 类型 | 设置 → 支持的 HDR 类型（来自 `Display.HdrCapabilities`，并显示逐项说明、峰值亮度、刷新率等） |
| 7 | 系统版本与机型 | 设置 → 系统版本与机型（厂商、型号、Android 版本/API、安全补丁、构建号、SoC、ABI、显示链路） |
| 8 | HDR 对比度 | 修改 → HDR 对比度（0.5–2.0×，以中灰为轴） |
| 9 | HDR 调度检测 | 设置 → HDR 调度检测：酷安风格的左右 SDR/HDR 测试框，右框用真正的 4× 增益图内容；同时显示 HDR/SDR 比率、屏幕颜色模式与 HDR 类型。可切换窗口 HDR 请求并刷新系统实时比率 |
| 10 | 修改文件名前缀 | 设置 → 文件名前缀；导出命名为 `前缀_原图名_时间戳.jpg` |
| 11 | 保留图片元信息 | 设置 → 保留图片元信息（EXIF / XMP 总开关） |
| 12 | 保留地址、时间与基本参数 | 设置 → 11 的子开关：地址信息、时间信息、拍摄基本参数；按需写入 GPS、拍摄时间、相机/镜头/曝光等字段 |
| 13 | 导入 HDR 标签 | 设置 → 导入 HDR 标签：从 `.xmp` 或图片中读取 `hdrgm` 字段，并可接管导出 HDR 参数 |
| 14 | 支持 IPTC 标签 | 设置 → IPTC 标签：标题、关键词、描述、作者、版权、城市、省州、国家、供稿方、日期等，写入 JPEG APP13（IPTC IIM，UTF-8） |
| 15 | 图片 Ultra HDR 检测 | 设置 → Ultra HDR 检测：本机解析 JPEG 标记、MPF、GContainer、hdrgm、ISO 21496-1 与增益图；Android 14+ 再用系统 Gainmap API 交叉验证 |

此外：

- 实时预览与导出共用同一套 CPU 管线，不会出现“预览一个样、导出另一个样”。
- **预测式返回**：系统返回手势驱动页面缩放、横移、淡出，下层真实目标页预览；支持取消回弹与完成后切换；Edit 主页面交给系统处理。
- **实时直方图**：RGB 三通道叠加 + 亮度 Y；SDR 使用 0–100% 轴，HDR 使用 EV 轴（0 EV = SDR 白点），可切换线性/对数计数，并显示 P50/P99/峰值、通道溢出与超过 SDR 白点的比例。直方图跟随预览的 SDR/HDR 状态，并按当前输出 ICC 色彩空间统计。
- 导出文件使用 Ultra HDR v1 规范布局，并同时写入 **ISO 21496-1 APP2** 元数据，提升 Android 15+/跨平台阅读器兼容性。
- 从相册选择图片，保存到 `Pictures/HDR Studio/`；无需存储权限。
- 可选导入自定义 ICC 时，仅作为色彩标记嵌入，**不做像素转换**（UI 中会明确提示）。
- 所有参数和设置使用 `SharedPreferences` 持久化，重启应用后保留。

---

## 预览与真实 HDR

Android 14+ 上，应用把生成的缩略基础图通过 `Bitmap.setGainmap()` 交给系统合成器，并为窗口设置 `ActivityInfo.COLOR_MODE_HDR`。在支持 HDR 的屏幕上，对比页右侧的 HDR 面板会显示真实高光；其他环境会自动回退到 SDR 基础图，但**导出的文件不变**。设置页的「HDR 调度检测」会直接读取系统当前回报的 HDR/SDR 比率，用来判断是屏幕、亮度策略还是系统合成没有给出额外余量。

> HDR 截图或录屏经过系统 tone mapping 后可能看不出亮度差异；请以真实屏幕的显示与「HDR 调度检测」结果为准。

---

## 构建

环境要求：

- JDK 17
- Android SDK Platform **37.2**、Build Tools **37.0.0**
- 工程自带 Gradle 9.9.3 Wrapper（并带 SHA-256 校验）

```bash
git clone https://github.com/SyhRTw/HDR-Studio.git hdr-studio
cd hdr-studio
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Debug APK：`app/build/outputs/apk/debug/app-debug.apk`。

也可以用 Android Studio 直接打开根目录同步 Gradle。项目使用 AGP 9.5.3、Kotlin 2.5.0、Compose BOM 2026.12.00、`compileSdk 37.2`。

### 在 ARM64 Linux 主机上构建

AGP 从 Maven 拉取的 Linux `aapt2` 为 x86_64 版本。若在 ARM64 设备/容器中本地构建，需要准备可执行的 aarch64 `aapt2`（或通过 qemu-user 运行 x86_64 版本），并在用户级 `~/.gradle/gradle.properties` 中设置：

```properties
android.aapt2FromMavenOverride=/absolute/path/to/aapt2
```

GitHub Actions 的 x86_64 runner 不需要这一额外步骤。

### 发布签名

Debug APK 可直接安装测试。公开分发时请使用自己的 keystore 构建 release：

```bash
cp keystore.properties.example keystore.properties
# 编辑 keystore.properties，填入自己的 keystore 路径与密码
./gradlew :app:assembleRelease
```

`keystore.properties`、`*.jks` 和 `*.keystore` 已被 `.gitignore` 忽略。没有该文件时，release 构建会生成**未签名** APK（不可直接安装），这是有意为之，避免把开发签名混入正式版本。

### CI

[`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) 在 push、PR 和手动触发时安装 JDK 17、Android SDK 37.2 与 Build Tools 37.0.0，运行单元测试并构建 Debug APK，上传为 artifact `HDRStudio-debug`。

### 图标

应用图标是原创绘图，由 [`tools/generate_icons.py`](tools/generate_icons.py) 生成的确定性资源：

```bash
python3 tools/generate_icons.py
```

脚本会更新自适应图标（背景、前景、单色 themed icon）、`docs/icon.png` 等资源；需要 Pillow 和 numpy。由于 `minSdk 29`，应用只使用自适应图标，不需要旧式 PNG mipmap。

---

## 使用

1. 打开「修改」，点击右上角或空状态中的 **选择图片**，选一张 SDR 照片（也支持已经在手机里的 HDR 图片，程序会重新生成增益图）。
2. 拖动 HDR 参数，观察预览、峰值亮度比以及实时直方图。直方图卡片的 `SDR / HDR` 开关与预览同步；`线性 / 对数` 只改变计数高度，不改变图像。HDR 直方图按当前 HDR 标签的满增益重建，EV 轴的 0 对应 SDR 白点。
3. 点击 **导出 Ultra HDR 图片**，文件会保存到 `Pictures/HDR Studio/`。导出后会立刻用本地解析器做结构校验，结果卡片会显示「Ultra HDR 结构校验通过」。
4. 前往「设置 → SDR / HDR 对比」查看左右对比，或到「设置 → Ultra HDR 检测」重新上传导出的文件验证。
5. 在「关于」页点击 **关于与致谢**，可进入二级页面查看仓库位置；第二项可直接跳转到 Kyant0/AndroidLiquidGlass 的 GitHub 仓库。
6. 若想确认手机是否真的在给 HDR 分配亮度余量，打开「设置 → HDR 调度检测」，观察左右两个测试面板的亮度差并点击刷新；结论区会给出系统实时 HDR/SDR 比率与判定。

---

## 元信息与隐私

- **EXIF / XMP**：由「保留图片元信息」控制。原图方向已被应用到像素，因此输出 `Orientation` 永远写成 1；源图中的 GPS、时间、相机参数只有在对应子开关开启时才会复制。源 XMP 的非 HDR 字段只有在时间、位置、拍摄参数**三项全部开启**时才会被清洗后合并进主图；关闭任一项时源 XMP 整体跳过，防止 XMP 中隐藏的位置/时间字段泄露。旧 HDR 字段永远不会被带到新文件里。
- **IPTC**：IPTC IIM 写入 JPEG APP13，独立于 EXIF 保留开关；设置页/Tab 中都可以查看与编辑。空字段不写入。
- **ICC**：作为输出配置显式选择；内置 sRGB、Display P3、Rec.2020 配置来自 CC0 的 Compact ICC Profiles。自定义 ICC 只作为标记写入，UI 中会提示不建议用它来改变颜色。
- **HDR 标签**：始终根据当前参数或导入的标签写入；这是 HDR 文件的核心，不受元信息保留开关影响。
- **隐私**：应用没有 INTERNET 权限。图片拷贝到应用私有的 `cacheDir/work`，最近一次载入的源文件覆盖后删除；验证用的临时文件会清理。运行时会把当前图片/预览位图保存在内存中，在离开应用后由系统回收。

**注意**：保留 GPS/相机参数会把隐私信息写入导出的 JPEG。分享给他人之前，请检查并在设置中关闭「地址信息」；IPTC 编辑器中的城市/国家等文本字段也需要手动清空，因为它独立于 EXIF 保留开关。

---

## 技术实现

详细说明见 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)。核心要点：

1. **输入**：`ImageDecoder` 解码并应用 EXIF 方向；宽色域输入通过软件 Canvas 转到 sRGB 线性空间处理。
2. **SDR 基础图**：亮度/对比度以线性光处理；HDR Gamma 同时作为增益曲线指数和 `hdrgm:Gamma`。
3. **增益图**：以 sRGB 感知亮度生成高光遮罩，按 8-bit 存储为半分辨率灰度 JPEG；编码公式保证解码端通过 `stored^(1/Gamma)` 恢复遮罩形状。
4. **封装**：手工组装 `JPEG_R`：主图 + XMP GContainer + MPF APP2 + ISO 21496-1 APP2 + 增益图 JPEG 次图。没有 native 依赖。
5. **ICC**：内置色彩空间用线性矩阵转换像素并以对应传递函数编码；自定义 ICC 仅标记。JPEG APP2 ICC 分段写入。
6. **检测**：自己的 JPEG 扫描器只读取标记与 APP 段，不依赖第三方解析库；系统 Gainmap API 作为 Android 14+ 的第二信号。
7. **调度检测**：`Display.HdrCapabilities`、`Display.Mode.supportedHdrTypes`、`Window.colorMode`，以及 Android 14 的 `Display.getHdrSdrRatio()`。
8. **预测式返回**：`PredictiveBackHandler` 读取 `BackEventCompat.progress`，在自建的路由容器中同时渲染当前页与目标页；手势取消用弹簧复位，手势完成时调用 `ViewModel` 回退并等待路由过渡结束。`Edit` 主页的返回交给 Activity 的预测式退出。
9. **直方图**：从已处理预览中系统抽样（最多约 30 万次采样），在目标 ICC 空间转换颜色并以 8-bit 编码得到 SDR 分布；HDR 分布把基础图线性值与标签增益图结合，按 EV 分箱。RGB 曲线与亮度曲线共用高度归一化，UI 可选对数或线性计数。

导出分辨率限制在最多 1600 万像素、最长边 6000 像素，以避免手机内存不足；更大图片会被等比缩小，UI 会标明导出尺寸。不会恢复源图中已经过曝丢失的细节，只会对现有高光做增益扩展。

---

## 项目结构

```text
app/src/main/java/com/hdrstudio/app/
├── MainActivity.kt                 # 入口；窗口色彩模式、系统栏
├── HdrStudioViewModel.kt           # 状态、选图、预览、导出、检测调度
├── model/Models.kt                 # 参数、标签、结果与快照数据模型
├── model/AboutLinks.kt             # 关于页仓库链接（原仓库地址预留）
├── data/SettingsStore.kt           # SharedPreferences 持久化
├── device/DeviceProbe.kt           # Build / Display / HDR 调度探测
├── image/
│   ├── ColorMath.kt                # sRGB/P3/BT.2020 矩阵、LUT、增益公式
│   ├── HdrProcessor.kt             # SDR→HDR 像素管线与 Gainmap 预览
│   ├── Histogram.kt                # 直方图计算、EV 轴、亮度权重
│   ├── JpegScanner.kt              # JPEG 标记、MPF 扫描
│   ├── MetadataCodec.kt            # hdrgm、IPTC、ISO 21496-1、ICC 编解码
│   ├── UltraHdrEncoder.kt          # Ultra HDR 容器组装
│   ├── ExifHelper.kt               # 选择性 EXIF 复制
│   ├── ImageLoader.kt              # 解码、sRGB 转换、URI 拷贝
│   ├── ImageFileInspector.kt       # 文件结构 + EXIF + 本地 Ultra HDR 判定
│   └── IccProfiles.kt              # 内置/自定义 ICC 解析与选择
└── ui/
    ├── HdrStudioApp.kt             # 路由、Scaffold、Snackbar、BackHandler
    ├── components/                 # 液态玻璃底栏、直方图卡片、滑块、按钮等
    ├── screens/                    # 修改、设置、关于（含关于与致谢二级页）及各二级页面
    └── theme/Theme.kt              # 颜色、字体与形状
app/src/main/assets/icc/            # CC0 sRGB / Display P3 / Rec.2020 ICC
app/src/test/                       # JVM 单元测试（20 个）
tools/generate_icons.py             # 图标生成脚本
docs/ARCHITECTURE.md                # 格式与算法说明
```

---

## 测试

```bash
./gradlew :app:testDebugUnitTest
```

单元测试覆盖：

- hdrgm XMP 解析（双引号、单引号、命名空间重映射、数组值）
- ISO 21496-1 元数据往返
- IPTC 字段（含中文 UTF-8 与重复关键词）往返
- XMP 清洗（保留版权/作者信息、移除 HDR 与旧容器字段）
- Ultra HDR 容器组装：合成标记与真实 JPEG 夹具两种输入；MPF 偏移与长度、GContainer、次图 XMP/ISO、ICC、EXIF、IPTC、XMP 体积回退
- 颜色矩阵白点保持、HDR 增益曲线方向、导入标签覆盖、分辨率预算
- 直方图 EV 轴范围、SDR/HDR 刻度生成、分位数与最高占用箱

Android 上的真实 HDR 亮度表现、系统 HDR 调度与相册行为依赖设备，需要真机验证；相关检测入口已经做进应用。

---

## 已知限制

- **HDR 预览**需要 HDR 屏幕、Android 14+ 与系统 Gainmap 支持；否则显示 SDR 基础图。文件依然会携带增益图。
- **HDR 调度检测**依赖 Android 14 的 `Display.getHdrSdrRatio()`。Android 10–13 只能显示屏幕能力与窗口请求，结论会明确标记为“无法确认”。
- **厂商行为**千差万别：省电模式、亮度限制、显示模式、系统 HDR 策略都可能让窗口请求 HDR 后仍无额外亮度余量。
- **自定义 ICC**只写标记，不转换像素；内置 sRGB / P3 / Rec.2020 才会转换。
- **输入透明通道**会覆盖到白色背景；JPEG 不支持透明。
- **超大图片**会等比缩小到 1600 万像素以内，这是为了在手机上避免 OOM；预览与直方图使用最长边 1280 像素以内的预览图，直方图采用系统抽样以保持实时响应，不是逐像素精确统计。
- **直方图**按当前「输出 ICC」的色彩空间统计（内置 sRGB/P3/Rec.2020 会做线性转换）；自定义 ICC 只作为标记，直方图按 sRGB 统计并在卡片中标注。HDR 轴使用满增益重建，不随可变屏幕余量实时缩放。
- **直方图的 SDR/HDR 切换**与图片预览的 SDR/HDR 开关共用同一个状态；HDR 分布反映生成的目标 HDR，而不是捕获设备实际面板亮度。
- **已有 HDR 源图**会被作为普通输入重新生成增益图，不会沿用原来的增益图内容；来源标签可用于导入。
- **IPTC 范围**为常用 IIM 字段，不包含完整的 IPTC Extension / XMP 全字段编辑。
- **文本**目前只有简体中文界面，未做多语言。
- **Ultra HDR 文件兼容性**：部分社交/聊天应用会剥离增益图，导出后请用本应用的「Ultra HDR 检测」或系统相册确认。
- **元数据**：自定义 MakerNote、缩略图等未知 EXIF 块不会被完整复制；常见相机字段会按开关保留。

---

## 参与贡献

欢迎提交 Issue 和 Pull Request，详见 [`CONTRIBUTING.md`](CONTRIBUTING.md)、[`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) 与 [`SECURITY.md`](SECURITY.md)。提交前请先阅读行为准则；不能公开的隐私或安全问题请走私密渠道。

适合第一次贡献的方向：

- 补充更多输入/输出容器（AVIF/HEIF JPEG_R 等）
- 更完整的 ICC 色彩管理（自定义 ICC 的颜色转换）
- 自定义 HDR 预设与批量转换
- 更多语言的界面翻译
- HDR 实机兼容性报告（请先去掉照片元数据）

---

## 开源协议

HDR Studio 自身代码以 [MIT License](LICENSE) 发布。
第三方组件与 CC0 ICC 配置的完整说明见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) 与 [`licenses/`](licenses/)。

Ultra HDR 是 Google/Android 的规范与商标；AndroidLiquidGlass 由 Kyant0 开发。本项目与这些组织无关联。

---

## 致谢

- [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) — 液态玻璃底栏（`io.github.kyant0:backdrop`）
- [Kyant0/Shapes](https://github.com/Kyant0/Shapes) — 液态玻璃胶囊形状
- [saucecontrol/Compact-ICC-Profiles](https://github.com/saucecontrol/Compact-ICC-Profiles) — CC0 ICC 配置
- Android Ultra HDR Image Format 规范与 AOSP `libultrahdr`（兼容性参考）
- Jetpack Compose、AndroidX 与所有为本项目提供基础能力的开源作者
