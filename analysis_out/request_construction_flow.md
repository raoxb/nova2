# testBQ_nv_0915.apk 请求构造流程还原（方向 2）

## 1. 范围与结论
- 目标：还原 APK 中与远程交互相关的“请求构造流程”，重点包含网关 HTTP、signaling HTTP/WS、时间戳/会话字段、签名字段判断。
- 样本：`testBQ_nv_0915.apk`（对应反编译目录 `analysis_out/jadx_testBQ_nv_0915/sources/`）。
- 结论先行：
  - 网关 `Dllpgd` 请求存在固定封装链：`JSON -> UTF-8 -> GZIP -> Base64 -> AES/CFB -> Base64`。
  - signaling 分两路：HTTP（状态类 API）+ WebSocket（实时 signaling/control JSON）。
  - `Atom`/`DeviceInfo`/`Event`/`Log` 中包含 `sessionId`、`phoneTimestamp`、`timestamp` 等字段。
  - 在已分析的请求模型与传输层中，**未发现显式 `sign`/`hmac` 字段**；主要保护机制是加密封装与会话上下文。

---

## 2. Dllpgd 网关 HTTP 请求构造

## 2.1 请求体变换链（核心）
- 入口：`HttpGatewayClient.callAPI(String path, JSONObject body)`
- 实际链路：
  1. `body.toString()`
  2. `getBytes("UTF-8")`
  3. `gzipCompress(...)`
  4. `Base64.encodeToString(..., 2)`
  5. `aesEncryptString(...)`
  6. 再次 `getBytes("UTF-8")` 后作为 HTTP body 发送
  7. 响应按 `UTF-8` 还原为 JSON

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:242`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:245`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:254`

## 2.2 加密参数
- 常量（解码后）：
  - `AES_KEY = "GreenDay"`
  - `CONTENT_TYPE = "application/json"`
  - `USER_AGENT = "DllpgdLiteClient/2.0"`
- 算法：
  - `Cipher.getInstance("AES/CFB/NoPadding")`
  - key type: `AES`
- key 导出：
  - `IIlIllIIll1.IlIllIlllIllI1(AES_KEY)`，该函数内部是 `MD5` + 十六进制大写字符串。
  - 将该字符串 bytes 做长度规整（<32 补零，>32 截断）得到 32 字节 key。
- IV：
  - 每次随机 16 字节，密文前置 `IV || ciphertext`，最后 Base64 输出。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:32`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:33`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:34`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:44`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:59`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:180`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:218`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIIlIlIlll1/IIlIllIIll1.java:295`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIIlIlIlll1/IIlIllIIll1.java:297`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIIlIlIlll1/IIlIllIIll1.java:306`

## 2.3 HTTP 发送参数
- Method: `POST`
- Headers:
  - `Content-Type: application/json`
  - `User-Agent: DllpgdLiteClient/2.0`
  - `Content-Length: <body length>`
- Timeout:
  - connect timeout: `10000`
  - read timeout: `30000`
- 状态码非 200 时抛出 `IOException("HTTP request failed with code: ...")`。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:303`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:307`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:308`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:309`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:310`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:311`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:341`

## 2.4 网关路径与 baseUrl
- API 路径（解码后）：
  - `/api/v1/dllpgd/getConfig`
  - `/api/v1/dllpgd/updateEvent`
  - `/api/v1/dllpgd/updateLog`
- baseUrl 构造：
  - 支持 `https://` 或 `http://`
  - 拼接 host + `:` + port

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:369`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:373`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:377`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:384`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:386`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java:388`

---

## 3. signaling HTTP/WS 请求构造

## 3.1 signaling HTTP API
- Service 类：`IlIlIIlIII1/llllIllIl1`
- 路径（解码后）：
  - `/api/signaling/check-plugin-start`
  - `/api/signaling/update-status`
- 请求模型：
  - `CheckSignalingPluginStartRequest`：仅包含 `atom`
  - `UpdateSignalingStatusRequest`：`atom` + `jobId` + `status` + `url`
- 关键响应字段：
  - `CheckSignalingPluginStartResponse`：`code`、`message`、`run`、`offerId`、`jobId`
  - `UpdateSignalingStatusResponse`：`code`、`message`
