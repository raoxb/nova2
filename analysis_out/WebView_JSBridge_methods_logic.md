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

## 5) 拟人滚动增强（重建代码）

在重建文件 `analysis_out/reconstructed_apicmob_bridge.java` 中，`GestureScrollTask` 已升级为更接近真人手势：

1. 多段路径 + 可选轻微过冲回拉（非单一曲线）。
2. 三阶段速度模型（加速/巡航/减速）+ minimum-jerk 混合。
3. 非固定帧间隔（按阶段变化）。
4. 相关抖动（AR-like）而非白噪声。
5. 末端 settle + 抬手，保证手势收口。
6. 触摸物理量动态注入：每帧生成并更新 `pressure/size/orientation/touchMajor/toolMajor`。
7. 滚动反馈闭环：周期读取 `WebView.getScrollX/getScrollY`，根据实际滚动响应实时调整
   - 轨迹前进偏置（沿切线推进）
   - 速度增益（快/慢）
   - 压力增益（更“压手”）
8. 个体画像一致性：引入 `HumanScrollPersona`，在同一桥接会话内保持稳定偏好，并在每次手势后按统计值渐进更新（非每次完全重随机）。
9. 场景噪声：MOVE 阶段低概率注入“纠偏微回拉”事件，模拟真人修正动作。
10. 末端多模式收口：`DIRECT_UP` / `SETTLE_AND_UP` / `MICRO_REBOUND` 三种结束模式混合，而非固定模板。
11. 多指短促干预：在中段 MOVE 期间低概率触发第二指
- 发送 `ACTION_POINTER_DOWN(index=1)` 进入双指态；
- 若干帧内持续双指 `ACTION_MOVE`；
- 再发送 `ACTION_POINTER_UP(index=1)` 退回单指，并在手势结束前兜底抬起第二指。
12. 边缘触控建模：采样 `WebView` 尺寸后，分段触发 edge episode（left/right/top/bottom），在 1~数帧内把坐标向边缘带拉拽并统计 edge 命中。
13. 误触建模：MOVE 阶段插入短暂离轨点（侧向偏移），随后立即回到主轨迹；该“离轨-回归”可在单指或双指态下发生，并单独计数 `misTouchEvents`。

并提供两套预设：

- `ScrollProfile.NATURAL`（默认）：更稳、更像普通用户。
- `ScrollProfile.AGGRESSIVE`：更随机，抖动/停顿/过冲更明显。

可通过桥接对象的 `setScrollProfile(...)` 切换档位。

### 5.1 参数外置（A/B 调参）

重建代码已新增 `GestureScrollTask.BehaviorConfig`，并在桥接层提供：

- `setScrollBehaviorConfig(String json)`
- `getScrollBehaviorConfig()`

配置按 `natural / aggressive / trace` 三段组织，关键参数包括：

- 多指：`multiTouchStartProb`, `multiTouchFramesMin/Max`, `multiTouchMinDistancePx`
- 边缘：`edgeEpisodeChance`, `edgeEpisodeProgressMin/Max`, `edgeBiasBandPx`, `edgeNearBandPx`
- 误触：`misTouchChance`, `misTouchLateralMinPx`, `misTouchCooldownMin/Max`
- 修正：`correctiveChance`

### 5.2 事件序列导出（CSV）

`BehaviorConfig.trace.enabled=true` 时会导出触摸序列到 `trace.path`（默认 `analysis_out/gesture_trace.csv`），字段：

`id,ts_ms,action,masked,pointer_count,p0_x,p0_y,p0_pressure,p0_size,p1_x,p1_y,p1_pressure,p1_size,tag`

其中 `tag` 会标记事件来源（例如 `main_move / mistouch_offtrack / secondary_down / end_settle_up`），便于对齐真人样本做逐帧对比。
