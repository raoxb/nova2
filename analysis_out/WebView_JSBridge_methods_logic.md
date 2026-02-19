# testBQ_nv_0915 WebView JS Bridge 方法实现逻辑（jadx视角）

目标类：`lIllIlIll1/llllIIIIll1`  
桥接名：`apicmob`（构造函数解码）

- 接口名初始化：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:265`
- 接口注册：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:521`
- 接口卸载：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:124`

## 1) 生命周期与通用机制

1. JS 调用入口是 `@JavascriptInterface` 的 16 个方法（见第 2 节）。
2. `upload_event` 与 `upload_log` 先入本地队列：
- event 队列 `f496IlIIlllllI1`：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:438`
- log 队列 `f510lllllIllIl1`：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:448`
3. 后台 `TimerTask` 周期冲刷：
- 每 4 秒执行一次：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:459`
- event 每轮都尝试上报：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:220`
- log 每 8 轮（约 32 秒）上报：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:230`
4. `done()` 会触发结束流程：上报完成信号后调用 `IlIlllIIlI1()`，执行 `removeJavascriptInterface + WebView.destroy`，并在 60 秒后停止计时器。
- `done()`：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:317`
- 结束流程入口：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:466`
- remove + destroy：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:124`
- 60 秒后 cancel timer：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:191`

## 2) 16 个桥接方法逐项逻辑

### 2.1 控制类方法

1. `back()`  
- 逻辑：`canGoBack()` 时执行 `goBack()`。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:295`

2. `touch(float x, float y)`  
- 逻辑：异步投递到 UI 线程，调用 `llllIIIIll1(PointF)` 注入一次点击。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:419`
- 实际注入：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:766`
- 细节：构造 `ACTION_DOWN` + `ACTION_UP`，且对抬起点加入轻微随机抖动。

3. `scroll(float x1, float y1, float x2, float y2, long durationMs)`  
- 逻辑：启动一个滑动线程对象 `lIllIlIll1/lIIIIlllllIlll1`，沿二次贝塞尔路径分段注入触摸事件。  
- 入口：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:391`
- 启动线程：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:778`
- 滑动实现：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/lIIIIlllllIlll1.java:81`
- 细节：
  - 首点 `ACTION_DOWN`，中间 `ACTION_MOVE`，末点 `ACTION_UP`。
  - 默认以 20ms 步进推进，持续时长由 `durationMs` 控制。
  - 若已有一次滚动未结束（状态位 `f487llllllIlIIIlll1`），新滚动直接拒绝。

4. `screenshot()`  
- 逻辑：调用抽象截图函数拿 `Bitmap`，转 PNG 并 Base64 返回。  
- 入口：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:366`
- 分支实现（见第 3 节）。

### 2.2 配置/状态类方法

5. `getConfig()`  
- 逻辑：返回当前 `JSONObject` 配置串。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:334`

6. `setConfig(String cfg, String extra)`  
- 逻辑：把 `cfg` 解析为 `JSONObject` 并覆盖内部配置；`extra` 参数未被使用。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:400`
- 细节：`cfg == null` 时默认使用 `{}`。

7. `getTime()` / `setTime(long)`  
- 逻辑：读写内部时间字段 `f499IlIllIlllIllI1`。  
- 位置：
  - `getTime`: `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:346`
  - `setTime`: `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:413`

8. `getGAID()`  
- 逻辑：从全局设备信息对象读取 `gaId`，为空返回空串。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:340`

9. `isSignaling()`  
- 逻辑：委托抽象方法 `lIIIIlllllIlll1()` 判断当前是否处于 signaling 模式。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:352`
- 分支实现（见第 3 节）。

10. `updateSignalStatus(int)`  
- 逻辑：委托抽象方法 `llllIIIIll1(int)`。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:428`
- 分支实现（见第 3 节）。

### 2.3 上报/日志类方法

11. `debugLog(String)`  
- 逻辑：仅本地日志输出。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:304`

12. `upload_event(String)`  
- 逻辑：把事件字符串加入 event 队列，等待 TimerTask 批量上报。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:434`

13. `upload_log(String)`  
- 逻辑：把日志字符串加入 log 队列，等待 TimerTask 批量上报。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:444`

14. `done(String result)`  
- 逻辑：
  - 调用远端接口上报完成结果；
  - 随后执行结束流程（卸载桥接、销毁 WebView、计时器延迟停止）。
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:317`

15. `detectCloseBtn()`  
- 逻辑：当前实现为桩函数，固定返回空字符串。  
- 位置：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:311`

16. `back()`（已在控制类给出，不再重复）

## 3) 抽象能力的两种实现分支

该桥接基类有两个子类实现，决定 `isSignaling / screenshot / updateSignalStatus / cleanup` 的行为。

### 分支 A：`lIllIlIll1/IllIIlIIII1`（signaling 模式）

- 文件：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java`
- `isSignaling()`：读取全局 signaling 状态（`IIlIllIIll1()`）
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:103`
- `screenshot()` 底层：`f474lIlllIIIII1.llllIIIIll1(1000L)`，超时 1 秒取图
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:114`
- `updateSignalStatus(int)`：把 int 映射到 `UpdateSignalingStatusRequest.Status`，并调用 signaling 接口上报；`IN_LANDING` 成功后置位，避免重复上报
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:123`
- `cleanup`：先走基类清理，再释放采集对象 `IIIlIllIlI1()`
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/IllIIlIIII1.java:52`

### 分支 B：`lIllIlIll1/llllIllIl1`（非 signaling 模式）

- 文件：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIllIl1.java`
- `isSignaling()`：固定 `false`
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIllIl1.java:52`
- `screenshot()` 底层：`f525lIlllIIIII1.llllIIIIll1()`
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIllIl1.java:69`
- `updateSignalStatus(int)`：空实现
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIllIl1.java:65`
- `cleanup`：基类清理后释放本地截图组件，并在 1 秒后执行回调
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIllIl1.java:40`

## 4) 结论（实现原理）

1. 这 16 个 JS Bridge 方法可以分为四类：
- 页面控制（`touch/scroll/back`）
- 采集回传（`screenshot`）
- 状态协同（`get/setConfig`, `get/setTime`, `isSignaling`, `updateSignalStatus`, `getGAID`）
- 事件日志上报（`debugLog`, `upload_event`, `upload_log`, `done`）

2. 远程页面控制依赖 `dispatchTouchEvent` 注入，滚动用轨迹插值分段触发，属于“程序化输入模拟”。

3. 回传链路上，`screenshot()` 并不直接自己抓屏，而是委托底层采集对象，最后统一转成 Base64 PNG 返回给 JS。

4. `done()` 是会话收口动作：它不仅上报结果，还触发桥接卸载与 WebView 销毁，结束当前页面控制会话。
