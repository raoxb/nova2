# testBQ_nv_0915.apk 逆向分析报告（重点：WebView + VirtualDisplay + Presentation + Bitmap 抓取链路）

样本：`testBQ_nv_0915.apk`

本报告基于静态分析产物 `analysis_out/*.txt`（主要由 `radare2` 对 `classes.dex` 的反汇编/反编译输出），并补充了对 DEX 中 `fill-array-data` 常量的离线解码复现。

## 1. APK 执行/加载原理（结合本样本）

1. Android 启动应用后，系统加载 APK 中的 `classes.dex`，由 ART/Dalvik 执行字节码。
2. `Launcher Activity` 的 `onCreate()` 是最常见入口点：本样本在 `MainActivity.onCreate()` 中启动后台线程做初始化与网络连接。
3. 该样本核心行为是“在一个不可见/独立 Display 上渲染 WebView”，再将其渲染内容：
   - 以 **视频帧**形式通过 WebRTC 发送（主通道）
   - 或以 **Bitmap 截图**形式抓取（辅助/兜底/同步截图）
4. 远程控制则通过 WebRTC 的 **DataChannel** 接收 JSON 指令，注入触摸、按键、脚本等事件到 WebView。

## 2. 启动入口与初始化路径

### 2.1 Activity 入口

`com.nied.MainActivity.onCreate(Bundle)`：

- `0x003e28e4`：`setContentView(...)`
- `0x003e28f4`：`getApplicationContext()`
- `0x003e2900`：`Kucopd.init(context, <const-string 0x79249a>)`

证据：`analysis_out/MainActivity_003e28e4.txt`

### 2.2 后台线程初始化

`com.nied.lduvv.Kucopd.init(Context,String)`：

- `0x003e4800`：创建 `Thread(new Kucopd$llllIIIIll1(...))`
- `0x003e4814`：`Thread.start()`

证据：`analysis_out/Kucopd_init_003e4800.txt`

（线程 `run()` 继续下钻到核心初始化/网络建链，见 `analysis_out/Kucopd_run_003e4704.txt` 以及核心初始化函数反汇编 `analysis_out/core_0017bedc_pdf.txt`。）

## 3. C2 / Signaling 地址（可复现解码）

### 3.1 字符串解码算法

样本使用 `LIllIIlIIII1/llllIIIIll1.lIIIIlllllIlll1([B data, [B key) -> [B` 做“**循环 key XOR**”，并原地写回 `data`：

- `0x0017e32c`：`data[i] = (byte)(data[i] ^ key[j])`，`j` 对 `key` 循环取模

证据：对 `classes.dex` 的反汇编（见 `0x0017e32c` 一段）：
- `r2` 输出：`LIllIIlIIII1/llllIIIIll1.method.lIIIIlllllIlll1([B[B)[B`（在本次会话中已复现）

上层 `LIllIIlIIII1/llllIIIIll1.llllIIIIll1([B,[B)->String` 只是把 XOR 后的 byte[] 用 UTF-8 构造成 String：

- `0x0017e394`：`new String(xor(data,key), UTF_8)`

证据：`0x0017e394` 反汇编（在本次会话中已复现）。

### 3.2 Signaling 配置构造位置

`LIlIlllIIlI1/llllIllIl1.IlIlIIlIII1()` @ `0x0017bcd8` 里有两次 `fill-array-data` + `invoke-virtual ... llllIIIIll1([B[B)`，解出两个 URL：

证据：`analysis_out/llllIllIl1_IlIlIIlIII1_0017bcd8.txt`

### 3.3 解码结果（离线复现）

从 DEX 的 `fill-array-data` 常量区（例如 `0x0017bd60`/`0x0017bd7c` 等）按上面的 XOR 规则解码，得到：

- Base URL：`https://dllpgd.click`
- Signaling WS：`wss://dllpgd.click/signaling_ws`

这些正是 `0x0017bcd8` 中两组数组解码出来的字符串：

- `data@0x0017bd60` (20 bytes) XOR `key@0x0017bd7c` (8 bytes) -> `https://dllpgd.click`
- `data@0x0017bd8c` (31 bytes) XOR `key@0x0017bdb4` (8 bytes) -> `wss://dllpgd.click/signaling_ws`

复现脚本（最小化版，直接读取 `analysis_out/classes.dex` 做解码）：

