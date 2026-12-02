    const API = "/api";
    const KEY = "adbweb.settings.v1";
    const DEFAULTS = { size: 0, rate: "8M", fps: 60, win: 360, kb: "uhid" };
    let deviceInfo = null;

    const $ = id => document.getElementById(id);

    function setState(on, text, err) {
        const dot = $("dot");
        dot.className = "dot" + (on ? " on" : (err ? " err" : ""));
        $("stateText").textContent = text;
    }
    function setMsg(text, isErr) {
        $("msg").textContent = text || "";
        $("msg").className = "msg" + (isErr ? " err" : "");
    }
    function togglePanel() {
        const p = $("panel");
        const show = p.style.display === "none";
        p.style.display = show ? "block" : "none";
        $("panelBtn").textContent = show ? "收起设置" : "展开设置";
    }

    function loadSettings() {
        let s = DEFAULTS;
        try {
            const raw = localStorage.getItem(KEY);
            if (raw) s = Object.assign({}, DEFAULTS, JSON.parse(raw));
        } catch (e) {}
        $("sizeSel").value = String(s.size);
        $("rateSel").value = s.rate;
        $("fpsSel").value = String(s.fps);
        $("winSel").value = String(s.win);
        $("kbSel").value = s.kb || "uhid";
        updateCfgText();
    }
    function currentSettings() {
        return {
            size: parseInt($("sizeSel").value, 10),
            rate: $("rateSel").value,
            fps: parseInt($("fpsSel").value, 10),
            win: parseInt($("winSel").value, 10),
            kb: $("kbSel").value
        };
    }
    function saveSettings(s) {
        try { localStorage.setItem(KEY, JSON.stringify(s)); } catch (e) {}
        updateCfgText();
    }
    function winHeight(winW) {
        if (deviceInfo && deviceInfo.width > 0) {
            const ratio = deviceInfo.height / deviceInfo.width;
            return Math.round(winW * ratio);
        }
        return Math.round(winW * 2340 / 1080);
    }
    function updateCfgText() {
        const s = currentSettings();
        const h = winHeight(s.win);
        $("winHText").textContent = "按比例约 " + h + "（实际由 scrcpy 自动）";
        $("cfgText").textContent = "当前参数：" + (s.size === 0 ? "原生分辨率" : s.size + "p 上限") +
            " / " + s.rate + " / " + s.fps + "fps / 窗口宽 " + s.win + "（高约 " + h + "）" +
            " / 键盘 " + (s.kb === "uhid" ? "物理键盘" : (s.kb === "sdk" ? "系统注入" : "关闭"));
    }

    async function refreshDevice() {
        setMsg("正在读取设备…");
        try {
            const resp = await fetch(API + "/devices");
            const data = await resp.json();
            const sel = $("deviceSel");
            sel.innerHTML = "";
            if (!data || data.length === 0) {
                const o = document.createElement("option");
                o.value = ""; o.textContent = "未检测到设备";
                sel.appendChild(o);
                $("devInfo").textContent = "adb 没读到设备：检查数据线、USB 调试授权。";
                setMsg("");
                return;
            }
            data.forEach(d => {
                const o = document.createElement("option");
                o.value = d.serial;
                o.textContent = d.serial + (d.state === "device" ? "" : "  [" + d.state + "]");
                sel.appendChild(o);
            });
            setMsg("已读取 " + data.length + " 台设备");
            await onDeviceChange();
        } catch (err) {
            setMsg("读取设备失败：" + err, true);
        }
    }

    async function onDeviceChange() {
        const dev = $("deviceSel").value;
        if (!dev) return;
        try {
            const resp = await fetch(API + "/deviceinfo?device=" + encodeURIComponent(dev));
            deviceInfo = await resp.json();
        } catch (e) {
            deviceInfo = null;
        }
        if (!deviceInfo || !deviceInfo.ok) {
            $("devInfo").textContent = "读取手机参数失败，可以直接开始投屏。";
            updateCfgText();
            return;
        }
        const s = deviceInfo.suggest || {};
        $("devInfo").innerHTML =
            "设备 <b>" + (deviceInfo.model || "未知型号") + "</b> / Android " + deviceInfo.sdk +
            " / 分辨率 <b>" + deviceInfo.width + "×" + deviceInfo.height + "</b>（原生 " + deviceInfo.nativeWidth + "×" + deviceInfo.nativeHeight + "）" +
            " / dpi " + deviceInfo.density +
            "<br>推荐：<b>" + (s.size === 0 ? "原生分辨率" : s.size + "p") + "</b> / <b>" + s.bitRate + "</b> / <b>" + s.fps + "fps</b> / 窗口 <b>" + s.windowWidth + "×" + s.windowHeight + "</b>";
        updateCfgText();
    }

    function autoTune() {
        if (!deviceInfo || !deviceInfo.ok) {
            setMsg("先刷新设备，读不到参数就没法自动设置", true);
            return;
        }
        const s = deviceInfo.suggest;
        $("sizeSel").value = String(s.size);
        $("rateSel").value = s.bitRate;
        $("fpsSel").value = String(s.fps);
        $("winSel").value = String(s.windowWidth);
        saveSettings(currentSettings());
        setMsg("已按设备性能设置：原生 " + s.bitRate + " / " + s.fps + "fps，点开始投屏生效");
        if ($("panel").style.display === "none") togglePanel();
    }

    function resetSettings() {
        saveSettings(Object.assign({}, DEFAULTS));
        $("sizeSel").value = "0";
        $("rateSel").value = DEFAULTS.rate;
        $("fpsSel").value = String(DEFAULTS.fps);
        $("winSel").value = String(DEFAULTS.win);
        $("kbSel").value = DEFAULTS.kb;
        setMsg("已恢复默认设置");
    }

    async function startPlay() {
        const dev = $("deviceSel").value;
        if (!dev) { setMsg("请先刷新并选择设备", true); return; }
        const s = currentSettings();
        saveSettings(s);

        const qs = "device=" + encodeURIComponent(dev) +
            "&size=" + s.size + "&width=" + s.win +
            "&bitrate=" + encodeURIComponent(s.rate) + "&fps=" + s.fps +
            "&keyboard=" + s.kb;
        setMsg("正在启动 scrcpy…");
        try {
            const resp = await fetch(API + "/start?" + qs);
            const r = await resp.json();
            if (!r.ok) {
                setMsg(r.msg || "启动失败", true);
                setState(false, "未运行", true);
                return;
            }
            setState(true, "投屏中 pid=" + r.pid);
            setMsg("已启动：" + (r.size === "native" ? "原生分辨率" : r.size + "p") + " / " + r.bitRate + " / " + r.fps + "fps / " + r.window);
        } catch (err) {
            setMsg("启动失败：" + err, true);
        }
    }

    async function applySettings() {
        saveSettings(currentSettings());
        const dev = $("deviceSel").value;
        if (!dev) { setMsg("设置已保存，选好设备后再开始", true); return; }
        await startPlay();
    }

    async function stopPlay() {
        try {
            await fetch(API + "/stop");
            setState(false, "未运行");
            setMsg("已停止");
        } catch (err) {
            setMsg("停止失败：" + err, true);
        }
    }

    async function poll() {
        try {
            const resp = await fetch(API + "/status");
            const r = await resp.json();
            if (r.running) {
                setState(true, "投屏中 pid=" + r.pid);
            } else if ($("dot").className.indexOf("on") >= 0) {
                setState(false, "已结束");
            }
        } catch (e) {
            setState(false, "服务连接异常", true);
        }
    }

    $("winSel").addEventListener("change", () => { const s = currentSettings(); saveSettings(s); });
    $("kbSel").addEventListener("change", () => { const s = currentSettings(); saveSettings(s); });
    $("sizeSel").addEventListener("change", () => updateCfgText());
    $("rateSel").addEventListener("change", () => updateCfgText());
    $("fpsSel").addEventListener("change", () => updateCfgText());

    loadSettings();
    refreshDevice();
    setInterval(poll, 3000);
