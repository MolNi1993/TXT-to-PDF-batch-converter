# TXT to PDF batch converter

[English](README.md) · [Français](README.fr.md) · [Deutsch](README.de.md) · [Русский](README.ru.md) · **中文** · [हिन्दी](README.hi.md)

**TXT → PDF** 是一款 Android 应用，可将纯文本文件（`.txt`）转换为 PDF——一次处理一个文件、多个文件或整个文件夹。所有操作都在设备上完成：应用没有联网权限，也不使用任何外部库。

**下载：**APK 位于[发布页面](../../releases/latest)。需要 Android 8.0 或更高版本。

<p>
<img src="docs/screenshots/zh/1-language-selection.png" width="200" alt="首次启动时选择语言">
<img src="docs/screenshots/zh/2-progress.png" width="200" alt="正在转换">
<img src="docs/screenshots/zh/3-result.png" width="200" alt="结果">
<img src="docs/screenshots/zh/4-settings.png" width="200" alt="设置">
</p>

## 功能

- **批量转换：**选择一个或多个 `.txt` 文件，或整个文件夹——其中的每个 `.txt` 文件都会被转换。
- **可自由选择输出文件夹。**在文件夹模式下，PDF 也可以保存在源文件旁边。
- **整洁的 A4 排版：**等宽字体，自动换行和分页，UTF-8（会移除字节顺序标记），制表符转换为四个空格，过长的单词会被拆分。
- **进度**以百分比显示，并显示已用时间和预计剩余时间——在应用内和通知中均可查看。
- **后台运行：**离开应用后转换仍会继续（带取消按钮的前台服务，遵守 Android 对此类服务每天 6 小时的限制）。
- **11 种语言：**英语、德语、中文（普通话）、印地语、西班牙语、法语、阿拉伯语（从右到左）、孟加拉语、葡萄牙语、俄语和乌尔都语。首次启动时应用以英语打开并询问您的语言；之后可以在设置中更改。
- 用于清除所有输入的**重置**按钮和**退出**按钮。
- **调试日志**为 `.txt` 文件，可在应用中查看、分享、保存或删除（详见下文）。

## 使用方法

1. 选择**单个文件**或**整个文件夹**。
2. 点按**选择文本文件**或**选择文件夹**。
3. 点按**选择输出文件夹**（在文件夹模式下可以跳过此步，PDF 将保存在源文件夹中）。
4. 点按**转换为 PDF**。每个 `example.txt` 都会变成 `example.pdf`。同名的现有 PDF 会被替换。

## 隐私

- 无联网权限，无统计分析，无广告，无需账户。
- 文件通过 Android 的文件选择器（Storage Access Framework）打开；应用不会请求访问您的全部存储空间。
- 调试日志保存在应用的私有存储中。只有您自己分享或保存时，它才会离开设备。

## 调试日志

日志有助于查找错误。安装后的前 24 小时内会自动记录，之后仅在每次启动应用后的第一分钟内记录。在**设置 → 调试日志**中，您可以

- 设置每次启动后的记录分钟数，或选择永久记录，
- 立即开启记录（直到关闭应用），
- 打开日志并分享、保存或删除。

## 权限

| 权限 | 用途 |
|---|---|
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC` | 应用在后台时继续转换 |
| `POST_NOTIFICATIONS` | 在通知中显示进度和取消按钮（可选） |
| `WAKE_LOCK` | 转换期间保持处理器唤醒 |

## 校验下载

发布页面上的 `SHA256SUMS.txt` 文件包含 APK 的 SHA-256 校验和。APK 使用以下证书签名（SHA-256 指纹）：

```
7E:FE:CB:01:BB:B2:BC:27:68:59:31:BE:C6:EA:A0:91:E6:DF:EF:32:6C:14:F3:DF:1E:AE:B5:AA:81:4D:15:DA
```

## 从源代码构建

1. 在 Android Studio 中打开该文件夹（**File → Open**）。Gradle 会自动同步（wrapper 8.11.1、Android Gradle Plugin 8.7.3、Kotlin 2.0.21、JDK 17）。
2. 选择构建变体 `githubDebug` 并点击 **Run ▶**，或在终端中运行：
   ```
   ./gradlew assembleGithubDebug
   ```
3. 如需签名的发布版本，请在项目文件夹中创建 `github-signing.properties` 文件（Git 会忽略它），填写 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`，然后运行 `./gradlew assembleGithubRelease`。

技术细节：Kotlin、Jetpack Compose、`android.graphics.pdf.PdfDocument`；`minSdk 26`、`targetSdk 35`。

## 许可证

Apache License 2.0——参见 [LICENSE](LICENSE)。

---

*本页面的翻译借助 AI 完成。*