```python
from pathlib import Path

b = Path("analysis_out/classes.dex").read_bytes()

def fill_array_payload(addr):
    # r2 显示的 payload 地址 = 真实数据起始；头在 addr-8
    h = addr - 8
    element_width = int.from_bytes(b[h+2:h+4], "little")
    size = int.from_bytes(b[h+4:h+8], "little")
    return b[addr:addr + size * element_width]

def xor(data, key):
    return bytes([x ^ key[i % len(key)] for i, x in enumerate(data)])

base = xor(fill_array_payload(0x17bd60), fill_array_payload(0x17bd7c)).decode("utf-8")
ws   = xor(fill_array_payload(0x17bd8c), fill_array_payload(0x17bdb4)).decode("utf-8")

print(base)
print(ws)
```

## 4. 重点：WebView + VirtualDisplay + Presentation + Bitmap 抓取链路

这条链路在样本里存在两套实现：

1. **ImageReader -> Bitmap**（偏“截图/采样/缓存”）
2. **SurfaceTextureHelper -> WebRTC VideoFrame**（偏“实时视频帧推流”，但仍用 VirtualDisplay + Presentation 承载 WebView）

两套都符合你关心的组合：WebView + VirtualDisplay + Presentation；区别在于 VirtualDisplay 的输出目标 Surface 不同。

### 4.1 链路 A：ImageReader + VirtualDisplay + Presentation + Bitmap（截图/采样）

核心类：`LIIIlIllIlI1/IllIIlIIII1`

#### A1) 构造：创建 ImageReader、VirtualDisplay（输出到 ImageReader Surface）

`LIIIlIllIlI1/IllIIlIIII1.<init>(Context, float scale, callback)` @ `0x0016a9f8`：

1. 取 `DisplayManager`，读取 `DisplayMetrics`
2. 按 `scale` 计算 width/height/densityDpi
3. `ImageReader.newInstance(width, height, 1, 3)`（format=1 类似 RGBA_8888）
4. `surface = imageReader.getSurface()`
5. `DisplayManager.createVirtualDisplay(name, width, height, dpi, surface, flags)`
6. 注册 `ImageReader.setOnImageAvailableListener(...)`

证据：`analysis_out/VDChain_0016a9f8.txt`

#### A2) Presentation：把 WebView attach 到 VirtualDisplay 的 Display

`LIIIlIllIlI1/IllIIlIIII1.llllIIIIll1(Context, WebView)` @ `0x0016ae74`：

- `display = virtualDisplay.getDisplay()`
- `presentation = new IllIIlIIII1$lIIIIlllllIlll1(context, display, webView)`
- `presentation.show()`

证据：`analysis_out/webview_setup_0016ae74.txt`

`Presentation.onCreate()` @ `0x0016a520`：

- `webView.setFocusable(false)`
- `webView.setFocusableInTouchMode(false)`
- `setContentView(webView)`

证据：`analysis_out/Presentation_onCreate_0016a520.txt`

#### A3) Bitmap 抓取：onImageAvailable -> Image -> Bitmap

`ImageReader.OnImageAvailableListener.onImageAvailable()` @ `0x0016a57c`：

1. `image = acquireLatestImage()`
2. `bitmap = IllIIlIIII1.llllIIIIll1(image)`（内部调用 `lIIIIlllllIlll1(image)`）
3. `image.close()`
4. 同步块里回收/替换缓存 bitmap（字段 `IllIIlIIII1`)

证据：`analysis_out/VDChain_0016a57c.txt`

`IllIIlIIII1.lIIIIlllllIlll1(Image)->Bitmap` @ `0x0016a718`：

- 读取 `planes[0].buffer / pixelStride / rowStride`
- 构造 ARGB_8888 bitmap
- 行扫描把 bytes 转成 int ARGB，最后 `bitmap.setPixels(...)`

证据：`analysis_out/VDChain_0016a718.txt`

#### A4) 同步截图接口：优先取最新帧，否则回退缓存

`IllIIlIIII1.llllIIIIll1()->Bitmap` @ `0x0016a804`：

- `imageReader.acquireLatestImage()` -> 转 bitmap
- 若拿不到新 image，则从缓存字段 `IllIIlIIII1` 取

证据：`analysis_out/VDChain_0016a804.txt`

#### A5) 释放：dismiss Presentation / release VirtualDisplay / close ImageReader / recycle Bitmap

`IllIIlIIII1.lIIIIlllllIlll1()` @ `0x0016ac18`：

