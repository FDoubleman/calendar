# 14 · APK 反编译产物（Windows 全量复跑）

> 目标：对 `中华万年历.apk` 做一次完整反编译，产出可直接阅读的 **Java 源码 / smali / 资源 / 明文清单**，
> 并保留 REA 的结构化证据，供后续模块分析复用。
>
> 结论：**成功**。REA（清单与签名）、jadx（Java + 资源）、apktool（smali + res）三条流水线均已跑通，
> 产物落盘于仓库根目录，总计约 **1.33 GB**。
>
> 对象 APK：`中华万年历.apk`，94,953,232 字节（90.6 MB），
> SHA-256 `c96fdf00409977ebf983c60db3a63cc50a5ef356a9fddcf26ba1dcb921fac4b7`
> —— 与 `docs/09` 记录的历史分析对象**同一份字节**（哈希一致），因此本轮产物与既有 01–13 号文档结论可比对。

---

## 1. 结论速览

| 项目 | 结果 |
|---|---|
| 包名 / 版本 | `cn.etouch.ecalendar` / 10.1.0（versionCode 100100） |
| SDK | minSdk 24，targetSdk 30，compileSdk 34 |
| 代码规模 | 9 个 dex，**34,932** 个类（jadx 计），79,542 个类条目（含 dex 内重复与 Kotlin 元数据） |
| 反编译成功率 | **99.9%**（498,724 个方法中 412 个失败，0.08%） |
| 加壳 | **无**。`cn.etouch.ecalendar.*` 包名完整保留，5,724 个源文件 |
| 签名 | v1 + v2 双方案，证书 `O=allove, OU=allove, CN=allove`，内容摘要自洽 |
| 清单组件 | 533 Activity + 9 Activity-Alias + 42 Service + 43 Receiver + 37 Provider，其中 **100 个导出** |
| 权限 | 75 项 `uses-permission`（去重 71 项；其中 30 项为厂商/渠道/推送自定义权限） |
| 原生库 | 36 个 `arm64-v8a` + 30 个 `armeabi-v7a`（广告/推送/风控 SDK 为主，非业务算法） |

---

## 2. 环境与工具链

| 组件 | 版本 / 来源 | 说明 |
|---|---|---|
| OS | Windows，14 核 / 31.5 GB RAM | 反编译全程单机完成 |
| JDK | OpenJDK **21.0.9**（Android Studio 自带 JBR） | `C:\Program Files\Android\Android Studio\jbr\bin\java.exe`，未额外安装 |
| jadx | **1.5.6**（GitHub release zip，72,646,741 字节） | 产出 Java 源码 + 资源；`lib/jadx-1.5.6-all.jar` |
| apktool | **2.11.1**（release jar，24,562,875 字节） | 产出 smali + 高保真 `res/` + 明文清单 |
| REA | **rea-agents 6.10.1**（MCP + CLI） | `inspect-android-package` / `inspect-apk-signature` |
| JADX provider | **jadx-headless-mcp 0.7.1**（42,619,858 字节） | SHA-256 `6e5eacf5…ff75`，与 REA 审计值一致；仓库 `tools/` 已存 |

> 说明：REA 的 Android 代码工具（`inspect_android_package` 等）由 jadx-headless-mcp 驱动，
> 需要进程启动时已注入 `REA_JADX_MCP_JAR`。当前 DSH 会话所连的 REA **MCP 服务未注入该变量**，
> 因此 Android 工具在 MCP 侧为 `provider_missing`；本轮改用 **REA CLI**（同一套工具实现）显式带环境变量执行，
> 证据格式与 MCP 完全一致。

---

## 3. 可复现命令

```powershell
# 0) 统一变量
$J   = "C:\Program Files\Android\Android Studio\jbr\bin\java.exe"
$APK = "D:\project\calendar\中华万年历.apk"

# 1) REA：清单 / 组件 / 权限 / 包体（结构化证据）
$env:JAVA_HOME        = "C:\Program Files\Android\Android Studio\jbr"
$env:REA_JADX_MCP_JAR = "D:\project\calendar\tools\jadx-headless-mcp-0.7.1-all.jar"
node D:\tools\nodejs\node_modules\rea-agents\scripts\rea.mjs inspect-android-package $APK --json `
  | Out-File -Encoding utf8 tools\rea_inspect-android-package_20261128.json
