package com.adbweb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 投屏控制：Java 直接拉起 scrcpy 子进程，画面由 scrcpy 自己的窗口显示。
 * size=0 表示按手机原生分辨率输出（最清晰）。
 */
@RestController
@RequestMapping("/api")
public class ScrcpyController {

    private static final String DEFAULT_ADB = "D:\\投屏\\adb\\adb.exe";
    private static final String DEFAULT_SCRCPY = "D:\\投屏\\adb\\scrcpy\\scrcpy.exe";

    @Value("${scrcpy.path:}")
    private String scrcpyPathFromConfig;

    @Value("${adb.path:}")
    private String adbPathFromConfig;

    @Value("${scrcpy.default-size:0}")
    private int defaultSize;

    @Value("${scrcpy.default-width:480}")
    private int defaultWidth;

    @Value("${scrcpy.default-height:1040}")
    private int defaultHeight;

    @Value("${scrcpy.bit-rate:8M}")
    private String defaultBitRate;

    @Value("${scrcpy.max-fps:30}")
    private int defaultMaxFps;

    @Value("${scrcpy.no-audio:true}")
    private boolean noAudio;

    @Value("${scrcpy.keyboard:uhid}")
    private String defaultKeyboard;

    private volatile Process scrcpyProcess;

    private String scrcpyPath() {
        return blank(scrcpyPathFromConfig) ? DEFAULT_SCRCPY : scrcpyPathFromConfig;
    }

    private String adbPath() {
        return blank(adbPathFromConfig) ? DEFAULT_ADB : adbPathFromConfig;
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private File logFile() {
        return new File(System.getProperty("user.dir"), "logs/scrcpy.log");
    }

    /** 读手机参数，给前端做“自动按设备性能”用 */
    @GetMapping("/deviceinfo")
    public Map<String, Object> deviceInfo(@RequestParam String device) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (blank(device)) {
            r.put("ok", false);
            r.put("msg", "缺少 device 参数");
            return r;
        }
        int nativeW = 0;
        int nativeH = 0;
        int overrideW = 0;
        int overrideH = 0;
        int density = 0;
        int sdk = 0;
        String model = "";

        String wmSize = adbShell(device, "wm", "size");
        for (String line : wmSize.split("\\r?\\n")) {
            String l = line.trim();
            if (l.startsWith("Physical size:")) {
                int[] wh = parseWxH(l.substring("Physical size:".length()));
                nativeW = wh[0];
                nativeH = wh[1];
            } else if (l.startsWith("Override size:")) {
                int[] wh = parseWxH(l.substring("Override size:".length()));
                overrideW = wh[0];
                overrideH = wh[1];
            }
        }

        String wmDensity = adbShell(device, "wm", "density");
        for (String line : wmDensity.split("\\r?\\n")) {
            String l = line.trim();
            if (l.startsWith("Physical density:")) {
                density = parseIntSafe(l.substring("Physical density:".length()).trim());
            }
        }

        sdk = parseIntSafe(adbShell(device, "getprop", "ro.build.version.sdk").trim());
        model = adbShell(device, "getprop", "ro.product.model").trim();
        if (model.isEmpty()) {
            model = adbShell(device, "getprop", "ro.product.vendor.model").trim();
        }

        int showW = overrideW > 0 ? overrideW : nativeW;
        int showH = overrideH > 0 ? overrideH : nativeH;
        String peakRefresh = adbShell(device, "settings", "get", "system", "peak_refresh_rate").trim();

        r.put("ok", nativeW > 0);
        r.put("model", model);
        r.put("sdk", sdk);
        r.put("density", density);
        r.put("nativeWidth", nativeW);
        r.put("nativeHeight", nativeH);
        r.put("width", showW);
        r.put("height", showH);
        r.put("peakRefreshRate", peakRefresh);
        r.put("suggest", suggest(showW, showH, sdk, peakRefresh));
        return r;
    }

    /** 按设备规格给出建议参数 */
    private Map<String, Object> suggest(int w, int h, int sdk, String peakRefresh) {
        int longSide = Math.max(w, h);
        int size;
        String bitRate;
        int fps;

        if (longSide >= 2000) {
            size = 1440;
            bitRate = "12M";
            fps = 60;
        } else if (longSide >= 1400) {
            size = 0;
            bitRate = "10M";
            fps = 60;
        } else if (longSide >= 1000) {
            size = 0;
            bitRate = "8M";
            fps = 60;
        } else {
            size = 0;
            bitRate = "5M";
            fps = 30;
        }
        if (sdk > 0 && sdk < 24) {
            fps = Math.min(fps, 30);
        }

        double refresh = 0;
        try {
            if (!peakRefresh.isEmpty() && !"null".equals(peakRefresh)) {
                refresh = Double.parseDouble(peakRefresh);
            }
        } catch (Exception ignored) {
        }
        if (refresh > 0 && refresh < 50) {
            fps = 30;
        }

        int winW = 360;
        int winH = w > 0 ? (int) Math.round(winW * (double) h / w) : 780;

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("size", size);
        s.put("bitRate", bitRate);
        s.put("fps", fps);
        s.put("windowWidth", winW);
        s.put("windowHeight", winH);
        return s;
    }