- `presentation.dismiss()`
- `virtualDisplay.release()`
- `imageReader.close()`
- `bitmap.recycle()`（若未回收）

证据：`analysis_out/VDChain_0016ac18.txt`

### 4.2 链路 B：WebRTC 推流抓取（VirtualDisplay + Presentation + SurfaceTextureHelper + VideoFrame）

这条链路是“远程实时采集”的主通道：最终进入 `CapturerObserver.onFrameCaptured(VideoFrame)`，被 PeerConnection 的 VideoTrack 发送。

#### B1) 上层组装 WebRTC：创建 VideoSource + Capturer + VideoTrack 并 addTrack

`LllIIIIlIlllIII1/IllIIlIIII1.IlIIlllllI1()` @ `0x004def24`：

1. `PeerConnectionFactory.createVideoSource(false)`
2. `SurfaceTextureHelper.create(threadName, eglContext)`
3. `capturer.initialize(surfaceTextureHelper, context, videoSource.getCapturerObserver())`
4. `capturer.llllIIIIll1(context, webView)`  (把 WebView 放到 Presentation，并创建 VirtualDisplay)
5. `capturer.startCapture(width, height, 15)`
6. `createVideoTrack(...)` + `peerConnection.addTrack(videoTrack, ...)`

证据：`analysis_out/Flow_004def80.txt`

#### B2) 关键：VirtualDisplay 输出到 SurfaceTexture 对应的 Surface

`LllIIIIlIlllIII1/llllIllIl1.llllIIIIll1(Context, WebView)` @ `0x004eae54`：

1. `surfaceTexture = surfaceTextureHelper.getSurfaceTexture()`
2. `surface = new Surface(surfaceTexture)`
3. `displayManager.createVirtualDisplay(name, w, h, dpi, surface, flags, null, null)`
4. `display = virtualDisplay.getDisplay()`
5. `presentation = new llllIllIl1$llllIIIIll1(context, display, webView)` 然后 `presentation.show()`
6. `this.llllIIIIll1(w,h,dpi)`（内部还会准备 `ImageReader`/`Surface` 用于截图，见 4.3）
7. `Handler.postDelayed(...)` 定时触发（典型用于推进帧/心跳/forceFrame）

证据：`analysis_out/VDChain_004eae54_clean.txt`

#### B3) 帧转发：SurfaceTexture 帧到来 -> forceFrame -> VideoSink.onFrame -> onFrameCaptured

`startCapture(w,h,fps)` @ `0x004eba50` 做了两件关键事：

1. `surfaceTextureHelper.startListening(VideoSink)`，VideoSink 是 `ExternalSyntheticLambda0`，其 `onFrame(VideoFrame)` @ `0x004e98c0`：
   - 调用 `llllIllIl1.llllIIIIll1(capturer, frame)` -> `CapturerObserver.onFrameCaptured(frame)`（见 `0x004eba30`）
2. `surfaceTexture.setOnFrameAvailableListener(listener, mainHandler)`，listener 最终调用：
   - `surfaceTextureHelper.forceFrame()`（见 `0x004eba10`）

证据：

- `analysis_out/VDChain_004eba50_clean.txt`（startListening + setOnFrameAvailableListener）
- `analysis_out/VDChain_004e98c0.txt`（VideoSink.onFrame 调用静态转发）
- `r2` 反汇编（已复现）：
  - `0x004eba10` -> `SurfaceTextureHelper.forceFrame()`
  - `0x004eba30` -> `CapturerObserver.onFrameCaptured(VideoFrame)`

这说明：**远程采集的主通道不是“Bitmap 截图上传”，而是“WebRTC 视频帧持续推送”。**

### 4.3 Bitmap 截图能力（在 WebRTC Capturer 里作为补充/兜底）

`LllIIIIlIlllIII1/llllIllIl1.llllIIIIll1(long timeoutMs)->Bitmap` @ `0x004e9cfc`：

优先路径（SDK_INT >= 26 且 `Surface` 有效）：

- `PixelCopy.request(surface, bitmap, listener, mainHandler)`
- listener 中 `countDownLatch.countDown()`，并标记成功/失败

兜底路径（低版本或 PixelCopy 不可用）：

1. `ImageReader.newInstance(w,h,1,1)` + `surface = imageReader.getSurface()`
2. `imageReader.setOnImageAvailableListener(...)`
3. `displayManager.createVirtualDisplay(..., surface, ...)`（临时 VD）
4. `await(timeout)`
5. 释放 VD / listener / imageReader / surface

