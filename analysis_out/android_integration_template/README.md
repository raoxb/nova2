# Android 集成模板（可落地）

该目录给出可直接迁移到 Android 工程的最小可运行骨架，目标是验证：

- `WebView` 远程控制（JS bridge: `apicmob`）
- `VirtualDisplay + Presentation + Bitmap` 采集链路
- `WebRTC` 视频推流（VirtualDisplay 输出到 `SurfaceTextureHelper`）
- `DataChannel` 远控指令分发（`click/drag/keyInput/paste/goBack/close`）
- 滚动拟人参数外置 + 事件 CSV 导出

## 目录

- `src/main/java/com/example/apicmobdemo/bridge/ReconstructedApicmobBridge.java`
- `src/main/java/com/example/apicmobdemo/capture/VdPresentationBitmapCapture.java`
- `src/main/java/com/example/apicmobdemo/app/BridgeRuntimeDeps.java`
- `src/main/java/com/example/apicmobdemo/app/BridgeHostActivity.java`
- `src/main/java/com/example/apicmobdemo/app/RtcHostActivity.java`
- `src/main/java/com/example/apicmobdemo/remote/RemoteControlDataChannelDispatcher.java`
- `src/main/java/com/example/apicmobdemo/webrtc/WebViewVdVideoCapturer.java`
- `src/main/java/com/example/apicmobdemo/webrtc/SdkLikeWebRtcRuntime.java`
- `src/main/java/com/example/apicmobdemo/webrtc/SignalingMessageRouter.java`
- `src/main/java/com/example/apicmobdemo/webrtc/SignalingClient.java`
- `src/main/java/com/example/apicmobdemo/webrtc/NoopSignalingClient.java`

## 接入步骤

1. 复制 `src/main/java/...` 到你的 app 模块（建议改包名）。
2. 在 `AndroidManifest.xml` 注册 Activity：

```xml
<activity
    android:name=".app.BridgeHostActivity"
    android:exported="false" />
<activity
    android:name=".app.RtcHostActivity"
    android:exported="false" />
```

3. 加基础权限（至少网络）：

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

4. 若使用 WebRTC 模块，先加依赖（版本按你项目锁定）：

```gradle
implementation("org.webrtc:google-webrtc:<your-version>")
```

5. 启动验证：

```java
Intent i = new Intent(this, BridgeHostActivity.class);
i.putExtra("url", "https://example.org");
startActivity(i);
```

WebRTC 版：

```java
Intent i = new Intent(this, RtcHostActivity.class);
i.putExtra("url", "https://example.org");
startActivity(i);
```

## 关键说明

- `BridgeHostActivity` 中桥接的是 `Presentation` 里的 `WebView`（不在主屏显示），采集来自 `VirtualDisplay` 对应 `ImageReader`。
- `RtcHostActivity` 走的是“SDK接近形态”：`VirtualDisplay -> SurfaceTextureHelper -> VideoFrame(onFrameCaptured)`，截图走 `PixelCopy/ImageReader` 兜底。
- `VdPresentationBitmapCapture` 是最小可运行模板；你可以替换为你自己的编码/压缩/上报链路。
- `BridgeRuntimeDeps.LoggingBackend` 是本地日志后端，便于先验证输入和截图，不依赖真实服务端。
- `NoopSignalingClient` 是示例占位，需要替换为你真实的 WS/gRPC signaling 客户端。

## 与逆向结果对齐点

- Signaling 内容路由按 `sdpOffer/sdpAnswer/iceCandidate/status/pong/done` 处理。
- DataChannel 控制按 `dragStart/drag/dragEnd/click/keyInput/paste/goBack/close` 分发。
- 拖拽通道含 `500ms` 网络间隙降级点击逻辑（避免拖拽状态悬挂）。
- 采集主通道是 WebRTC 视频帧；Bitmap 为同步截图补充通道。

## 行为参数与导出

`BridgeHostActivity` 里演示了：

- `bridge.setScrollBehaviorConfig(json)` 参数覆盖
- `trace.enabled=true` 时导出 CSV

`BridgeHostActivity` 默认写入：`getFilesDir()/gesture_trace.csv`

如果 Android 11+ 沙盒限制写外部目录，改成 app 私有目录，例如：

```java
String path = new File(getFilesDir(), "gesture_trace.csv").getAbsolutePath();
```

## 生产化建议

- 仅在 debug 构建启用 JS bridge 和手势注入。
- 只加载可信页面，避免 `addJavascriptInterface` 风险。
- 将 `LoggingBackend` 替换成正式后端实现，并加超时/重试/签名。
- 将 `NoopSignalingClient` 替换为真实 Signaling，并按你的协议填充 `content.sdpOffer/sdpAnswer/iceCandidate`。