node ...\rea.mjs inspect-apk-signature $APK --json `
  | Out-File -Encoding utf8 tools\rea_apk_signature_20261128.json

# 2) jadx：Java 源码 + 资源（注意必须用 -cp 指定 CLI 主类，见 §6.1）
& $J -Xmx12g -cp tools\dist\jadx-1.5.6\lib\jadx-1.5.6-all.jar jadx.cli.JadxCLI `
  -d jadx_out -j 8 --comments-level debug $APK

# 3) apktool：smali + res + 明文清单
& $J -Xmx4g -jar tools\dist\apktool_2.11.1.jar d -f -o apktool_out $APK

# 4) 单类/单方法级追问（REA，按需）
node ...\rea.mjs inspect-android-class     $APK --class cn.etouch.ecalendar.nongliManager.CnNongLiManager --json
node ...\rea.mjs inspect-android-method    $APK --class cn.etouch.ecalendar.nongliManager.CnNongLiManager --method calGongliToNongli --json
node ...\rea.mjs trace-android-references  $APK --class cn.etouch.ecalendar.NongLiManager --json
```

实测耗时：jadx **1.43 min**，apktool **1.46 min**（均为 8 线程；此前记录的 macOS 12 分钟是 GUI/低并发环境，不可直接对标）。

---

## 4. 产物清单

| 路径 | 规模 | 内容 |
|---|---|---|
| `jadx_out/sources/` | 38,918 个 `.java` | 可读 Java 源码，包名/import/注解完整还原；`cn.etouch.ecalendar.*` 5,724 个文件 |
| `jadx_out/resources/` | 9,186 个文件 | 解码后的 `AndroidManifest.xml`、`res/`、`assets/`、`META-INF/`、`lib/` |
| `apktool_out/smali*/` | 79,541 个 `.smali`（9 个目录） | 逐指令 smali，与 9 个 dex 一一对应，可回编译 |
| `apktool_out/res/` | 8,443 个文件（含 2,490 个 `layout`） | 高保真资源解码：XML 反编译为可读形式，含 70 个限定符目录 |
| `apktool_out/AndroidManifest.xml` | 明文 | 完整组件/权限/`meta-data` 声明 |
| `apktool_out/apktool.yml` | 明文 | 回编译所需的 SDK/版本/压缩策略元数据 |
| `tools/rea_inspect-android-package_20261128.json` | 920,067 字节 | REA 包体证据（`ev_218f5760…ad95`） |
| `tools/rea_apk_signature_20261128.json` | 4,552 字节 | REA 签名证据（`ev_165ce23c…8da4`） |
| `tools/manifest_text.xml` | 256,269 字节 | REA 解码的完整清单文本（供脚本解析） |
| `tools/jadx_stdout.log` | 反编译日志 | 含 `finished with errors, count: 412` |
| `tools/apktool_decode.log` | 解码日志 | 含 9 个 dex 的 baksmali 进度 |

> 合计：jadx 524 MB + apktool 802 MB ≈ **1.33 GB**。`jadx_out/`、`apktool_out/`、`tools/dist/` 均已加入 `.gitignore`。

---

## 5. APK 画像（REA 证据，`observed` / `shipped-artifact`）

### 5.1 包体与签名

- 应用名 `中华万年历`，`cn.etouch.ecalendar`，10.1.0（100100），`installLocation=internalOnly`。
- 签名方案：**v1（JAR）+ v2**；无 v3 / v3.1 / source stamp。
- 证书：`O=allove, OU=allove, CN=allove`，序列号 `4ABE3D8A`，有效期 2009-09-26 → 2209-08-09，RSA。
- `self_consistent: true`（声明摘要与当前字节一致）；`signer_change_declared_by_rotation: false`。
- **注意**：REA 明确不校验签名本身，上述只是"APK 声明了什么"，不是可信性结论。

### 5.2 清单全量统计（从 `apktool_out/AndroidManifest.xml` 逐节点解析）

| 组件类型 | 声明数 | 导出数 |
|---|---|---|
| `activity` | 533 | 52 |
| `activity-alias` | 9 | 8 |
| `service` | 42 | 11 |
| `receiver` | 43 | 26 |
| `provider` | 37 | 3 |
| **合计** | **664** | **100** |

> REA 的组件清单在 **512 条**处达到容量上限并标记 `status: partial`（`normalized_result.components.limitations` 有明确说明）。
> 上表的 664 来自解码后的完整清单，是**全量**口径，二者不矛盾。

`<application>` 关键属性：

| 属性 | 值 | 影响 |
|---|---|---|
| `android:name` | `cn.etouch.ecalendar.common.ApplicationManager` | 全局入口，反编译后 2,197 行 |
| `usesCleartextTraffic` | `true` | 允许 HTTP 明文 |
| `networkSecurityConfig` | `@xml/network_security_config` | 有自定义证书/域名策略 |
| `largeHeap` | `true` | 大内存模式 |
| `allowBackup` | `false` | 禁用备份 |
| `extractNativeLibs` | `true` | so 释放到磁盘 |
| `requestLegacyExternalStorage` | `true` | 沿用旧存储模型 |

另有 64 条 `meta-data`，含 `UMENG_APPKEY`、`PUSH_APPID`（个推）、`com.amap.api.v2.apikey`、
`APPID=99817749`（天气接口的硬编码 key，见 `docs/04`）等第三方凭据。

### 5.3 权限（75 项，去重 71）

业务相关：`INTERNET`、`READ/WRITE_CALENDAR`、`READ_PHONE_STATE`、`ACCESS_FINE/COARSE_LOCATION`、
`CAMERA`、`RECORD_AUDIO`、`SYSTEM_ALERT_WINDOW`、`REQUEST_INSTALL_PACKAGES`、`WRITE_EXTERNAL_STORAGE`、
`SET_WALLPAPER`（桌面小组件）、`KILL_BACKGROUND_PROCESSES`、`GET_TASKS`、`RECEIVE_USER_PRESENT`。

其余 30 项非 `android.permission` 前缀，是各渠道/厂商自定义权限：桌面角标与快捷方式
（`com.android.launcher.*`、`com.bbk.launcher2.*`、`com.oppo.launcher.*`、`com.vivo.notification.permission.BADGE_ICON`、
`com.huawei.android.launcher.permission.CHANGE_BADGE`）、推送（个推 `getui.permission.*`、小米 `MIPUSH_RECEIVE`、
OPPO/HeYTap `MCS`、魅族 `com.meizu.flyme.permission.PUSH`、荣耀 `com.hihonor.push.*`）、
广告与标识（穿山甲 `TT_PANGOLIN`、`com.google.android.gms.permission.AD_ID`、`com.asus.msa.SupplementaryDID.ACCESS`）
以及应用自身的 7 项 `cn.etouch.ecalendar.*` 权限（多为 `signature` 保护级）。

### 5.4 原生库与资源

- `lib/arm64-v8a` 36 个、`lib/armeabi-v7a` 30 个，合计 37.9 MB。体积最大的是 `libaudioeffect.so`（11.9 MB，AI 变声/音效），
  其余为 `libcrashsdk`、`libumeng-spy`、`libpanglearmor`（穿山甲加固）、`libzxprotect`、`libspeechengine` 等 SDK 库；
  `libEcalendarLib.so` 仅 10 KB —— 印证 `docs/README` 的结论：**核心历法算法不在 native 层**。
- `assets/` 268 个文件（20.3 MB），含 `etouch_ecalendar.zip`（黄历 SQLite 库）、`festivals.txt`、`holidays.json`、
  多套字体（Avenir / etouch / iconfont）、SVGA/Lottie 动画、淘宝广告 SDK 的 `bdxadsdk.jar`。
- `res/` 8,443 个文件：2,490 个 `layout`（与 `docs/README` 的 2,490 一致）、3,636 PNG、347 WebP、4,459 XML。

---

## 6. 反编译质量与已知问题

### 6.1 关键坑：`java -jar jadx-all.jar` 启动的是 GUI

`tools/dist/jadx-1.5.6/lib/jadx-1.5.6-all.jar` 的 `Main-Class` 是 **`jadx.gui.JadxGUI`**，不是 CLI。
首次直接 `-jar` 运行时，进程会打开图形界面并**静默挂起**（线程栈可见 `jadx.gui.jobs.ProgressUpdater`，
`AWT-EventQueue-0`、`DestroyJavaVM`），既不产出目录也不报错，容易误判为"反编译失败"。

**正确入口**：`java -cp <all.jar> jadx.cli.JadxCLI ...`（本轮已按此执行）。

### 6.2 412 个方法未能反编译（0.08%）

`INFO - finished with errors, count: 412`，集中在 Kotlin 协程状态机、内联/合成桥方法。
另外存在 `Code duplicated` 折叠，对 `calGongliToNongli` 的 `else` 分支有影响
（`docs/06` §2.2 已记录该风险，需要时以 smali 为准交叉核对）。

### 6.3 反编译产物不能直接当"源码"读的地方

- 混淆：第三方 SDK 被压成 `a`/`a0`/`b1`/`ms` 等单字母包（`com.*` 下 22,158 个文件多为依赖库）；
  业务包 `cn.etouch.ecalendar.*` 未混淆。
- jadx 的 `--comments-level debug` 会在每个方法前插入字节码偏移注释，便于对照 smali，但会让文件变长。
- Kotlin 属性/委托经反编译后常表现为 `getXxx()/setXxx()` 与 `$Values` 内部类，不是原始写法。

### 6.4 工具链层面的限制

- REA 组件清单有 512 条上限（见 §5.2）；需要完整清单时以 `apktool_out/AndroidManifest.xml` 为准。
- REA 签名工具**不做密码学校验**，`self_consistent` 只表示"摘要与字节一致"。
- apktool 反编译的 `AndroidManifest.xml` 由 `apktool.yml` 记录 `usesFramework: 1`，回编译需同一 framework。
- **编码**：产物一律是 UTF-8。在 Windows PowerShell 5.1 里用 `Get-Content`/`Select-String` 直接看中文会是乱码
  （"正月" → "姝ｆ湀"），那只是控制台按 GBK 解码，文件本身没问题；请用 `[IO.File]::ReadAllLines($p, [Text.UTF8Encoding]::new($false))`
  或编辑器打开。同理，中文 APK 文件名在 jadx/apktool 日志里也会显示为乱码，不影响产物路径。

---

## 7. 与既有文档的一致性

| 既有结论（`docs/09`、`docs/README`） | 本轮复核 |
|---|---|
| APK SHA-256 `c96fdf00…4b7` | **一致**（同一份 APK） |
| 包名 `cn.etouch.ecalendar`、10.1.0（100100） | **一致** |
| minSdk 24 / targetSdk 30 | **一致** |
| 9 个 dex / 34,932 个类 | **一致**（jadx 计 34,932；REA 报 38,993 为含内部/合成类的原始条目数） |
| 2,490 个 layout | **一致** |
| 412 个方法反编译失败 | **一致**（本轮日志同值） |
| 核心算法不在 native 层 | **一致**（`libEcalendarLib.so` 仅 10 KB） |

---

## 8. 下一步

1. **按需深挖**：用 REA 的 `inspect-android-class` / `inspect-android-method` 对 `nongliManager`、
   `tools.ugc.work`、`module.*` 做方法级提问，避免在大目录里盲目 grep。
2. **smali 兜底**：jadx 失败的 412 个方法，到 `apktool_out/smali*/` 对应类中直接读指令。
3. **回编译验证**：如后续需要改动，用 `apktool b apktool_out`（需 JDK + 同版本 framework）产出可安装包，
   注意签名会变化、`v2` 摘要需重签。
4. **复用而非重跑**：本轮产物与 APK 哈希绑定；若 APK 更新，先比对哈希，再决定是否重跑（全流程约 5 分钟）。

> 证据引用：包体 `ev_218f576020266aa7b23f4ee6ce94d1f42ea975487baf9a72aa648b580fdaad95`，
> 签名 `ev_165ce23ce7284babc218e5c4acd6dcfcbe51a2afbf897b4f6286198304d98da4`（REA 6.10.1，`confidence: observed`）。