证据：`analysis_out/VDChain_004e9cfc_clean.txt`

（这条函数通常用于“同步截图”或“关键帧/校验/回传 Bitmap”，而持续采集仍走 WebRTC 帧流。）

## 5. 远程页面控制（控制指令如何下发与注入）

### 5.1 控制入口：DataChannel.Buffer -> JSONObject -> action 分发

`LllIIIIlIlllIII1/IllIIlIIII1.llllIIIIll1(DataChannel$Buffer)` @ `0x004e58d4`：

1. `buffer.data`（ByteBuffer）读取 `remaining()` 长度
2. `byte[]` -> `String(bytes, UTF_8)`
3. `new JSONObject(string)`
4. `action = json.getString(<decoded-key>)`
5. `sparse-switch(action.hashCode())` 进入各类控制动作

证据：`analysis_out/RemoteCtrl_DataChannelBuffer_004e58d4.txt`

### 5.2 DataChannel `action` 命令字典（已还原）

基于 `0x004e5b30~0x004e5f34` 分支体（见 `analysis_out/RemoteCtrl_DataChannelBuffer_004e58d4_full_pd.txt`）和 XOR 解码，可还原如下命令：

| action | 分支地址 | 参数键 | 调用目标 | 行为 |
|---|---|---|---|---|
| `dragEnd` | `0x004e5b52` | `x`,`y` | `llllIllIl1(DD)` | 结束拖拽并注入收尾事件 |
| `keyInput` | `0x004e5bce` | `text` | `IlIlllIIlI1(String)` | 文本/按键输入入口 |
| `paste` | `0x004e5c28` | `text`,`x`,`y` | `lIIIIlllllIlll1(String,DD)` | 在坐标处执行粘贴链路 |
| `close` | `0x004e5c8a` | - | `lIIIIlllllIlll1.IlIlllIIlI1()` | 关闭当前远控会话/流程 |
| `click` | `0x004e5cf2` | `x`,`y` | `lIIIIlllllIlll1(DD)` | 点击（down/up） |
| `drag` | `0x004e5d6e` | `x`,`y`,`deltaX`,`deltaY` | `llllIIIIll1(DDDD)` | 拖拽过程更新 |
| `dragStart` | `0x004e5db2` | `x`,`y` | `IllIIlIIII1(DD)` | 开始拖拽 |
| `goBack` | `0x004e5e30` | - | `IlIlIIIlIlIlll1()` | WebView 后退 |

日志字符串也已解出：

- `Unknown action received: `
- `Error parsing control message: `
- `Performing click at (`
- `Performing key input: `
- `Performing paste: `
- `Performing WebView go back`
- `Drag start at (`
- `Ending drag at (`
- `start close`

参数键解码：

- `action`（`0x004e5f84/0x004e5f94`）
- `deltaX`（`0x004e609c/0x004e60ac`）
- `deltaY`（`0x004e60bc/0x004e60cc`）
- `text`（`0x004e60dc/0x004e60e8`）
- `x`,`y`（由单字节常量 + 8字节 key 解码，见 `0x004e5a70~0x004e5aac`）

### 5.3 拖拽容错逻辑（网络抖动降级）

在 `0x004e5954~0x004e5a66`，若距上一条控制消息超过 `500ms`：

1. 若当前 `action` 是 `drag` / `dragEnd`
2. 且状态机仍在拖拽中
3. 记录日志：`Detected potential network gap, treating as click instead of dragEnd`
4. 直接按当前 `x,y` 执行 `llllIIIIll1(DD)`（点击）并复位状态

这说明控制协议对抖动有“降级为点击”的补偿策略，避免拖拽状态悬挂。

### 5.4 触摸注入（点击/按下抬起/滑动）

**点击（down/up）**：`0x004e4614`（静态函数，参数为归一化坐标 double）

- `x = webView.getWidth() * rx`
- `y = webView.getHeight() * ry`
- `MotionEvent.obtain(... ACTION_DOWN ...)` -> `webView.dispatchTouchEvent(ev)`
- `MotionEvent.obtain(... ACTION_UP ...)` -> `webView.dispatchTouchEvent(ev)`

证据：`analysis_out/RemoteCtrl_Static_llllIIIIll1_DD_004e4614.txt`

