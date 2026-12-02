# Research-Scrcpy
ADB 手机画面投屏电脑实验项目

## 项目介绍
这个仓库是我个人的技术实验空间，核心围绕 ADB 安卓投屏方向开展研究。
并不是直接复刻 scrcpy 成品工具，而是一边学习底层原理，一边自主编写代码、反复测试。
过程里会尝试各种各样的实现思路，不断踩坑、调试，记录下可行方案和失败的试验。
全部内容都属于自主练习，目标吃透安卓设备通信、ADB 交互、视频画面传输这一整套逻辑。

## 用到的技术栈
- Java：当前主线，Spring Boot 提供接口和页面，直接拉起 scrcpy
- Python：早期 Flask 版实现（screencap 抓帧 + MJPEG 推流），代码留在 python-adb-service/ 作参考
- HTML、CSS、JS：网页控制台界面
- ADB：安卓调试桥，是电脑和手机之间通信的基础
- 后续计划探索：视频编码、画面渲染、按键转发、鼠标控制、低延迟优化等方向

## 适合人群
适合喜欢折腾技术、对安卓投屏感兴趣，愿意自己动手钻研底层流程的爱好者。
不适合想要开箱即用、追求稳定商用投屏工具的用户。

## 风险与说明
本项目属于学习实验性质，代码会频繁改动，功能不稳定，缺少完善的异常容错处理。
在测试代码的时候请多加留意，不要在重要设备上随意运行没有验证过的代码，风险自行承担。

## 交流
如果你也喜欢 ADB、安卓相关技术、投屏开发，欢迎一起交流想法。
发现 bug 或者有新的思路，都可以提交 issue 讨论。

## 仓库结构

```
Research-Scrcpy
├─ java-spring-server/     主程序：Spring Boot + scrcpy，网页控制台在 resources/static/index.html
├─ python-adb-service/     Python + Flask 版（adb screencap 抓帧，HTTP 推 MJPEG），早期方案，留作参考
├─ adb/                    现成工具链：adb.exe、AdbWinApi.dll、AdbWinUsbApi.dll、scrcpy/
├─ docs/使用说明.md         这套投屏的实际使用记录（架构、接口、参数、键盘、排错）
├─ 一键启动.bat             双击启动服务并自动打开网页
└─ 停止投屏.bat             停掉 8080 端口上的服务和所有 scrcpy 窗口
```

## 两套实现

- **Java 版（当前主线）**：Spring Boot 直接拉起 scrcpy 子进程出画面，延迟低，鼠标键盘都能用。
- **Python 版（早期）**：Flask + `adb shell screencap` 抓帧，靠 HTTP 推 MJPEG 流。帧率低、画面容易糊，
  但代码只有几十行，适合拿来理解「怎么把手机画面搬到浏览器」这件事。
  启动方式：`pip install -r python-adb-service/requirements.txt`，然后 `python python-adb-service/app.py`，
  访问 <http://127.0.0.1:5000/devices>。

## 关于 adb/ 目录

里面是 adb 与 scrcpy 的官方发行文件，不算本项目代码，版权归 Google / Genymobile 等原作者，
只是为了克隆下来能直接跑才一并放进来。

路径说明：Java 里 adb / scrcpy 的路径写在 `DeviceController.DEFAULT_ADB` 和
`ScrcpyController.DEFAULT_SCRCPY` 两个常量里（当前指向 `D:\投屏\adb\...`）。
换电脑时改这两行，或在 `application.properties` 里用 `adb.path=` / `scrcpy.path=` 覆盖
（中文路径写进 properties 可能乱码，更推荐直接改常量）。

## 开源协议
MIT License
