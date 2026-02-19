# `paste` 末端链路动态验证 Runbook

目标：验证 `testBQ_nv_0915.apk` 的 `paste` 控制链是否按以下路径运行：

`0x004e4be8 -> 0x004e4e2c -> 0x004e50fc -> 0x004e576c`

## 1. 准备

1. 设备已 root 或可注入 Frida。
2. 已安装 `frida-server`（设备）和 `frida-tools`（主机）。
3. 推断包名优先尝试：
   - `com.android.wallpaper`
   - 若不对，用 `frida-ps -Uai | grep -Ei "wallpaper|nied"` 确认真实包名。

## 2. 执行命令

在主机执行：

```bash
cd /root/code/nova/analysis_out/dynamic
frida -U -f com.android.wallpaper -l paste_chain_hook.js --no-pause > paste_chain_frida.log 2>&1
```

若包名不同，替换 `-f` 参数即可。

## 3. 触发动作

从远端控制端发送至少一条：

```json
{"action":"paste","text":"hello_from_probe","x":0.5,"y":0.6}
```

建议同时发送 2 类场景：

1. 页面已有输入框焦点。
2. 页面无输入焦点（依赖 `elementFromPoint` 分支）。

## 4. 快速判定（日志关键 tag）

### 必看顺序

1. `dc_paste_json`
2. `M_4e4be8_entry_like`
3. `wv_eval_probe`（含 `activeElement`）
4. `lambda_onReceiveValue`
5. `M_4e4e2c_cb1_like`
6. 分支 A（已聚焦）：
   - `text_inject_direct`
7. 分支 B（未聚焦）：
   - `M_4e50fc_cb2_like`
   - `wv_eval_probe`（含 `elementFromPoint`）
   - `M_4e576c_final_like`
   - `app_log_probe`（`直接粘贴成功:` 或 `直接粘贴失败，没有聚焦的输入框`）

## 5. 日志解析

```bash
cd /root/code/nova/analysis_out/dynamic
python3 paste_chain_parse.py paste_chain_frida.log > paste_chain_summary.txt
```

输出文件：

- `paste_chain_frida.log`：原始 Frida 输出
- `paste_chain_summary.txt`：筛选后的关键链路事件

## 6. 判定标准

- 若出现 `M_4e4be8_entry_like` 且后续存在 `M_4e4e2c_cb1_like`，说明第一层 JS 回调分支已触发。
- 若第一层回调非 `"true"` 后继续出现 `M_4e50fc_cb2_like` + `M_4e576c_final_like`，说明二次坐标探测链路成立。
- 若末端出现 `app_log_probe` 中“直接粘贴成功/失败”，可确认 `0x004e576c` 终态分支可达。