**滑动/拖动（ACTION_MOVE 等）**：`0x004e1830`

可见其内部维护状态字段（例如累计移动距离阈值、上次坐标、动作状态机），并用 `MotionEvent.obtain(... action=2 ...)` 注入。

证据：`analysis_out/RemoteCtrl_Static_IllIIlIIII1_DD_004e1830.txt`

### 5.5 按键注入（KeyEvent）

`LllIIIIlIlllIII1/IllIIlIIII1.llllIIIIll1(int keyCode)` @ `0x004e3c4c`：

- 构造 `KeyEvent(downTime, eventTime, ACTION_DOWN, keyCode, ...)`
- `webView.dispatchKeyEvent(down)`
- 构造 `KeyEvent(... ACTION_UP ...)`
- `webView.dispatchKeyEvent(up)`

证据：`analysis_out/RemoteCtrl_004e3c4c.txt`

### 5.6 JS 注入（evaluateJavascript）

`LllIIIIlIlllIII1/IllIIlIIII1.IllIIlIIII1(String)` @ `0x004e0738`：

该函数拼接脚本字符串并调用：

- `webView.evaluateJavascript(script, callback)`

证据：`analysis_out/RemoteCtrl_004e0738.txt`

### 5.7 `keyInput` 特殊键映射（`0x004e43a4`）

`keyInput` 在 `DataChannel action=keyInput` 之后，核心落在：

- `LllIIIIlIlllIII1/IllIIlIIII1.llllIIIIll1(String, IllIIlIIII1)` @ `0x004e43a4`

已确认映射：

| 输入字符/串 | keyCode | 证据地址 |
|---|---|---|
| `↓` | `20` | `0x004e43cc -> 0x004e43fc` |
| `→` | `22` | `0x004e4408 -> 0x004e4436` |
| `↑` | `19` | `0x004e4442 -> 0x004e4470` |
| `←` | `21` | `0x004e447c -> 0x004e44aa` |
| `DEL(0x7f)` | `112` | `0x004e44b6 -> 0x004e44e6` |
| `<const-string 0x5e56f3>` | `67` | `0x004e44f2 -> 0x004e4548` |

补充分支：

1. 若输入长度为 1 且落在可直接注入字符范围，走 `llllIIIIll1(C)`（字符级注入）。
2. 其它情况走 `IllIIlIIII1(String)`（JS 注入输入）。
3. `<const-string 0x5e56f3> -> 67` 语义上高度疑似“退格键”；这里是基于 keyCode 语义的推断。

证据：

- `analysis_out/RemoteCtrl_keyInputCore_004e43a4.txt`
- `analysis_out/RemoteCtrl_decoded_js_snippets.txt`

### 5.8 `paste` 完整链路（activeElement + elementFromPoint）

`action=paste` 之后，链路是多阶段 JS 回调：

1. `0x004e4be8`：先执行 JS 检测 `document.activeElement` 是否为可编辑元素（INPUT/TEXTAREA/contentEditable）。
2. `0x004e4e2c`：判断回调是否为 `"true"`。
3. 若为真：直接走 `llllIllIl1(text)` 注入文本。
4. 若为假：进入坐标相关分支（继续 `evaluateJavascript`）。
5. `0x004e50fc`：再次判断回调；若仍未就绪，则拼接 `elementFromPoint(x,y)` 脚本（`0x004e5214 + 0x004e52fc + 0x004e5348`）向上遍历父节点查找可编辑元素。
6. `0x004e576c`：最终回调分支判断 `"true"`，并记录结果日志：
   - 成功：`直接粘贴成功: `
   - 失败：`直接粘贴失败，没有聚焦的输入框`

已解出的关键脚本片段（摘录）：

- `document.activeElement ... INPUT/TEXTAREA/contentEditable`
- `document.elementFromPoint(x, y)`
- `while (element) { ... element = element.parentElement; }`

另有一条“先点击再延迟”的辅助链：

- `0x004e3d3c`：按坐标注入 `ACTION_DOWN/UP`，随后 `postDelayed(...,100ms)`。

这与“先抢焦点后输入”策略一致，但由于混淆与方法同名复用，静态视角下无法 100% 唯一映射到同一 `paste` 子分支，建议用动态跟踪补最后一步。

证据：

