# testBQ_nv_0915.apk 请求 API 清单与触发链（方向 1）

## 1. 目标与结论
- 目标：还原 APK 中“可直接请求原服务器”的 API 清单，并给出调用入口、触发时序、请求/响应字段字典。
- 结论：
- 存在两套业务 HTTP API：`https://playstations.click` 与 `https://dllpgd.click`（Dllpgd 网关）。
- signaling 还包含 `wss://dllpgd.click/signaling_ws`，用于会话建立后的实时交换。
- JS Bridge 到网络链路核心是：`upload_event/upload_log` 入队 -> 定时批量上报；`updateSignalStatus` 直接命中 signaling HTTP。

## 2. 协议矩阵

| 体系 | 域名/地址 | 传输特点 | 关键实现 |
| --- | --- | --- | --- |
| playstations 业务 API | `https://playstations.click` | JSON POST；支持可选 body 二进制加解密包装 | `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:23` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:186` |
| Dllpgd 网关 API | `https://dllpgd.click` | `JSON -> GZIP -> Base64 -> AES/CFB -> Base64` | `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/DllpgdLiteSDK.java:12` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:245` |
| signaling HTTP | `https://dllpgd.click` | JSON 请求，状态/插件检查 | `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:43` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:59` |
| signaling WS | `wss://dllpgd.click/signaling_ws` | WS 长连，心跳+重连+队列 | `analysis_out/jadx_testBQ_nv_0915/sources/IlIlllIIlI1/llllIllIl1.java:277` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:25` |

## 3. playstations.click API 清单（可直接请求）

### 3.1 URL 与方法映射
以下 URL 由 `IlIllIlllIllI1/llllIIIIll1.java` 中 XOR 常量解码得到。

| URL | 方法 | 封装函数（逆向类） | 请求模型 | 响应模型 |
| --- | --- | --- | --- | --- |
| `https://playstations.click/phantom/token` | POST | `IlIllIlllIllI1.llllIIIIll1.IlIllIlllIllI1()` | `lIllIIIlIl1.lIIIIlllllIlll1` | `lIllIIIlIl1.IIlIllIIll1` (`code/message/token`) |
| `https://playstations.click/phantom/task` | POST | `IlIllIlllIllI1.llllIIIIll1.IlIlllIIlI1()` | `lIllIIIlIl1.lIIIIlllllIlll1` | `lIllIIIlIl1.lIllIlIll1` (`code/message/task`) |
| `https://playstations.click/phantom/file_version` | POST | `IlIllIlllIllI1.llllIIIIll1.IllIIlIIII1()` | `lIllIIIlIl1.lIIIIlllllIlll1` | `lIllIIIlIl1.IllIIlIIII1` (`code/message/version`) |
| `https://playstations.click/phantom/file` | POST | `IlIllIlllIllI1.llllIIIIll1.llllIllIl1()` | `lIllIIIlIl1.IlIllIlllIllI1` | `lIllIIIlIl1.IlIlllIIlI1` (`code/message/content`) |
| `https://playstations.click/h5/js_file_for_signaling` | POST | `IlIllIlllIllI1.llllIIIIll1.llllIIIIll1(String)` | `lIllIIIlIl1.IlIllIlllIllI1` | `lIllIIIlIl1.llllllIlIIIlll1` (`code/message/content/version`) |
| `https://playstations.click/h5/get_job_by_offer` | POST | `IlIllIlllIllI1.llllIIIIll1.llllIIIIll1(String,String)` | `lIllIIIlIl1.IlIlIIlIII1` | `lIllIIIlIl1.lIllIlIll1` (`code/message/task`) |
| `https://playstations.click/h5/upload_logs_v2` | POST | `IlIllIlllIllI1.llllIIIIll1.lIIIIlllllIlll1(String,String,List<String>)` | `lIllIIIlIl1.llIIllIl1` | `lIllIIIlIl1.llllIllIl1` (`code/message`) |
| `https://playstations.click/h5/report_events` | POST | `IlIllIlllIllI1.llllIIIIll1.llllIIIIll1(String,String,List<String>)` | `lIllIIIlIl1.IlIlIIIlIlIlll1` | `lIllIIIlIl1.llllIllIl1` (`code/message`) |
| `https://playstations.click/phantom/done` | POST | `IlIllIlllIllI1.llllIIIIll1.llllIIIIll1(String,String,String)` | `lIllIIIlIl1.IIIlIllIlI1` | `lIllIIIlIl1.llllIllIl1` (`code/message`) |

