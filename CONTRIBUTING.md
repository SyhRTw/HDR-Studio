# Contributing to HDR Studio

感谢你愿意改进 HDR Studio！这是一个以“本机处理、隐私优先”为目标的 Android 工具，欢迎 issue、文档修正、翻译、兼容性报告与代码贡献。

## 开始之前

- 请先阅读 [行为准则](CODE_OF_CONDUCT.md)。
- 安全问题请不要公开提 issue，按 [SECURITY.md](SECURITY.md) 私密报告。
- 提 issue 时请去掉照片、GPS、账号等隐私；样例图片最好使用你自己拍摄且不含敏感信息的 SDR 图片。

## 开发环境

- JDK 17
- Android SDK Platform 37.2 + Build Tools 37.0.0
- Gradle 由 Wrapper 提供（9.9.3）
- 推荐 Android Studio，但命令行即可完成全部构建与测试

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

如果是在 ARM64 Linux（包括改成可构建环境的 Android 手机）上编译，需要自行提供 aarch64 `aapt2`，并在用户级 `~/.gradle/gradle.properties` 中设置 `android.aapt2FromMavenOverride`。不要在仓库内提交 `local.properties`、SDK 路径或机器的 `aapt2` 路径。

## 代码约定

- Kotlin，4 空格缩进，遵循官方 Kotlin 风格；格式遵循仓库的 `.editorconfig`。
- Compose UI 放在 `ui/` 下；算法与格式处理放在 `image/` 下，不要依赖 Compose。
- 保持应用**无网络权限**。引入任何联网库前必须先在 issue 中讨论。
- 字节级格式处理（XMP、ISO 21496-1、MPF、IPTC、ICC、JPEG）请补充 JVM 单元测试；尽量把逻辑做成不依赖 Android 类的纯函数。
- 涉及 UI 的修改，请在真实设备上检查至少一轮：Android 10（或较旧系统）与 Android 14+ HDR 设备（如条件允许）。
- 不要提交密钥、keystore、个人照片、带元数据的测试图片或 `build/` 产物。

## 提交流程

1. Fork 并创建功能分支，例如 `feat/gainmap-quality`。
2. 写清改动目的；小步提交，提交信息建议使用 Conventional Commits 风格（`feat:`, `fix:`, `docs:`）。
3. 运行 `./gradlew :app:testDebugUnitTest :app:assembleDebug`。
4. 在 PR 中说明：
   - 改了什么、为什么；
   - 是否改了字节格式或元信息行为；
   - 真实设备验证结果（机型、Android 版本、HDR 能力）；
   - 相关 issue 链接。
5. 通过审核后合并。提交即表示你同意以 MIT License 贡献该改动。

## 格式兼容性改动

Ultra HDR 容器、hdrgm、ISO 21496-1、MPF、IPTC、ICC 的改动属于高风险改动。请至少提供：

- 修改前后的字节级单元测试；
- 至少一张真实导出文件在 Android 14+ 设备上的相册/系统解码验证；
- 如果可能，用外部工具（例如 libultrahdr 的检查工具）交叉验证的说明。

## 文档与翻译

- README 以简体中文为主。新增语言请在 `docs/` 下新增对应文件并在 README 链接。
- 界面目前是中文硬编码文案；欢迎把它迁移到资源文件并补充英文，但请单独提交一个 PR，避免与行为改动混在一起。

## 问题分类

- **Bug**：使用 Bug 报告模板，附上机型、Android 版本、HDR 调度检测结果与复现步骤。
- **功能建议**：使用功能请求模板，优先描述使用场景。
- **HDR 设备兼容性**：使用 HDR 兼容性报告模板，请**不要**上传原始照片或完整诊断包。
- **安全**：走私密报告。