- `analysis_out/RemoteCtrl_pasteCore_004e4be8.txt`
- `analysis_out/RemoteCtrl_jsCallbackCore_004e50fc.txt`
- `analysis_out/RemoteCtrl_004e576c.txt`
- `analysis_out/RemoteCtrl_004e3d3c.txt`
- `analysis_out/RemoteCtrl_decoded_js_snippets.txt`

### 5.9 可复现控制报文样例（DataChannel JSON）

```json
{"action":"dragStart","x":0.4,"y":0.7}
```

```json
{"action":"drag","x":0.4,"y":0.7,"deltaX":0.02,"deltaY":-0.01}
```

```json
{"action":"dragEnd","x":0.42,"y":0.69}
```

```json
{"action":"paste","text":"hello","x":0.5,"y":0.6}
```

```json
{"action":"keyInput","text":"↓"}
```

### 5.10 WebView JS Bridge（addJavascriptInterface）

已确认样本存在显式 WebView JS 桥接，并且桥接对象带有 `@JavascriptInterface` 注解方法，供页面 JS 直接调用。

#### 桥接注册点

- `0x004d7cb8`：`WebView.addJavascriptInterface(object, name)`
- 对象：`this`（类 `LlIllIlIll1/llllIIIIll1;`）
- 接口名：字段 `IllIIlIIII1`，由构造函数解码后为 `apicmob`

证据：

- `analysis_out/WebViewBridge_setup_004d7988.txt`
- `analysis_out/WebViewBridge_ctor_004d7550.txt`

#### JS 可调用方法（`@JavascriptInterface` 注解）

接口名：`apicmob`  
类：`LlIllIlIll1/llllIIIIll1;`

- `back`
- `debugLog`
- `detectCloseBtn`
- `done`
- `getConfig`
- `getGAID`
- `getTime`
- `isSignaling`
- `screenshot`
- `scroll`
- `setConfig`
- `setTime`
- `touch`
- `updateSignalStatus`
- `upload_event`
- `upload_log`

证据：`analysis_out/WebView_JSInterface_annotated_methods.txt`

#### 卸载桥接

- `0x004d36b8`：`WebView.removeJavascriptInterface("apicmob")`

证据：`analysis_out/WebViewBridge_removeJSI_004d36a4.txt`

## 6. 远程控制/采集的实现原理（把链路串起来）

可以把它理解成“远程浏览器/远程 H5 容器”：

1. 应用启动后，后台线程初始化核心模块（Kucopd -> core init），并准备网络通道。
2. 通过解码得到的：
   - `https://dllpgd.click`（HTTP 网关/配置/日志事件等）
   - `wss://dllpgd.click/signaling_ws`（WebRTC signaling）
   建立 signaling 会话（proto：`c13/nim5/ez8/h5_proto/signaling/*` 相关类在 `analysis_out/SignalingFlow_*.txt` 有体现）。
3. WebView 被放入 `Presentation`，挂到 `VirtualDisplay.getDisplay()`，使其在独立 Display 上渲染（可做到“不可见但持续渲染”）。
4. 采集侧有两种输出：
   - 主通道：VirtualDisplay 输出到 `Surface(SurfaceTexture)`，`SurfaceTextureHelper` 监听并把 `VideoFrame` 交给 `CapturerObserver.onFrameCaptured`，由 WebRTC VideoTrack 推流给远端。
   - 辅助通道：必要时用 `PixelCopy` 或临时 `ImageReader + VirtualDisplay` 抓 `Bitmap`（同步截图/兜底）。
5. 控制侧：远端通过 DataChannel 发 JSON 指令到 `onMessage`，本地解析后对 WebView 注入：
   - 触摸（点击/拖动/滑动）
   - 键盘按键
   - evaluateJavascript（脚本控制）
   - 以及其它输入动作（文本输入相关逻辑在更多 `RemoteCtrl_*.txt` 中）

最终效果：远端“看到 WebView 画面（视频）” + “能发输入指令（DataChannel）” = 远程页面控制/采集闭环。

## 6.1 动态验证建议（`paste` 末端链路）

静态分析已还原 `paste` 的多阶段 `evaluateJavascript` 与终态分支（`0x004e576c`），但由于混淆与同名方法复用，建议用 Frida 做一次“末端链路可达性”验证。

执行脚本与步骤：

- Hook 脚本：`analysis_out/dynamic/paste_chain_hook.js`
- Runbook：`analysis_out/dynamic/paste_chain_runbook.md`
- 日志筛选：`analysis_out/dynamic/paste_chain_parse.py`

