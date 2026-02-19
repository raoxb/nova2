# testBQ_nv_0915.apk `jadx` 补充报告（WebView JS Bridge）

样本：`testBQ_nv_0915.apk`  
反编译工具：`jadx 1.5.1`（CLI）  
输出目录：`analysis_out/jadx_testBQ_nv_0915`

## 1. 关键结论

1. `WebView` 确实通过 `addJavascriptInterface` 向页面暴露了桥接对象。  
2. 桥接接口名来自构造函数字段解码，实际值是 `apicmob`。  
3. `@JavascriptInterface` 可被 JS 直接调用的方法共 16 个，和 dex 注解提取结果一致。  
4. 释放流程中存在 `removeJavascriptInterface` 调用。

## 2. Java 侧定位（jadx）

目标类：`analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java`

- 构造函数内初始化接口名字段：
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:265`
  - 代码：`this.f502IllIIlIIII1 = ... llllIIIIll1(new byte[]{...}, new byte[]{...});`
  - 对应解码值：`apicmob`

- WebView 注册 JS 接口：
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:521`
  - 代码：`this.f508llllIIIIll1.addJavascriptInterface(this, this.f502IllIIlIIII1);`

- 卸载 JS 接口：
  - `analysis_out/jadx_testBQ_nv_0915/sources/lIllIlIll1/llllIIIIll1.java:124`
  - 代码：`removeJavascriptInterface(lllliiiill1.f502IllIIlIIII1);`

## 3. JS 可调用方法（`@JavascriptInterface`）

来源：`analysis_out/WebView_JSInterface_methods_jadx.txt`

- `back()`
- `debugLog(String str)`
- `detectCloseBtn()`
- `done(String str)`
- `getConfig()`
- `getGAID()`
- `getTime()`
- `isSignaling()`
- `screenshot()`
- `scroll(float f, float f2, float f3, float f4, long j)`
- `setConfig(String str, String str2)`
- `setTime(long j)`
- `touch(float f, float f2)`
- `updateSignalStatus(int i)`
- `upload_event(String str)`
- `upload_log(String str)`

## 4. 与 dex 侧结果的一致性

- `addJavascriptInterface` 调用点（dex）：`0x004d7cb8`
- `removeJavascriptInterface` 调用点（dex）：`0x004d36b8`
- 接口名：`apicmob`
- 方法数：`16`

结论：`jadx` 可读结果与前一版 dex 地址级取证结果一致，可相互印证。
