🌐 [Tiếng Việt](how_to_install.vi.md) | [English (US)](how_to_install.md) | **简体中文**

# 🛠️ 安装与构建指南

## 便携式构建与应用更新

`debug` 和 `release` 构建变体均使用相同的签名配置和应用 ID
（`com.witherboymcw.superbattery`）。当新 APK 具有相同的签名证书且
版本号（version code）有效（通常大于或等于已安装版本）时，Android 可以在
不丢失数据的情况下直接覆盖更新已安装的应用。

**每台构建电脑的初始设置：**

1. 安装 Android Studio、Android SDK（API 36）以及兼容的 JDK
   （Gradle wrapper 已配置为使用 Java 21）。
2. 私密备份用于签名待更新应用的**现有** keystore 文件。请勿在其他电脑上生成替代密钥。
3. 将该 keystore 复制到 `app/` 目录中，并将项目根目录下的 `signing.properties.example` 复制为
   `signing.properties`。填写现有密钥的文件名、store password、alias，以及（如果不同的话）key password。
   除非使用绝对路径，否则路径均相对于 `app/`；在所有操作系统上请统一使用正斜杠（`/`）。
   或者，也可以将 `KEYSTORE_FILE`、`KEYSTORE_PASSWORD`、`KEY_ALIAS` 以及可选的 `KEY_PASSWORD`
   设置为环境变量或 Gradle 属性。
4. 在 Android Studio 中打开项目，使其为此电脑配置 SDK。
   如果使用命令行（CLI）构建，请将 `ANDROID_HOME` 设置为本地 SDK 路径，并删除或修正
   从其他电脑复制过来的任何过时 `local.properties` 文件。

keystore 和 `signing.properties` 已被刻意排除在 Git 之外。
在全新克隆的代码库中私密复制一次即可；后续的 `git pull` 操作会保留它们。
完整文件夹复制会包含这些文件，从而使相同的签名身份随项目一起迁移。
请妥善备份这些文件，切勿将其或其密码提交到 Git。
如果缺少签名凭据，构建将会直接失败，而不会静默改用其他密钥或生成未签名的 release 包。

**选择签名身份：** 较旧的 debug 构建使用 Android Studio 特定于机器的调试密钥，
而较旧的 release 构建使用 `app/superbattery.jks`。
这是两个不同的签名身份。如需更新现有的 debug 安装包，请使用
原始的 debug keystore（alias 为 `androiddebugkey`，使用标准调试凭据）；
如需更新现有的 release 安装包，请使用原始的 release keystore 及其凭据。
请在今后的所有构建中统一选择一种签名身份。使用调试密钥签名的 APK
仅用于个人测试，不可用于公开发布。
如果不进行适当的签名密钥迁移，使用不同证书签名的已安装应用将无法通过此配置进行更新。

**构建命令：**

```sh
# macOS / Linux（如有需要，请恢复执行权限：chmod +x gradlew）
./gradlew :app:assembleDebug :app:assembleRelease :app:signingReport
```

```bat
:: Windows
gradlew.bat :app:assembleDebug :app:assembleRelease :app:signingReport
```

安装前请确认两个变体报告的 SHA-256 签名证书一致。保持应用 ID 不变，并避免降低版本号（version code）。
