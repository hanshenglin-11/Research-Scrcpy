import os
import subprocess
import time
from flask import Flask, jsonify, make_response, request, Response

app = Flask(__name__)

# adb.exe 路径：优先用仓库自带的 adb/，找不到再回退到旧机器上的绝对路径
BASE = os.path.dirname(os.path.abspath(__file__))
CANDIDATES = [
    os.path.join(BASE, "..", "adb", "adb.exe"),
    r"D:\投屏\adb\adb.exe",
]
adb_path = next((p for p in CANDIDATES if os.path.exists(p)), CANDIDATES[-1])

@app.before_request
def handle_cors():
    if request.method == "OPTIONS":
        resp = make_response("")
        resp.headers["Access-Control-Allow-Origin"] = "*"
        resp.headers["Access-Control-Allow-Methods"] = "GET,OPTIONS"
        resp.headers["Access-Control-Allow-Headers"] = "*"
        return resp

def get_adb_devices():
    out = subprocess.check_output([adb_path, "devices"], encoding="utf-8")
    lines = out.splitlines()
    devs = []
    for line in lines[1:]:
        line = line.strip()
        if line and "\tdevice" in line:
            devs.append(line.split("\t")[0])
    return devs

@app.route("/devices")
def get_devices():
    try:
        dev_list = get_adb_devices()
    except Exception:
        dev_list = []
    resp = make_response(jsonify(dev_list))
    resp.headers["Access-Control-Allow-Origin"] = "*"
    return resp

@app.route("/start")
def start():
    dev = request.args.get("device")
    if not dev:
        return make_response("no device"), 400
    resp = make_response("ok")
    resp.headers["Access-Control-Allow-Origin"] = "*"
    return resp

@app.route("/stop")
def stop():
    resp = make_response("ok")
    resp.headers["Access-Control-Allow-Origin"] = "*"
    return resp

@app.route("/stream")
def stream():
    dev = request.args.get("device")
    def gen():
        while True:
            try:
                raw = subprocess.check_output([adb_path, "-s", dev, "shell", "screencap", "-p"])
                yield (b'--frame\r\n'
                       b'Content-Type: image/jpeg\r\n\r\n' + raw + b'\r\n')
                time.sleep(0.12)
            except Exception:
                break
    return Response(gen(), mimetype='multipart/x-mixed-replace; boundary=frame')

if __name__ == "__main__":
    app.run(host="127.0.0.1", port=5000, debug=True)