    private int[] parseWxH(String s) {
        int[] out = {0, 0};
        String t = s.trim();
        int x = t.indexOf('x');
        if (x <= 0) {
            return out;
        }
        out[0] = parseIntSafe(t.substring(0, x).trim());
        out[1] = parseIntSafe(t.substring(x + 1).trim());
        return out;
    }

    private int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private String adbShell(String device, String... args) {
        List<String> cmd = new ArrayList<>();
        cmd.add(adbPath());
        cmd.add("-s");
        cmd.add(device);
        cmd.add("shell");
        for (String a : args) {
            cmd.add(a);
        }
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            p.waitFor(6, TimeUnit.SECONDS);
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    @GetMapping("/start")
    public Map<String, Object> start(@RequestParam String device,
                                     @RequestParam(required = false) Integer size,
                                     @RequestParam(required = false) Integer width,
                                     @RequestParam(required = false) Integer height,
                                     @RequestParam(required = false) String bitrate,
                                     @RequestParam(required = false) Integer fps,
                                     @RequestParam(required = false) String keyboard) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (blank(device)) {
            result.put("ok", false);
            result.put("msg", "缺少 device 参数");
            return result;
        }

        String rate = blank(bitrate) ? defaultBitRate : bitrate.trim();
        if (!rate.matches("\\d+(\\.\\d+)?[MKGmk]")) {
            rate = defaultBitRate;
        }

        stopProcess();

        int m = size != null ? size : defaultSize;
        int w = width != null && width > 0 ? width : defaultWidth;
        int f = fps != null && fps > 0 ? fps : defaultMaxFps;

        List<String> cmd = new ArrayList<>();
        cmd.add(scrcpyPath());
        cmd.add("-s");
        cmd.add(device);
        if (m > 0) {
            cmd.add("-m");
            cmd.add(String.valueOf(m));
        }
        cmd.add("-b");
        cmd.add(rate);
        cmd.add("--max-fps");
        cmd.add(String.valueOf(f));
        // 只给宽度，高度由 scrcpy 按手机屏幕比例自己算，窗口永远不会超出屏幕
        cmd.add("--window-width");
        cmd.add(String.valueOf(w));

        // 键盘：uhid 模拟物理键盘，中文能走手机输入法；sdk 只能注入 ASCII；disabled 关闭
        String kb = blank(keyboard) ? defaultKeyboard : keyboard.trim();
        if (!kb.matches("uhid|sdk|disabled")) {
            kb = "uhid";
        }
        cmd.add("--keyboard=" + kb);
        if (noAudio) {
            cmd.add("--no-audio");
        }

        File log = logFile();
        File logDir = log.getParentFile();
        if (logDir != null && !logDir.exists()) {
            logDir.mkdirs();
        }

        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            File exe = new File(scrcpyPath());
            if (exe.getParentFile() != null) {
                pb.directory(exe.getParentFile());
            }
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log));

            // 连续快速重启时，手机端旧服务/端口可能还没释放，scrcpy 会报 Server connection failed，
            // 这里最多重试 3 次，失败之间等一会儿让端口回收。
            Process p = null;
            int exitCode = -1;
            for (int attempt = 1; attempt <= 3; attempt++) {
                p = pb.start();
                Thread.sleep(700);
                if (p.isAlive()) {
                    break;
                }
                exitCode = p.exitValue();
                p = null;
                if (attempt < 3) {
                    Thread.sleep(1200);
                }
            }
            if (p == null) {
                result.put("ok", false);
                result.put("msg", "scrcpy 连续 3 次启动失败 (code=" + exitCode + ")，请稍等几秒再点开始；详情见日志：" + log.getAbsolutePath());
                return result;
            }
            scrcpyProcess = p;

            result.put("ok", true);
            result.put("pid", scrcpyProcess.pid());
            result.put("size", m > 0 ? m : "native");
            result.put("bitRate", rate);
            result.put("fps", f);
            result.put("window", "宽 " + w + "（高度自动）");
            result.put("keyboard", kb);
            result.put("cmd", String.join(" ", cmd));
            return result;
        } catch (Exception e) {
            result.put("ok", false);
            result.put("msg", "启动失败：" + e.getMessage() + "（请确认 scrcpy 路径：" + scrcpyPath() + "）");
            return result;
        }
    }

    @GetMapping("/stop")
    public Map<String, Object> stop() {
        boolean had = scrcpyProcess != null && scrcpyProcess.isAlive();
        stopProcess();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", true);
        result.put("stopped", had);
        return result;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        boolean alive = scrcpyProcess != null && scrcpyProcess.isAlive();
        result.put("running", alive);
        result.put("pid", alive ? scrcpyProcess.pid() : -1);
        return result;
    }

    private void stopProcess() {
        Process p = scrcpyProcess;
        if (p == null) {
            return;
        }
        try {
            p.destroy();
            if (!p.waitFor(2, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                p.waitFor(2, TimeUnit.SECONDS);
            }
        } catch (Exception ignored) {
            p.destroyForcibly();
        } finally {
            scrcpyProcess = null;
        }
    }
}
