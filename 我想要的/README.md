# 小安陪护 · Android 壳工程（TTS 出声版）

把 `index.html` 包成安卓 App，并让页面里的**语音播报真的能出声**。
纯原生 WebView + 系统 TextToSpeech，无第三方依赖、无网络权限、完全离线。

## 一、怎么打包（只能在这一步用电脑）

1. 装 [Android Studio](https://developer.android.com/studio)（自带 JDK、SDK、Gradle）。
2. `File → Open`，选 **`xiaoan-apk` 文件夹本身**，不要选 `app` 子目录。
3. 首次同步会下载 Gradle 8.7 + AGP 8.5.2（联网，约 3–5 分钟）。
4. 连手机（开发者选项 → USB 调试）点 ▶ Run，直接把 App 装到手机。
5. 或者 `Build → Build Bundle(s)/APK(s) → Build APK(s)`，
   产物：`app/build/outputs/apk/debug/app-debug.apk`，发微信/文件传输到手机安装。

命令行（装好 JDK 17 + Android SDK 时）：

```bash
cd xiaoan-apk
gradlew assembleDebug
```

> 工程里没有 `gradlew` 脚本和 wrapper jar，Android Studio 打开时用自带 Gradle 即可；
> 要命令行构建就先在任意 Gradle 环境执行一次 `gradle wrapper`。

## 一·补、不想装 Android Studio 的云端出包

仓库里带了 `.github/workflows/android.yml`：

1. 把整个工程推到 GitHub 仓库（public/private 都行）。
2. Actions 会自动跑 `assembleDebug`，约 2 分钟。
3. 在 Actions → 最近一次 run 的 Artifacts 里下载 `xiaoan-debug-apk`，解压就是 `app-debug.apk`。

这条路不占本机空间，也不再需要 JDK/SDK；代价是代码要进 GitHub。

## 二、TTS 是怎么接上的

Android WebView **不支持** `window.speechSynthesis`，直接跑页面的话语音按钮是哑的。
这里的做法是：

1. `MainActivity` 初始化系统 `TextToSpeech`，优先 `Locale.CHINA`，没有中文包则退回系统默认语言。
2. 页面加载完成后注入一段 JS shim，把 `window.speechSynthesis` 和
   `window.SpeechSynthesisUtterance` 替换成转发到 `AndroidTTS.speak(text)` 的假实现。
3. 页面原有的 `speak()` 函数（`speechSynthesis.cancel()` → `new SpeechSynthesisUtterance()` → `speak()`）
   **一个字都不用改**，调用会落到原生 TTS 上。
4. TTS 引擎还没初始化完就点击的情况，会把最后一句缓存起来，就绪后补读。
5. 页面 `onPause` 时停读，`onDestroy` 时关闭引擎。

可调参数在 `MainActivity` 里：`setSpeechRate(0.95f)`、`setPitch(1.05f)`，语速慢
一点对老人更友好，想更快改回 1.0f。

## 三、手机上没声音怎么排查

| 现象 | 原因 / 处理 |
|---|---|
| 完全没声音，其它 App 正常 | 手机没装中文 TTS 引擎。设置 → 无障碍/语音 → 文字转语音，装「Google 文字转语音」或厂商引擎 |
| 有声音但读的是英文腔 | 引擎无中文包，代码退回了系统默认语言 |
| 第一次点没声，第二次正常 | 引擎初始化约 1 秒，属正常；已做补读但可能漏掉极短一句 |
| 全部网页按钮都没反应 | 装在 `assets` 里的 `index.html` 被替换成了带语法错误的版本 |

## 四、换页面 / 改包名

- 换页面：只改 `app/src/main/assets/index.html`，Java 不用动。
- 改包名，三处一起改：`app/build.gradle.kts` 的 `namespace` 与 `applicationId`、
  `MainActivity.java` 的 `package`、以及 `app/src/main/java/com/xiaoan/care/` 目录名。

## 五、工程结构

```
xiaoan-apk/
├─ settings.gradle.kts            仓库与模块
├─ build.gradle.kts               AGP 8.5.2
├─ gradle.properties
├─ gradle/wrapper/gradle-wrapper.properties
├─ app/
│  ├─ build.gradle.kts            compileSdk 34 · minSdk 24 · Java 17 · 零三方依赖
│  └─ src/main/
│     ├─ AndroidManifest.xml      TTS 服务可见性声明，无任何运行时权限
│     ├─ assets/index.html        ← 你的页面（73 KB 单文件）
│     ├─ java/com/xiaoan/care/MainActivity.java   WebView + TTS 桥
│     └─ res/                     主题、应用名「小安陪护」、5 档机器人图标
```

## 六、这个壳子还做了什么

- 状态栏/导航栏染色 `#F7F4EE`，浅色图标
- 返回键优先回网页历史，没历史才退出
- 关缩放、`textZoom=100`，系统字体放大不会撑坏布局
- 旋转屏幕不重建 Activity，滚动位置不丢
- 竖屏手机版，横屏/平板过 980px 自动切电脑版两栏
- 无 INTERNET 权限，页面完全离线

## 七、图标

`res/mipmap-*/ic_launcher.png` 是脚本画的占位机器人，想换直接覆盖同名文件
（48 / 72 / 96 / 144 / 192 px 五档）。
