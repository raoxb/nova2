'use strict';

/*
 * testBQ_nv_0915.apk dynamic probe (Frida)
 * Focus: paste chain validation
 *   0x004e4be8 -> 0x004e4e2c -> 0x004e50fc -> 0x004e576c
 *
 * Usage:
 *   frida -U -f <package> -l paste_chain_hook.js --no-pause
 */

function nowTs() {
  return new Date().toISOString();
}

function safeToString(v) {
  try {
    if (v === null || v === undefined) return String(v);
    return v.toString();
  } catch (e) {
    return '<toString error>';
  }
}

function short(s, n) {
  if (!s) return s;
  return s.length > n ? (s.slice(0, n) + ' ...') : s;
}

function jlog(tag, obj) {
  try {
    const payload = Object.assign({ ts: nowTs(), tag: tag }, obj || {});
    const line = JSON.stringify(payload);
    console.log(line);
  } catch (e) {
    console.log('[' + nowTs() + '][' + tag + '] ' + safeToString(obj));
  }
}

function hookMethodOverloads(C, methodName, hookFn) {
  if (!C || !C[methodName] || !C[methodName].overloads) return;
  C[methodName].overloads.forEach(function (ov) {
    try {
      ov.implementation = hookFn(ov);
    } catch (e) {
      jlog('hook_error', {
        cls: C.$className,
        method: methodName,
        err: safeToString(e)
      });
    }
  });
}