## 7. IOC / 风险点

网络端点（静态解码复现）：

- `https://dllpgd.click`
- `wss://dllpgd.click/signaling_ws`

能力特征：

- WebRTC 视频采集与传输（可实时回传页面画面）
- DataChannel 控制注入（触摸/按键/JS）
- WebView 在 Presentation + VirtualDisplay 的“非主屏/非可见”渲染（规避用户感知）

## 8. 关键证据文件索引（便于回溯）

启动/初始化：

- `analysis_out/MainActivity_003e28e4.txt`
- `analysis_out/Kucopd_init_003e4800.txt`
- `analysis_out/Kucopd_run_003e4704.txt`
- `analysis_out/core_0017bedc_pdf.txt`
- `analysis_out/llllIllIl1_IlIlIIlIII1_0017bcd8.txt`

VirtualDisplay + Presentation + ImageReader(Bitmap)：

- `analysis_out/VDChain_0016a9f8.txt`
- `analysis_out/webview_setup_0016ae74.txt`
- `analysis_out/Presentation_onCreate_0016a520.txt`
- `analysis_out/VDChain_0016a57c.txt`
- `analysis_out/VDChain_0016a718.txt`
- `analysis_out/VDChain_0016a804.txt`
- `analysis_out/VDChain_0016ac18.txt`

WebRTC 采集（SurfaceTextureHelper / CapturerObserver）：

- `analysis_out/Flow_004def80.txt`
- `analysis_out/VDChain_004eae54_clean.txt`
- `analysis_out/VDChain_004eba50_clean.txt`
- `analysis_out/VDChain_004ebe88_clean.txt`
- `analysis_out/VDChain_004e98c0.txt`
- `analysis_out/VDChain_004e9cfc_clean.txt`

远控（DataChannel/注入动作）：

- `analysis_out/RemoteCtrl_DataChannelBuffer_004e58d4.txt`
- `analysis_out/RemoteCtrl_DataChannelBuffer_004e58d4_full_pd.txt`
- `analysis_out/RemoteCtrl_Static_llllIIIIll1_DD_004e4614.txt`
- `analysis_out/RemoteCtrl_Static_IllIIlIIII1_DD_004e1830.txt`
- `analysis_out/RemoteCtrl_Static_lllIllIl1_DD_004e6470.txt`
- `analysis_out/RemoteCtrl_004e3bec.txt`
- `analysis_out/RemoteCtrl_004e3c1c.txt`
- `analysis_out/RemoteCtrl_004e3c4c.txt`
- `analysis_out/RemoteCtrl_004e39ac.txt`
- `analysis_out/RemoteCtrl_004e1b34.txt`
- `analysis_out/RemoteCtrl_004e0708.txt`
- `analysis_out/RemoteCtrl_004e0738.txt`
- `analysis_out/RemoteCtrl_004e3d3c.txt`
- `analysis_out/RemoteCtrl_004e576c.txt`
- `analysis_out/RemoteCtrl_keyInputCore_004e43a4.txt`
- `analysis_out/RemoteCtrl_pasteCore_004e4be8.txt`
- `analysis_out/RemoteCtrl_jsCallbackCore_004e50fc.txt`
- `analysis_out/RemoteCtrl_Lambda3_run_004daf7c.txt`
- `analysis_out/RemoteCtrl_Lambda4_run_004dafb8.txt`
- `analysis_out/RemoteCtrl_Lambda13_run_004dac4c.txt`
- `analysis_out/RemoteCtrl_clickMember_004e1b04_pd.txt`
- `analysis_out/RemoteCtrl_keyInput_004dfea0_pd.txt`
- `analysis_out/RemoteCtrl_goBack_004df508_pd.txt`
- `analysis_out/RemoteCtrl_decoded_js_snippets.txt`

WebView JS Bridge：

- `analysis_out/WebViewBridge_setup_004d7988.txt`
- `analysis_out/WebViewBridge_ctor_004d7550.txt`
- `analysis_out/WebViewBridge_removeJSI_004d36a4.txt`
- `analysis_out/WebView_JSInterface_annotated_methods.txt`
- `analysis_out/WebView_JSInterface_methods_jadx.txt`
- `analysis_out/testBQ_nv_0915_jadx_bridge_report.md`
- `analysis_out/WebView_JSBridge_methods_logic.md`
- `analysis_out/reconstructed_apicmob_bridge.java`
