# LaTeX2Image

<p>
  <img src="docs/icon.png" alt="LaTeX2Image 图标" width="88" align="right" />
</p>

复制 LaTeX → 自动变成图片 → 直接转发。

**Windows 桌面端 + Android，Kotlin 编写，运行时完全离线**，不需要安装 LaTeX 发行版，也不需要联网。两端共享同一份 LaTeX 识别、归一化与自动配色逻辑。

[下载 Release](https://github.com/Euuuuuurus/Latex2Image/releases) · [问题反馈](https://github.com/Euuuuuurus/Latex2Image/issues)

## 能做什么

在网页、论文、聊天记录里看到 `$$\frac{-b \pm \sqrt{b^2-4ac}}{2a}$$`，复制到微信/QQ 往往只会显示一串源码。LaTeX2Image 会：

- **自动读取与渲染**：Windows 轮询剪贴板；Android 支持系统分享、快捷磁贴和切回应用自动读取。
- **自动适配深色模式**：Windows 跟随系统深浅色设置（也可手动切换）；Android 使用 Material 3 DayNight，并自动调整公式背景与对比色。
- **自动上色**：根据公式内容稳定生成三色渐变，深色模式下自动提亮；同一公式每次颜色一致。
- **自定义颜色与描边**：主色、渐变辅色、背景色、描边色、描边宽度均可调；描边可按背景明暗自动选择对比色。
- **直接转发**：复制图片后 `Ctrl+V`、把预览拖进微信/QQ/钉钉/Word，或通过系统分享面板转发。
- **统一视觉语言**：圆角卡片、品牌渐变、柔光空状态、胶囊切换、可视化色板与深色主题贯穿 Windows 与 Android。
- **轻量离线**：Windows fat-jar 约 3 MB、Android release APK 约 2.2 MB；不依赖完整 TeX 发行版。

| 浅色自动上色 | 深色自动上色 | 自定义颜色与描边 |
|---|---|---|
| ![浅色自动上色](docs/samples/auto-light.png) | ![深色自动上色](docs/samples/auto-dark.png) | ![自定义样式](docs/samples/custom-style.png) |

## 架构

```text
core/      纯 Kotlin：LaTeX 识别、清洗、自动调色板（两端共享同一份源码）
desktop/   Kotlin/JVM + Swing：剪贴板轮询、托盘、主题、alpha 蒙版渐变/描边、Java2D 渲染
android/   Kotlin + AndroidX：前台焦点抓取、快捷磁贴、系统分享、Canvas/Bitmap 渲染
```

渲染不是简单给文字上色：先由 JLaTeXMath 渲染透明 alpha 蒙版，再在像素级完成：

1. 圆形膨胀 + 外缘平滑生成描边；
2. 按公式哈希选择三色或自定义双色渐变；
3. 与背景、描边做正确的 alpha 合成，输出 PNG。

| 平台 | 库 | 说明 |
|---|---|---|
| Windows | `org.scilab.forge:jlatexmath:1.0.7` | 纯 Java2D，离线 |
| Android | `ru.noties:jlatexmath-android:0.2.0` | Canvas 移植版，不依赖 AWT |

> 没有采用 `huarangmeng/latex` 和 `clipboard-manager`：实测前者 `0.0.1` 的 POM 依赖坐标损坏（`latex:latex-base:unspecified` 在 Maven Central 返回 404）且 JVM target 为 21；后者在 Maven Central 上不存在。

## 下载即用

到 [Releases](https://github.com/Euuuuuurus/Latex2Image/releases) 下载对应产物：

| 文件 | 说明 |
|---|---|
| `LaTeX2Image-0.2.1-windows.zip` | Windows 免安装绿色版，解压后运行 `LaTeX2Image.exe` |
| `LaTeX2Image-0.2.1.msi` | Windows 安装包，带开始菜单与桌面快捷方式 |
| `LaTeX2Image-0.2.1-windows-all.jar` | 单文件可执行 jar，需要本机 JDK 17+ |
| `LaTeX2Image-0.2.1-android.apk` | 已签名 Android 安装包，支持 Android 7.0（API 24）及以上 |

程序运行时不访问网络；Windows 端依赖与字体全部打进产物，Android 端也不申请网络权限。

## Windows 使用

### 图形界面

```bash
java -jar desktop/build/libs/latex2image-0.2.1-all.jar
```

或运行打包后的 `LaTeX2Image.exe`。顶部两行工具栏提供：

- **主题**：`自动（跟随系统）` / `浅色` / `深色`。自动模式每 3 秒检查 Windows 应用主题，切换后界面、预览与自动配色即时更新。
- **背景**：`自动` / `透明` / `白色` / `深色` / `自定义`。自动模式浅色用白底、深色用深蓝黑底。
- **自动上色**：按公式哈希生成稳定三色渐变，默认开启；点击主色/辅色会自动切换为自定义颜色。
- **描边**：开关、1–8 px 宽度、自动对比色或自定义颜色。
- **颜色按钮**：主色、辅色、描边、背景色均可用系统颜色选择器自定义。

复制包含 LaTeX 的文本后，窗口会自动出现预览；点“复制图片”后到聊天窗口 `Ctrl+V`，或直接按住预览图拖进微信 / QQ / 钉钉 / Word。关闭窗口会收进托盘，右键托盘可开关监听、自动复制、自动弹窗、气泡和开机自启。

### 命令行模式（适合绑定全局快捷键）

```bash
# 默认渲染（兼容旧版：黑色、透明背景、无描边）
java -jar desktop/build/libs/latex2image-0.2.1-all.jar \
  --render "\int_0^\infty e^{-x^2}dx" --out gauss.png

# 自动上色 + 自动背景 + 3px 描边 + 深色主题配色
java -jar desktop/build/libs/latex2image-0.2.1-all.jar \
  --render "\frac{-b \pm \sqrt{b^2-4ac}}{2a}" \
  --auto-color --background auto --outline-width 3 --dark --out formula.png

# 自定义主色、辅色、背景与描边
java -jar desktop/build/libs/latex2image-0.2.1-all.jar \
  --render "E=mc^2" --color 2563EB --accent DB2777 \
  --background F8FAFC --outline 0F172A --outline-width 2 --out custom.png

# 读取当前剪贴板 -> 渲染 -> 把图片写回剪贴板，跑完即退
java -jar desktop/build/libs/latex2image-0.2.1-all.jar --clipboard

# 同时存文件；不传外观参数时仍是经典黑色透明 PNG
java -jar desktop/build/libs/latex2image-0.2.1-all.jar \
  --clipboard --out "$HOME/Pictures/formula.png"
```

常用参数：`--color RRGGBB`、`--accent RRGGBB`、`--auto-color`、`--background auto|transparent|white|dark|RRGGBB`、`--outline RRGGBB`、`--outline-width N`、`--no-outline`、`--dark` / `--light`、`--inline`、`--scale N`。识别不到公式时 `--clipboard` 返回退出码 `3`；渲染失败返回 `1`。

## Android 使用

在 Releases 下载 APK 安装后，有三种入口，按推荐顺序：

1. **系统分享（最稳）**：在浏览器、笔记或聊天软件里选中/分享文本 → 分享到「LaTeX → 图片」→ 应用渲染后直接弹出图片分享面板。
2. **下拉快捷磁贴**：复制公式后点磁贴，应用会先回到前台拿到焦点，再读取剪贴板、渲染并直接打开图片转发面板。
3. **切回应用自动读取**：从其他 App 复制公式再切回来，会自动读取剪贴板并显示预览；也可以点「读剪贴板」或手动输入。

“渲染样式”卡片提供：自动上色、描边开关与 1–8 级宽度、主色/辅色/描边色选择、背景模式（自动/透明/白色/深色/自定义）和自定义背景色。Android 的 DayNight 主题会随系统切换，自动背景、自动对比描边与渐变配色会一起适配；旋转屏幕或切换深浅色后当前输入不会丢失。

### 为什么 Android 不能像 Windows 一样后台自动监听？

**Android 10+ 只允许持有输入焦点的应用读取剪贴板**。纯后台服务读到的是空值或旧值，无障碍服务也没有可靠的剪贴板变更事件；这是系统级限制，无法绕过。因此 Android 端不会申请后台监听权限，也不会常驻前台服务，而是把交互压缩成上面三条可靠路径。

Android 10+ 保存到相册使用 MediaStore，无需存储权限；Android 7–9 首次保存时会申请 `WRITE_EXTERNAL_STORAGE`。应用不申请网络、通知或无障碍权限。

## 识别规则

`core` 的判定刻意保守：**宁可漏检，不可误检**，避免把普通文字变成图片。

支持的定界符：`$…$`、`$$…$$`、`\(…\)`、`\[…\]`，以及 `\begin{equation}…\end{equation}`、`align`、`gather`、`multline` 等排版外壳（渲染前剥掉）。也支持没有定界符的裸公式：整段以 `\frac`、`\sqrt`、`\alpha`、`\sum` 等白名单命令开头，花括号平衡，并具有上下标/关系式/参数结构。

自动清洗：零宽字符、NBSP、智能引号、全角括号/等号、`\\frac` 多转义、尾部多余逗号分号。`pmatrix`、`bmatrix`、`cases`、`array` 等环境名不会被剥离。

不会误判的例子（单元测试覆盖）：`价格 $5 和 $6 不同`、`$$3.14$$`、跨行 `$…$`、普通英文/中文句子与代码。

## 从源码构建

需要 JDK 17+ 与 Git Bash（Windows 上直接运行 `bash scripts/...`）。首次构建会下载 Gradle 与 Maven 依赖，之后可离线构建。

### Windows 桌面端

```bash
bash scripts/build-desktop.sh          # :core:test + fat-jar
bash scripts/package-windows.sh        # 绿色目录版（jlink 裁剪运行时）
bash scripts/package-windows.sh --msi  # MSI（首次自动下载 WiX 3.14）
```

产物：

- `desktop/build/libs/latex2image-0.2.1-all.jar`
- `desktop/build/dist/LaTeX2Image/`
- `desktop/build/dist/msi/LaTeX2Image-0.2.1.msi`

### Android

```bash
bash scripts/setup-android-sdk.sh   # 可选：腾讯云镜像下载 platform-35 / build-tools 34 / platform-tools
bash scripts/build-android.sh debug
bash scripts/build-android.sh release
```

产物在 `android/app/build/outputs/apk/{debug,release}/`。release 未配置签名时产出 unsigned APK；配置签名：

```bash
cd android
keytool -genkeypair -v -storetype PKCS12 -keystore latex2image.jks \
  -alias latex2image -keyalg RSA -keysize 2048 -validity 10000
cp keystore.properties.example keystore.properties
# 编辑 keystore.properties（storeFile=latex2image.jks）并填入密码
cd ..
bash scripts/build-android.sh release
```

`android/keystore.properties` 与 `*.jks` 已被 `.gitignore` 排除，不会误提交。

### 镜像源

- Gradle Wrapper 使用腾讯云镜像并锁定官方 SHA-256：`gradle/wrapper/gradle-wrapper.properties`
- 桌面端与 Android Maven 仓库优先使用阿里云、腾讯云镜像，官方仓库兜底
- Android SDK 下载脚本使用腾讯云镜像：`scripts/setup-android-sdk.sh`

镜像只影响构建期下载，不影响程序离线运行。

### 测试

```bash
bash scripts/build-desktop.sh
./gradlew --no-daemon :core:test :desktop:test --rerun-tasks
```

`core` 当前有 17 个单元测试，覆盖定界符、多公式、裸命令、矩阵、价格误判、跨行美元符、零宽字符、双反斜杠修复，以及自动调色板的稳定性与深浅色适配；`desktop` 有 3 个测试，覆盖渐变上色、描边尺寸、透明抗锯齿边缘，以及自定义 UI 组件在浅色/深色主题下的离屏绘制。Android 通过 `srcDir("../../core/src/main/kotlin")` 直接编译同一份 `core` 源码，不是复制副本。

## 已知说明

- Android 的真机分享面板兼容性取决于目标 App 是否接受 `content://` 图片 URI；主流聊天/笔记应用均支持，若某个 App 不支持请改用“存到相册”后发送。
- 公式渲染基于 JLaTeXMath，覆盖常用数学公式与矩阵环境；不执行 TeX 宏包或 `\documentclass`，也不是完整 LaTeX 编译器。
- Windows 剪贴板监听使用 300ms 轮询而非 Win32 事件钩子，以换取零原生依赖和更小的安装包。

## 许可

Apache-2.0，见 [LICENSE](LICENSE)。依赖库遵循各自上游许可。
