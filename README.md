## Quleme（去了么）

帮助机长/DJ 起飞/搓碟的健康记录 Android App。  
当前源码版本为 [`1.0.9`](VERSION)。

## 功能特点

- 隐私安全：数据默认本地存储，支持应用锁（生物识别/系统认证）。
- 快捷记录：一键记录每日状态，支持撤销与补录。
- 数据统计：提供周视图与月度热力图，直观展示频率趋势。
- 健康建议：根据年龄和频率提供个性化健康提醒。
- 双主题入口：支持 Boy/Girl 两套文案与启动入口切换。
- 数据备份：支持本地 JSON 导入、导出及 WebDAV 手动上传、恢复。

## 备份与换机

- 在设置里导出本地备份。备份包含记录，不含应用设置和 WebDAV 凭据。JSON 文件本身未加密，请妥善保管。
- 使用 WebDAV 时，先在服务器准备好目录，再填写地址和目录、保存配置并测试连接。每次上传都写入同一个 `quleme-backup-latest.json`，需要保留多份时请另存副本。
- **从本地或 WebDAV 恢复都会替换设备上的全部记录。** 换机前先备份旧设备。新设备若已有记录，请先单独导出，再执行恢复。

## 技术栈

- 语言：Kotlin（JDK 17）
- UI：Jetpack Compose + Material 3
- 架构：MVVM + Repository + Hilt（依赖注入）
- 本地存储：Room
- 导航：Navigation Compose
- 序列化：Gson

## 项目信息

- Gradle 插件：AGP `9.2.0`
- Kotlin：`2.3.21`
- compileSdk：`36.1`，targetSdk：`36`
- minSdk：`26`
- 应用包名：`com.quleme`
- 模块：单模块 `:app`

## 项目结构

```text
quleme
├─ app
│  └─ src/main/java/com/luleme
│     ├─ data            # 数据层：Room / WebDAV / Repository 实现
│     ├─ domain          # 领域层：模型与仓库接口
│     ├─ di              # Hilt 依赖注入模块
│     └─ ui              # Compose UI、导航、页面与主题
├─ gradle/libs.versions.toml
└─ VERSION               # 应用版本号来源
```

## 本地运行

### 1) 环境要求

- Android Studio（建议最新稳定版）
- JDK 17
- Android SDK Platform 36.1（`android-36.1`）
- Gradle 9.4.1（与 [CI](.github/workflows/build-release.yml) 一致），将 `gradle` 加入 `PATH`

### 2) 构建 Debug 包

仓库未包含 Gradle Wrapper。在项目根目录执行以下命令，Windows 也使用同一组命令。

```sh
gradle :app:assembleDebug
gradle :app:lintDebug
```

生成的 APK 在 `app/build/outputs/apk/debug/`。

### 3) 安装到设备（可选）

```bash
gradle :app:installDebug
```

## 发布签名（Release）

项目支持通过环境变量注入签名信息：

- `SIGNING_KEY_STORE_PATH`
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

本地构建时，密钥库路径和存储密码均非空才会绑定签名配置。发布工作流另行检查 `SIGNING_KEY_BASE64`、`KEY_STORE_PASSWORD`、`KEY_ALIAS` 和 `KEY_PASSWORD` 四项 GitHub Secrets，缺少任意一项都会中止发布。

## 预览图

<div style="display:inline-block">
<img src=".github/demo/1.jpg" alt="demo1" width="200">
<img src=".github/demo/2.jpg" alt="demo2" width="200">
<img src=".github/demo/3.jpg" alt="demo3" width="200">
</div>

## License

本项目采用 [LICENSE](./LICENSE) 中声明的许可协议。