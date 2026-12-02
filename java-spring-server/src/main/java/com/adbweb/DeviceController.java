package com.adbweb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 设备列表：直接调用本机 adb devices，不再依赖 Python 服务。
 */
@RestController
@RequestMapping("/api")
public class DeviceController {

    /** adb.exe 路径，换电脑就改这一行 */
    private static final String DEFAULT_ADB = "D:\\投屏\\adb\\adb.exe";

    /** 可选覆盖（一般留空，走上面的默认值） */
    @Value("${adb.path:}")
    private String adbPathFromConfig;

    private String adbPath() {
        return (adbPathFromConfig == null || adbPathFromConfig.isBlank())
                ? DEFAULT_ADB : adbPathFromConfig;
    }

    @GetMapping("/devices")
    public List<Map<String, String>> devices() {
        List<Map<String, String>> list = new ArrayList<>();
        try {
            Process p = new ProcessBuilder(adbPath(), "devices")
                    .redirectErrorStream(true)
                    .start();

            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                boolean header = true;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (header) {
                        header = false;
                        continue;
                    }
                    if (line.isEmpty()) {
                        continue;
                    }
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 2) {
                        Map<String, String> item = new LinkedHashMap<>();
                        item.put("serial", parts[0]);
                        item.put("state", parts[1]);
                        list.add(item);
                    }
                }
            }
            p.waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            System.err.println("[devices] adb 调用失败: " + e.getMessage());
        }
        return list;
    }
}