- 底层 HTTP 封装（`IlIlIIlIII1/llllIIIIll1`）：
  - 默认 `Content-Type: application/json; charset=utf-8`
  - 同时支持 `GET` 与 `POST` 构造
  - 解析失败/空 body/非 2xx 会抛出运行时异常包装

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:43`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIllIl1.java:59`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartRequest.java:31`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:110`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:111`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:112`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java:113`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIIIIll1.java:79`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIIIIll1.java:137`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIIIIll1.java:145`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:55`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:56`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:57`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:58`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartResponse.java:59`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusResponse.java:36`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusResponse.java:37`

## 3.2 signaling 运行时域名
- 运行时构造参数（解码后）：
  - HTTP base: `https://dllpgd.click`
  - WS URL: `wss://dllpgd.click/signaling_ws`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlllIIlI1/llllIllIl1.java:277`
- `analysis_out/testBQ_nv_0915_reverse_report.md:66`
- `analysis_out/testBQ_nv_0915_reverse_report.md:67`

## 3.3 signaling WS 传输行为
- 连接状态与队列：
  - 未连接时入队 `ConcurrentLinkedQueue<SignalingRequest>`。
  - 连接成功后 flush 队列。
- 心跳与重连：
  - 心跳周期：`30000ms`
  - 重连延迟：`3000ms`
  - 最大重试：`5`
- 发送载荷：
  - `SignalingRequest.toJSONObject().toString()`，明文 JSON 通过 WS 发送。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:25`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:28`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:31`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:55`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:157`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:203`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:207`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:213`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:217`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/IllIIlIIII1.java:341`

---

## 4. 字段级别还原（请求侧）

## 4.1 顶层与类型字段（SignalingRequest）
- 顶层字段：
  - `content`
  - `atom`
- 内容类型字段：
  - `content_type`
  - 取值：`sdp_offer` / `sdp_answer` / `ice_candidate` / `control` / `ping`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:210`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:211`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:33`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:96`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:117`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:54`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java:75`

## 4.2 control 命令字段
- `command_type`：
  - `scroll`
  - `click`
  - `input`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ControlCommand.java:70`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ControlCommand.java:28`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ControlCommand.java:49`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ControlCommand.java:79`

## 4.3 事件/SDP/ICE 字段
- `ScrollEvent`: `delta_x`, `delta_y`
- `ClickEvent`: `normalized_x`, `normalized_y`
- `TextInput`: `text`
- `SDPAnswer/SDPOffer`: `type`, `sdp`
- `ICECandidate`: `candidate`, `sdpMid`, `sdpMlineIndex`
- `Ping`: `message`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ScrollEvent.java:36`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ScrollEvent.java:37`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ClickEvent.java:37`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ClickEvent.java:38`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/TextInput.java:27`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SDPOffer.java:36`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SDPOffer.java:37`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SDPAnswer.java:36`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SDPAnswer.java:37`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ICECandidate.java:42`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ICECandidate.java:43`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/ICECandidate.java:44`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/Ping.java:27`

---

## 5. 会话/时间戳字段

## 5.1 Atom 结构
- `Atom` 字段（请求中实际携带）：
  - `deviceId`
  - `deviceInfo`
  - `version`
  - `appPackageName`
  - `appVersion`
  - `gaId`
  - `sessionId`
  - `appChannel`
  - `pluginInfos`
  - `isGeneratedBySubProcess`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:171`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:173`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:175`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:176`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:177`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:178`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:179`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:180`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:190`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Atom.java:192`

## 5.2 Atom 生成与 sessionId 兜底
- 初始化时填充：
  - `timezone`、`locale`、`phoneTimestamp`、`androidVersion`、`phoneModel`
  - `gaId`、`appPackageName`、`appVersion`、`appChannel`
- `sessionId` 逻辑：
  - 若为空字符串，则回退到设备标识来源生成并写入。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:78`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:79`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:80`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:81`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:83`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:87`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:88`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:123`
- `analysis_out/jadx_testBQ_nv_0915/sources/llllllIlIIIlll1/llllIIIIll1.java:124`

## 5.3 时间戳字段
- 业务事件上报：`Event.timestamp`
- 日志上报：`Log.timestamp`
- 设备信息：`DeviceInfo.phoneTimestamp`

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Event.java:66`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/Log.java:186`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/DeviceInfo.java:98`

---

## 6. “签名字段”判断结果
- 在以下层面未发现显式签名参数（如 `sign`/`signature`/`hmac`）：
  - `HttpGatewayClient` 网关传输层
  - `IlIlIIlIII1/llllIIIIll1` 通用 HTTP 客户端层
  - `signaling` 请求/响应模型层（`CheckSignalingPluginStart*`、`UpdateSignalingStatus*`、`SignalingRequest` 等）
- 当前证据显示：请求完整性/保密性主要依赖加密封装与上下文字段，而不是显式签名字段。

证据：
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/HttpGatewayClient.java`
- `analysis_out/jadx_testBQ_nv_0915/sources/IlIlIIlIII1/llllIIIIll1.java`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/SignalingRequest.java`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/CheckSignalingPluginStartRequest.java`
- `analysis_out/jadx_testBQ_nv_0915/sources/c13/nim5/ez8/h5_proto/signaling/UpdateSignalingStatusRequest.java`
