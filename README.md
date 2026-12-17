# 赊账本（credit-book）· 安卓 · 2.0 离线语音版

给小生意人用的熟客赊账本：**说一句就记上；只存在这台手机里，不联网、不花一分钱。**
2.0 起，**语音识别和朗读都换成打进包里的离线模型**（sherpa-onnx + onnxruntime），不再调用手机自带的语音识别弹窗、不再依赖系统的「中文朗读」设置——不同品牌、不同系统版本，表现一致。

## 下载

- **安装包**：[Releases · v2.0.0](https://github.com/dongweiq/credit-book/releases/tag/v2.0.0) → `credit-book-v2.0.0-offline-voice-debug.apk`（约 64 MB，arm64-v8a，Android 7.0+）
- **试听样例**：[sample-offline-voice.wav](https://github.com/dongweiq/credit-book/releases/download/v2.0.0/sample-offline-voice.wav)（应用内同一模型、同一段回读文案）
- **校验值**：Release 同页的 `*.sha256` 文件

## 现在能干什么

- **说一句记一笔**：点「记一笔」，应用内弹出自己的听写框，说「老张拿两条烟四十五块」→ 边说边出字 → 停 1.2 秒自动结束（或点「说完了」）→ 自动填好 谁 / 赊账 / 45 / 两条烟 → 改一改 → 「记上」→ 应用自己用离线女声念：「老张，赊了四十五块，两条烟，现在一共欠三百四十五块。」
- **首页总账**：大字显示「外面还欠着 ¥1,240」，欠得最多的排最前；点「念一遍总账」用离线女声报出（「现在有三个人欠你钱，一共一千二百四十块。老张欠三百四十五块。」）。
- **客户页**：一笔笔流水（赊 + / 还 −）、长按删掉记错的一条；「记赊账 · 说一句」「记还款 · 说一句」——**名字和赊/还已经由按钮定好，说的时候只要说「两条烟 四十五块」或「二百块」**；「念一遍」念催账话术；「发微信」发带阿拉伯数字的文字版话术。
- **手打也能用**：听错了，在「谁 / 多少钱 / 买什么」里直接改；识别文字本身也能改。没有麦克风权限、麦克风被占用，都自动退回打字，界面不会崩。
- **离线**：不开网络权限（没有 INTERNET），只申请 `RECORD_AUDIO`（麦克风）。每次朗读、每次识别都是本机计算，边际成本 0。

## 语音是怎么做的（2.0 的变化）

| 原来（1.0，已删除） | 现在（2.0） |
|---|---|
| `RecognizerIntent`：调系统语音识别，各品牌弹窗/离线能力/准确度都不一样 | `voice/Asr.java`：AudioRecord 16k 单声道 → sherpa-onnx 流式识别 → 边说边出字、停顿自动断句 |
| `android.speech.tts.TextToSpeech`：手机要装中文朗读引擎、要在设置里调 | `Speaker.java`：sherpa-onnx VITS（piper 超文，CC0）边生成边播到 AudioTrack，新句子打断旧句子 |

随包携带的东西（都在 `app/` 里，APK 约 64 MB，只含 arm64-v8a）：

| 组件 | 位置 | 大小 | 许可 |
|---|---|---|---|
| 识别模型：`sherpa-onnx-streaming-zipformer-small-ctc-zh-int8-2025-04-01` | `assets/asr/model.int8.onnx` + `tokens.txt` | 26 MB | Apache-2.0 |
| 朗读模型：`vits-piper-zh_CN-chaowen-medium-int8`（超文，22.05kHz） | `assets/tts/voice.onnx` + `lexicon.txt` + `tokens.txt` | 19 MB | CC0 |
| sherpa-onnx 1.13.8 接口 jar | `libs/sherpa-onnx-1.13.8.jar` | 0.24 MB | Apache-2.0 |
| Kotlin 运行时（上面那个 jar 需要） | `libs/kotlin-stdlib-1.9.24.jar` | 1.7 MB | Apache-2.0 |
| sherpa-onnx + onnxruntime 原生库（arm64-v8a） | `jniLibs/arm64-v8a/*.so` | 31 MB | Apache-2.0 / MIT |

模型直接从 assets 读，不复制到手机存储、不首次下载。`Sherpa.java` 负责懒加载：进首页时后台先把朗读引擎热起来；识别引擎在第一次点「说一句」时才加载（弹窗里显示「正在准备语音…」）。

### 为「听不准」做的事

- **靠流程减少要听的内容**：客户页的「记赊账 / 记还款」把「谁」和「赊还是还」从语音里拿掉（名字锁定、类型锁定），语音只需要听金额和事由——实测两个候选模型最容易错的就是人名和「赊」。
- **回读/催账文案全用汉字数字**：朗读模型的词典里没有 0-9，所以 `core/Spoken.java` 把 45 写成「四十五」、1240 写成「一千二百四十」、12月5日 写成「十二月五日」。念「还账」不念「还了」（词典里「还账」标的是 huán，「还」单字标的是 hái）。
- **解析器容错**（`core/Parser.java`）：识别把「赊」听成同音字（纳/社/设/射/蛇/折/舌/奢）按「赊」处理；「还钱」听成「还前」也算还款；识别丢了开头的「三」时「百四十」按 140 算。
- **听不清不猜**：结果里没有金额就提示手填；没听清提示重说或打字。

## 故意没做的

- 不接大模型、不联网——「零成本」的前提。理解口语靠纯规则，不是生成式模型。
- 没有账号、没有云备份（`allowBackup=false`）：换手机数据不跟着走。
- 只有安卓 7.0+（minSdk 24）且只有 64 位：32 位进程装不下「识别 + 朗读」两个模型同时常驻的内存。
- 没有热词/自定义人名发音：名字里的生僻字，朗读词典没有就会跳过那个字（账目本身不受影响）。

## 目录

```
app/src/main/java/com/shuzhangben/app/
  core/Parser.java      一句话 → {谁, 赊/还, 多少钱, 买什么}（纯 Java，可单独测）
  core/Money.java       金额：全用「分」存，解析/显示
  core/Spoken.java      金额/整数/日期 → 汉字读法（给离线朗读用）
  core/Fmt.java         日期显示（阿拉伯数字，给界面和微信话术）
  data/Db.java          SQLite：customers + entries
  voice/Sherpa.java     离线引擎单例：加载识别 / 朗读模型、预热、回调
  voice/Asr.java        应用内听写：麦克风 → 流式识别 → 回调（半截话 / 最终 / 出错）
  Speaker.java          离线朗读：合成一块播一块，新句打断旧句，播完再释放
  MainActivity.java     总账 + 欠款客户列表 + 启动时预热朗读
  RecordActivity.java   记一笔：听写弹窗/打字 → 解析预览 → 确认 → 回读
  CustomerActivity.java 客户流水 + 记赊账/记还款 + 催账话术（念 / 发微信）
app/src/main/assets/    识别与朗读模型（asr/、tts/）
app/src/main/jniLibs/   原生库（arm64-v8a/）
app/src/main/res/       布局、颜色、按钮背景、图标；dialog_listen.xml 是听写弹窗
app/libs/               sherpa-onnx 接口 jar、kotlin-stdlib jar
tools/ParserCheck.java  解析器自测（36 句）
tools/SpokenCheck.java  汉字读法自测（55 项）
tools/GenIcon.java      生成启动图标
试听-离线朗读样例.wav    用同一模型、同一段文案在本机合成的样例（「老张，赊了四十五块，两条烟，现在一共欠三百四十五块。」）
```

## 构建与安装

```bash
./gradlew --offline :app:assembleDebug     # 需要本机已有 Gradle 8.3 / AGP 8.1 / SDK 34 缓存
adb install credit-book-v2.0.0-offline-voice-debug.apk   # 从 Releases 下载；或把 APK 传到手机点开安装（约 64 MB）
```

纯 Java 自测（不依赖 Android）：

```bash
javac -encoding UTF-8 -d out app/src/main/java/com/shuzhangben/app/core/*.java tools/ParserCheck.java tools/SpokenCheck.java
java -cp out com.shuzhangben.app.core.ParserCheck   # ---- 36 passed, 0 failed ----
java -cp out com.shuzhangben.app.core.SpokenCheck   # SpokenCheck pass=55 fail=0
```

## 验证到哪一步了

**已验证（在本机）**

- 模型本身：用官方 Python 版 sherpa-onnx 2.0.4 跑过同一批文件——识别能正确转写自带的 3 段中文测试音频；朗读能合成上面 4 段真实回读/催账文案（22.05kHz，本机老 CPU 上 RTF≈0.9，首块约在合成过半时出来）；合成语音再送回识别做了回环，金额、日期、「三百四十五」这类数字全部正确。
- 识别选型：对比了 `small-ctc`（26MB）与 `multi-zh`（74MB，2023 版）在 12 句业务口语上的表现，准确度接近，`small-ctc` 快 3 倍左右，故选它。`small-ctc` 对生僻人名和「赊」字仍会听错（所以才做了上面「靠流程减少要听的内容」）。
- 工程：离线 `assembleDebug` 成功；APK 67.5 MB，`aapt2` 确认版本 2.0、**只有 `RECORD_AUDIO` 一个权限、没有 INTERNET**；`zipalign` 校验通过；dex 里确认包含 `OnlineRecognizer`、`OfflineTts`、`Intrinsics`、`Asr`、`Sherpa`；Android Lint **0 error**（50 条 warning：34 条「字写在布局里」、4 条 Overdraw、4 条 Autofill、1 条仅 arm64 的 ChromeOS 提示等）。
- 纯 Java 逻辑：解析器 36 句、汉字读法 55 项全过。

**未验证（需要一台安卓真机）**

- 这台机器没有安卓真机也没有模拟器（也没有 64 位 arm 系统镜像），所以**没有在真机上跑过**：JNI 库加载、从 assets 读模型、开麦克风听写、AudioTrack 出声、首次加载耗时、千元机上的实际合成长度。代码路径与官方 Android 示例一致，但第一次装机仍可能遇到机型相关的小问题。
- 建议真机先测四件事：① 首次点「记一笔」到能说话要几秒；② 说 5 句日常话，看「金额 / 事由」对不对；③ 「念一遍总账」从点到出声几秒、最后几个字有没有被掐掉；④ 中低端机上连续记 3 笔会不会卡或发烫。

**已知边界**

- 名字不一致（「老张」vs「张哥」）会算成两个人；金额记错可长按记录删掉重记。
- 识别是通用普通话模型，听不懂方言口音很重的话；听错就在字段里改，或直接打字。
- 朗读音色是年轻女声（piper 超文），不是方言、不是老人音色；语速固定 1.0。
- 输出的是「识别文字」，不带标点；解析靠规则，不靠大模型。