证据：
- URL 常量：`analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:23` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:26` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:36` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:40` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:57` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:67` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:72` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:83` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:87` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/llllIIIIll1.java:92`
- HTTP 方法/超时/Header：`analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:177` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:178` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:179` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:228` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:229` `analysis_out/jadx_testBQ_nv_0915/sources/IlIllIlllIllI1/lIIIIlllllIlll1.java:230`

### 3.2 启动阶段调用入口
- 启动主流程线程：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:228`
- 首先拉 token：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:93` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:128`
- 非 signaling 分支：
- 检查 JS 版本 + 拉脚本：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:247` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:253` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:272`
- 拉任务：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:150` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:153`
- signaling 分支：
- 校验 signaling JS 版本 + 拉脚本：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:186` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:196`
- 按 offer 拉任务：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:168` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IlIlllIIlI1.java:171`

## 4. Dllpgd 网关 API 清单

| URL Path | 方法 | SDK 调用 | 请求模型 | 响应模型 |
| --- | --- | --- | --- | --- |
| `/api/v1/dllpgd/getConfig` | POST | `HttpGatewayClient.getConfig(JSONObject)` | `{atom: {...}}` | JSON 对象 |
| `/api/v1/dllpgd/updateEvent` | POST | `HttpGatewayClient.updateEvent(UpdateEventRequest)` | `UpdateEventRequest(atom, events[])` | `CommonResponse(code,message)` |
| `/api/v1/dllpgd/updateLog` | POST | `HttpGatewayClient.updateLog(UpdateLogRequest)` | `UpdateLogRequest(atom, log[])` | `CommonResponse(code,message)` |

证据：
- 路径：`analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:369` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:373` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:377`
- 请求链：`analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:245`
- SDK 包装：`analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/DllpgdLiteSDK.java:63` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/DllpgdLiteSDK.java:67` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/DllpgdLiteSDK.java:71`

## 5. signaling HTTP / WS 清单

### 5.1 signaling HTTP
- `POST /api/signaling/check-plugin-start`
- 封装：`IlIlIIlIII1.llllIllIl1.llllIIIIll1(CheckSignalingPluginStartRequest)`
- 请求字段：`atom`
- 响应字段：`code/message/run/offerId/jobId`
- `POST /api/signaling/update-status`
- 封装：`IlIlIIlIII1.llllIllIl1.llllIIIIll1(UpdateSignalingStatusRequest)`
- 请求字段：`atom/jobId/status/url`
- 响应字段：`code/message`

证据：
- 路径：`analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:43` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:59`
- 状态上报调用入口：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:123` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:140`
- 字段：`analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartRequest.java:31` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:55` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:56` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:57` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:58` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:59` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:110` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:111` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:112` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:113` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusResponse.java:36` `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusResponse.java:37`

### 5.2 signaling WS（远程控制/采集协同）
- WS 地址：`wss://dllpgd.click/signaling_ws`
- 连接参数：心跳 `30000ms`，重连间隔 `3000ms`，最大重试 `5`
- 未连接时 `SignalingRequest` 入队，连接成功后 flush
- 发送 payload：`signalingRequest.toJSONObject().toString()`

