# LaTeX2Image

<p>
  <img src="docs/icon.png" alt="LaTeX2Image 图标" width="88" align="right" />
</p>

复制 LaTeX → 自动变成图片 → 直接转发。

**Windows 桌面端 + Android，Kotlin 编写，运行时完全离线**，不需要安装 LaTeX 发行版，也不需要联网。两端共享同一份 LaTeX 识别与归一化逻辑。

[下载 Release](https://github.com/Euuuuuurus/Latex2Image/releases) · [问题反馈](https://github.com/Euuuuuurus/Latex2Image/issues)

## 能做什么

在网页、论文、聊天记录里看到 `$$\frac{-b \pm \sqrt{b^2-4ac}}{2a}$$`，复制到微信/QQ 往往只会显示一串源码。LaTeX2Image 会：

- Windows：轮询剪贴板，识别 LaTeX 后自动渲染为透明/白底/深色背景 PNG；可直接 `Ctrl+V` 粘贴图片、把预览**拖进**聊天窗口、保存文件，或开启托盘常驻与开机自启。
- Android：从其他 App 分享文本后直接渲染并弹出图片转发面板；下拉快捷磁贴一键抓取剪贴板并转发；切回应用时自动读取剪贴板并显示预览。
- 命令行：`--clipboard` 读当前剪贴板并在原地替换成图片，可绑定全局快捷键，跑完即退。

## 架构

```text
core/      纯 Kotlin：剪贴板文本 → LaTeX 识别、清洗、定界符处理（两端共用同一份源码）
desktop/   Kotlin/JVM + Swing：剪贴板轮询、托盘常驻、Java2D 渲染、拖拽/复制/导出
android/   Kotlin + AndroidX：前台焦点抓取、快捷磁贴、系统分享入口、Canvas 渲染
```

渲染引擎：

| 平台 | 库 | 说明 |
|---|---|---|
| Windows | `org.scilab.forge:jlatexmath:1.0.7` | 纯 Java2D，离线；fat-jar 约 3 MB |
| Android | `ru.noties:jlatexmath-android:0.2.0` | Canvas 移植版，不依赖 AWT；release APK 约 2.1 MB |

> 没有采用 `huarangmeng/latex` 和 `clipboard-manager`：实测前者 `0.0.1` 的 POM 依赖坐标损坏（`latex:latex-base:unspecified` 在 Maven Central 返回 404）且 JVM target 为 21；后者在 Maven Central 上不存在。

## 下载即用

到 [Releases](https://github.com/Euuuuuurus/Latex2Image/releases) 下载对应产物：

| 文件 | 说明 |
|---|---|
| `LaTeX2Image-0.1.0-windows.zip` | Windows 免安装绿色版，解压后运行 `LaTeX2Image.exe` |
| `LaTeX2Image-0.1.0.msi` | Windows 安装包，带开始菜单与桌面快捷方式 |
| `LaTeX2Image-0.1.0-windows-all.jar` | 单文件可执行 jar，需要本机 JDK 17+ |
| `LaTeX2Image-0.1.0-android.apk` | Android 安装包，支持 Android 7.0（API 24）及以上 |

程序运行时不访问网络；Windows 端依赖与字体全部打进产物，Android 端也不申请网络权限。

## Windows 使用

### 图形界面

```bash
java -jar desktop/build/libs/latex2image-0.1.0-all.jar
```

或运行打包后的 `LaTeX2Image.exe`。默认行为：

1. 复制包含 LaTeX 的文本（支持下面“识别规则”中的格式）。
2. 300ms 内识别并渲染，窗口出现预览。
3. 点“复制图片”后到聊天窗口 `Ctrl+V`；或直接按住预览图拖进微信 / QQ / 钉钉 / Word。
4. 右键托盘图标可开关监听、自动复制图片、自动弹出窗口、气泡提示和开机自启；关闭窗口会收进托盘。

### 命令行模式（适合绑定全局快捷键）

```bash
# 渲染给定公式到 PNG
java -jar desktop/build/libs/latex2image-0.1.0-all.jar \
  --render "\int_0^\infty e^{-x^2}dx" --out gauss.png

# 读取当前剪贴板 -> 渲染 -> 把图片写回剪贴板，跑完即退
java -jar desktop/build/libs/latex2image-0.1.0-all.jar --clipboard

# 同时存一份文件
java -jar desktop/build/libs/latex2image-0.1.0-all.jar \
  --clipboard --out "$HOME/Pictures/formula.png"

# 只进托盘，不显示窗口（适合开机自启）
java -jar desktop/build/libs/latex2image-0.1.0-all.jar --minimized
```

识别不到公式时 `--clipboard` 返回退出码 `3`；渲染失败返回 `1`。

## Android 使用

在 Releases 下载 APK 安装后，有三种入口，按推荐顺序排列：

1. **系统分享（最稳）**：在浏览器、笔记或聊天软件里选中/分享文本 → 分享到「LaTeX → 图片」→ 应用渲染后直接弹出图片分享面板，选择聊天软件即可转发。
2. **下拉快捷磁贴**：把「LaTeX 图片」加入快捷设置。复制公式后点磁贴，应用会先回到前台拿到焦点，再读取剪贴板、渲染并直接打开图片转发面板。
3. **切回应用自动读取**：应用已打开时，从其他 App 复制公式再切回来，会自动读取剪贴板并显示预览；也可以点「读剪贴板」或手动输入。

预览卡片支持“分享图片”“复制图片”“存到相册”。

### 为什么 Android 不能像 Windows 一样后台自动监听？

**Android 10+ 只允许持有输入焦点的应用读取剪贴板**。纯后台服务读到的是空值或旧值，无障碍服务也没有可靠的剪贴板变更事件；这是系统级限制，无法绕过。因此 Android 端不会申请后台监听权限，也不会常驻前台服务，而是把交互压缩成上面三条可靠路径——尤其是“分享文本 → 直接转发图片”和“快捷磁贴 → 唤起后抓取并转发”。

Android 10+ 保存到相册使用 MediaStore，无需存储权限；Android 7–9 首次保存时会申请 `WRITE_EXTERNAL_STORAGE`。应用不申请网络、通知或无障碍权限。

## 识别规则

`core` 的判定刻意保守：**宁可漏检，不可误检**，避免把普通文字变成图片。

支持的定界符：

- `$…$`、`$$…$$`
- `\(…\)`、`\[…\]`
- `\begin{equation}…\end{equation}`、`align`、`gather`、`multline` 等排版外壳（渲染前剥掉）

也支持没有定界符的裸公式：整段以 `\frac`、`\sqrt`、`\alpha`、`\sum` 等白名单命令开头，花括号平衡，并具有上下标/关系式/参数结构。一条文本里夹多个 `$…$` 会全部提取。

自动清洗的噪声：零宽字符、NBSP、智能引号、全角括号/等号、`\\frac` 这种被富文本多转义一层的反斜杠、尾部多余逗号分号。

不会误判的例子（均有单元测试）：

- `价格 $5 和 $6 不同`（`$` 后紧跟数字）
- `$$3.14$$`（纯数字）
- 跨行的 `$…$`
- 普通英文/中文句子与代码

`pmatrix`、`bmatrix`、`cases`、`array` 等环境名不会被剥离，因为矩阵/分段函数的外框由它们决定。

## 从源码构建

需要 JDK 17+ 与 Git Bash（Windows 上直接运行 `bash scripts/...`）。首次构建会下载 Gradle 与 Maven 依赖，之后可离线构建。

### Windows 桌面端

```bash
bash scripts/build-desktop.sh       # :core:test + fat-jar
bash scripts/package-windows.sh     # 绿色目录版（jlink 裁剪运行时）
bash scripts/package-windows.sh --msi   # MSI（首次会自动下载 WiX 3.14）
```

产物：

- `desktop/build/libs/latex2image-0.1.0-all.jar`
- `desktop/build/dist/LaTeX2Image/`
- `desktop/build/dist/msi/LaTeX2Image-0.1.0.msi`

### Android

```bash
bash scripts/setup-android-sdk.sh   # 可选：从腾讯镜像下载 platform-35 / build-tools 34 / platform-tools
bash scripts/build-android.sh debug
bash scripts/build-android.sh release
```

产物在 `android/app/build/outputs/apk/{debug,release}/`。release 未配置签名时产出 unsigned APK；配置签名的方法：

```bash
cd android
keytool -genkeypair -v -storetype PKCS12 -keystore latex2image.jks \
  -alias latex2image -keyalg RSA -keysize 2048 -validity 10000
cp keystore.properties.example keystore.properties
# 编辑 keystore.properties，填入 storePassword / keyPassword（storeFile=latex2image.jks）
cd ..
bash scripts/build-android.sh release
```

`android/keystore.properties` 与 `*.jks` 已被 `.gitignore` 排除，不会误提交。

### 镜像源

- Gradle Wrapper 使用腾讯云镜像，并锁定官方 SHA-256 校验：`gradle/wrapper/gradle-wrapper.properties`
- Android 与桌面端 Maven 仓库优先使用阿里云、腾讯云镜像，官方仓库兜底：根目录与 `android/` 的 `settings.gradle.kts`
- Android SDK 下载脚本使用腾讯云 Android SDK 镜像：`scripts/setup-android-sdk.sh`

镜像只影响构建期下载，不影响程序离线运行。

### 测试

```bash
bash scripts/build-desktop.sh
./gradlew --no-daemon :core:test --rerun-tasks
```

`core` 当前有 15 个识别/清洗单元测试，覆盖定界符、多公式、裸命令、矩阵、价格误判、跨行美元符、零宽字符与双反斜杠修复。

Android 通过 `android/app/build.gradle.kts` 的 `srcDir("../../core/src/main/kotlin")` 直接编译同一份 `core` 源码，不是复制副本。

## 已知说明

- Android 的真机分享面板兼容性取决于目标 App 是否接受 `content://` 图片 URI；主流聊天/笔记应用均支持，若某个 App 不支持请改用“存到相册”后发送。
- 公式渲染基于 JLaTeXMath，覆盖常用数学公式与矩阵环境；不执行 TeX 宏包或 `\documentclass`，也不是完整 LaTeX 编译器。
- Windows 剪贴板监听使用 300ms 轮询而非 Win32 事件钩子，以换取零原生依赖和更小的安装包。

## 许可

Apache-2.0，见 [LICENSE](LICENSE)。依赖库遵循各自上游许可。
