# 第三方组件与许可 / Third-party notices

本仓库的代码（`app/src/main/java`、`tools/` 等）以 MIT 许可发布，见 `LICENSE`。
随包携带的语音运行库与模型版权归各自作者所有，许可如下：

| 组件 | 位置 | 许可 | 来源 |
|---|---|---|---|
| sherpa-onnx 1.13.8（Java/Kotlin 接口 jar、arm64-v8a 原生库） | `app/libs/sherpa-onnx-1.13.8.jar`、`app/src/main/jniLibs/arm64-v8a/libsherpa-onnx-*.so` | Apache-2.0 | https://github.com/k2-fsa/sherpa-onnx |
| onnxruntime（arm64-v8a 原生库） | `app/src/main/jniLibs/arm64-v8a/libonnxruntime.so` | MIT | https://github.com/microsoft/onnxruntime |
| Kotlin 标准库 1.9.24（sherpa-onnx 接口 jar 的运行时依赖） | `app/libs/kotlin-stdlib-1.9.24.jar` | Apache-2.0 | https://github.com/JetBrains/kotlin |
| 语音识别模型 `sherpa-onnx-streaming-zipformer-small-ctc-zh-int8-2025-04-01` | `app/src/main/assets/asr/` | Apache-2.0 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models |
| 语音合成模型 `vits-piper-zh_CN-chaowen-medium-int8`（piper 超文） | `app/src/main/assets/tts/` | CC0 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models |
| AndroidX / 系统 API | Gradle 依赖（`app/build.gradle`） | Apache-2.0 / Android SDK | https://developer.android.com/jetpack/androidx |

Apache-2.0: https://www.apache.org/licenses/LICENSE-2.0
MIT: https://opensource.org/license/mit
CC0: https://creativecommons.org/publicdomain/zero/1.0/