证据：
- WS 地址来源：`analysis_out/jadx_testBQ_nv_0915/sources/IlIlllIIlI1/llllIllIl1.java:277`
- 连接/队列/发送：`analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:25` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:28` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:31` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:55` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:157` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:207` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:213` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:341`

## 6. JS Bridge -> 请求触发时序（重点）

### 6.1 事件与日志批量上报链
1. JS 调用 `upload_event(str)` / `upload_log(str)`。
2. 分别写入内存队列 `f496IlIIlllllI1` 与 `f510lllllIllIl1`。
3. 定时器每 4 秒触发一次 flush。
4. 事件队列每轮上报到 `h5/report_events`。
5. 日志队列每 8 轮（约 32 秒）上报到 `h5/upload_logs_v2`。

证据：
- JS bridge 入队：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:434` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:444`
- 定时器：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:459`
- 事件 flush：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:220` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:224`
- 日志 flush：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:230` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:234`

### 6.2 会话结束链
1. JS 调用 `done(result)`。
2. 立即请求 `phantom/done` 上报 `result`。
3. 触发桥接清理与后续销毁流程。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:317` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:325` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:466`

### 6.3 signaling 状态上报链
1. JS 调用 `updateSignalStatus(int)`。
2. 子类 `IllIIlIIII1` 将 `int` 映射为 `UpdateSignalingStatusRequest.Status`。
3. 调用 signaling HTTP `/api/signaling/update-status`，状态为 `IN_LANDING` 时携带当前 URL。

证据：
- JS bridge 入口：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:428`
- 子类实现：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:123` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:125` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:138` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:140`

### 6.4 `getConfig` 不走网络
- `getConfig()` 直接返回内存中的 `JSONObject` 字符串，不触发 HTTP。
- 证据：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:334`

## 7. 请求字段字典（可用于构造请求）

### 7.1 playstations DTO 字段
- `upload_logs_v2`：`token/app_id/device_id/channel/offer_id/job_id/logs/atom`
- `report_events`：`token/app_id/device_id/channel/offer_id/job_id/events/atom`
- `phantom/done`：`app_id/device_id/token/offer_id/job_id/result/atom`
- `h5/get_job_by_offer`：`offer_id/job_id/token/app_id/device_id/channel/atom`
- `h5/js_file_for_signaling` 与 `phantom/file`：`token/version/app_id/device_id/channel/atom`
- 默认 `channel` 字面量：`tc`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/llIIllIl1.java:88`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/llIIllIl1.java:95`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIlIIIlIlIlll1.java:89`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIlIIIlIlIlll1.java:96`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IIIlIllIlI1.java:74`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IIIlIllIlI1.java:80`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIlIIlIII1.java:76`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIlIIlIII1.java:82`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIllIlllIllI1.java:68`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/IlIllIlllIllI1.java:73`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/llIIllIl1.java:43`

### 7.2 `atom` / `deviceInfo` 关键字段
- `atom`：`deviceId/deviceInfo/version/appPackageName/appVersion/gaId/sessionId/appChannel/pluginInfos/isGeneratedBySubProcess`
- `deviceInfo`（playstations 侧命名）：`device_id/app_package/app_version/session_id/channel/timezone/locale/model/brand/screen_resolution/screen_density/orientation/android_version/timestamp_now/network_type`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:171`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:192`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/llllIIIIll1.java:137`
- `analysis_out/jadx_testBQ_nv_0915/sources/lIllIIIlIl1/llllIIIIll1.java:151`

### 7.3 事件日志与通用返回
- 事件对象：`timestamp/name/desc`
- 日志对象：`timestamp/level/tag/message`
- 通用返回：`code/message`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Event.java:66`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Event.java:68`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Log.java:186`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Log.java:189`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/CommonResponse.java:51`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/CommonResponse.java:52`

## 8. 与“远程页面控制/采集”的关系说明
- 远程控制的实时动作（scroll/click/input）在 signaling 管理器中被打包为 `SignalingRequest.Content.Control(...)` 并经 WS 发送，不走 playstations HTTP。
- 采集侧（WebView 截图）在桥接内返回 Base64 PNG，随后由上层逻辑决定是否上报，不是 `getConfig`/`updateSignalStatus` 这类 API 直接承载。

证据：
- 控制命令封装：`analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/lIIIIlllllIlll1.java:255` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/lIIIIlllllIlll1.java:311` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/lIIIIlllllIlll1.java:307`
- WS 实际发送：`analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:213` `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:217`
- 截图桥接：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:366` `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:376`