Java.perform(function () {
  jlog('init', { msg: 'paste chain dynamic probe started' });

  const StringCls = Java.use('java.lang.String');
  const CharsetCls = Java.use('java.nio.charset.StandardCharsets');

  const WebView = Java.use('android.webkit.WebView');
  const ByteBuffer = Java.use('java.nio.ByteBuffer');

  const hooked = {
    core: {},
    lambda: {},
    logcore: {},
    dc: {},
  };

  function hookDataChannelBufferOnClass(className) {
    try {
      const C = Java.use(className);
      if (!C.llllIIIIll1 || !C.llllIIIIll1.overloads) return;
      C.llllIIIIll1.overloads.forEach(function (ov) {
        const sig = ov.argumentTypes.map(function (t) { return t.className; });
        if (sig.length === 1 && sig[0] === 'org.webrtc.DataChannel$Buffer') {
          ov.implementation = function (buf) {
            try {
              const bb = Java.cast(buf.data.value, ByteBuffer);
              const dup = bb.duplicate();
              const remain = dup.remaining();
              const arr = Java.array('byte', new Array(remain).fill(0));
              dup.get(arr);
              const s = StringCls.$new(arr, CharsetCls.UTF_8.value);
              const jsonText = safeToString(s);
              if (jsonText.indexOf('"action":"paste"') >= 0 || jsonText.indexOf('"action": "paste"') >= 0) {
                jlog('dc_paste_json', { cls: className, json: jsonText });
              } else {
                jlog('dc_json', { cls: className, json: short(jsonText, 240) });
              }
            } catch (e) {
              jlog('dc_read_error', { cls: className, err: safeToString(e) });
            }
            return ov.call(this, buf);
          };
          jlog('hook_ok', { cls: className, method: 'llllIIIIll1(DataChannel$Buffer)' });
        }
      });
    } catch (e) {
      jlog('hook_skip', { cls: className, err: safeToString(e) });
    }
  }

  function hookTargetCoreMethods(className) {
    let C;
    try {
      C = Java.use(className);
    } catch (e) {
      jlog('hook_skip', { cls: className, err: safeToString(e) });
      return;
    }

    hookMethodOverloads(C, 'llllIIIIll1', function (ov) {
      return function () {
        const sig = ov.argumentTypes.map(function (t) { return t.className; });
        const args = Array.prototype.slice.call(arguments).map(safeToString);
        let marker = '';

        if (sig.length === 4 &&
            /IllIIlIIII1$/.test(sig[0]) &&
            sig[1] === 'java.lang.String' &&
            sig[2] === 'double' &&
            sig[3] === 'double') {
          marker = 'M_4e4be8_entry_like';
        } else if (sig.length === 5 &&
                   /IllIIlIIII1$/.test(sig[0]) &&
                   sig[1] === 'java.lang.String' &&
                   sig[2] === 'double' &&
                   sig[3] === 'double' &&
                   sig[4] === 'java.lang.String') {
          marker = 'M_4e4e2c_cb1_like';
        } else if (sig.length === 5 &&
                   /IllIIlIIII1$/.test(sig[0]) &&
                   sig[1] === 'java.lang.String' &&
                   sig[2] === 'int' &&
                   sig[3] === 'int' &&
                   sig[4] === 'java.lang.String') {
          marker = 'M_4e50fc_cb2_like';
        } else if (sig.length === 3 &&
                   /IllIIlIIII1$/.test(sig[0]) &&
                   sig[1] === 'java.lang.String' &&
                   sig[2] === 'java.lang.String') {
          marker = 'M_4e576c_final_like';
        }

        if (marker) {
          jlog(marker, {
            cls: className,
            sig: sig.join(','),
            args: args
          });
        }
        return ov.apply(this, arguments);
      };
    });

    if (C.llllIllIl1) {
      hookMethodOverloads(C, 'llllIllIl1', function (ov) {
        return function () {
          const sig = ov.argumentTypes.map(function (t) { return t.className; });
          if (sig.length === 1 && sig[0] === 'java.lang.String') {
            jlog('text_inject_direct', {
              cls: className,
              text: safeToString(arguments[0])
            });
          }
          return ov.apply(this, arguments);
        };
      });
    }

    if (C.IllIIlIIII1) {
      hookMethodOverloads(C, 'IllIIlIIII1', function (ov) {
        return function () {
          const sig = ov.argumentTypes.map(function (t) { return t.className; });
          if (sig.length === 1 && sig[0] === 'java.lang.String') {
            jlog('js_inject_entry', {
              cls: className,
              text: short(safeToString(arguments[0]), 180)
            });
          }
          return ov.apply(this, arguments);
        };
      });
    }

    jlog('hook_ok', { cls: className, method: 'core_overloads' });
  }

  const evalOv = WebView.evaluateJavascript.overload('java.lang.String', 'android.webkit.ValueCallback');
  evalOv.implementation = function (script, cb) {
    const s = safeToString(script);
    const interesting =
      s.indexOf('activeElement') >= 0 ||
      s.indexOf('elementFromPoint') >= 0 ||
      s.indexOf('contentEditable') >= 0;

    if (interesting) {
      jlog('wv_eval_probe', {
        script: short(s, 320),
        cbClass: cb ? cb.$className : 'null'
      });
    } else {
      jlog('wv_eval', {
        script: short(s, 140),
        cbClass: cb ? cb.$className : 'null'
      });
    }
    return evalOv.call(this, script, cb);
  };
  jlog('hook_ok', { cls: 'android.webkit.WebView', method: 'evaluateJavascript' });

  function scanAndHookOnce() {
    const all = Java.enumerateLoadedClassesSync();
    const targetCandidates = all.filter(function (name) {
      return /IllIIlIIII1$/.test(name) && /llIIIIlIlllIII1/.test(name);
    });
    jlog('target_candidates', { classes: targetCandidates });

    targetCandidates.forEach(function (cls) {
      if (!hooked.dc[cls]) {
        hookDataChannelBufferOnClass(cls);
        hooked.dc[cls] = true;
      }
      if (!hooked.core[cls]) {
        hookTargetCoreMethods(cls);
        hooked.core[cls] = true;
      }
    });

    const lambdaClasses = all.filter(function (name) {
      return /IllIIlIIII1\$\$ExternalSyntheticLambda\d+$/.test(name);
    });
    lambdaClasses.forEach(function (clsName) {
      if (hooked.lambda[clsName]) return;
      try {
        const L = Java.use(clsName);
        if (!L.onReceiveValue || !L.onReceiveValue.overloads) return;
        L.onReceiveValue.overloads.forEach(function (ov) {
          ov.implementation = function (obj) {
            jlog('lambda_onReceiveValue', {
              cls: clsName,
              value: safeToString(obj)
            });
            return ov.call(this, obj);
          };
        });
        hooked.lambda[clsName] = true;
        jlog('hook_ok', { cls: clsName, method: 'onReceiveValue' });
      } catch (e) {
        jlog('hook_skip', { cls: clsName, err: safeToString(e) });
      }
    });

    const logCoreCandidates = all.filter(function (name) {
      return /llllllIllIl1\.IllIIlIIII1$/.test(name);
    });
    logCoreCandidates.forEach(function (clsName) {
      if (hooked.logcore[clsName]) return;
      try {
        const LC = Java.use(clsName);
        ['lIIIIlllllIlll1', 'llllIllIl1', 'IllIIlIIII1'].forEach(function (m) {
          if (!LC[m] || !LC[m].overloads) return;
          LC[m].overloads.forEach(function (ov) {
            const sig = ov.argumentTypes.map(function (t) { return t.className; });
            if (sig.length === 2 &&
                sig[0] === 'java.lang.String' &&
                sig[1] === 'java.lang.String') {
              ov.implementation = function (a, b) {
                const msg = safeToString(b);
                if (msg.indexOf('直接粘贴') >= 0 || msg.indexOf('paste') >= 0) {
                  jlog('app_log_probe', {
                    cls: clsName,
                    method: m,
                    tagText: safeToString(a),
                    msgText: msg
                  });
                }
                return ov.call(this, a, b);
              };
            }
          });
        });
        hooked.logcore[clsName] = true;
        jlog('hook_ok', { cls: clsName, method: 'string_logger_overloads' });
      } catch (e) {
        jlog('hook_skip', { cls: clsName, err: safeToString(e) });
      }
    });
  }

  scanAndHookOnce();
  setTimeout(scanAndHookOnce, 3000);
  setTimeout(scanAndHookOnce, 8000);
  setTimeout(scanAndHookOnce, 15000);

  jlog('ready', { msg: 'hooks installed' });
});
