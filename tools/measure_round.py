#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""在本机 App（app.wannianli）上抓黄历页并与官方截图做分区 MAE 对照。

防呆：
- 先 force-stop 官方 App（cn.etouch.ecalendar）与并行会话的 tabfix 包；
- 启动本机 App、切到黄历 Tab；
- 校验前台包名必须是 app.wannianli，且 dump 里没有 resource-id（本机是 Compose，
  官方是 View 体系必带 id）——否则报错而不是给出假数据。
"""
import os
import subprocess
import sys
import time

ADB = os.environ.get("ADB", r"C:\Users\fmm_3\AppData\Local\Android\Sdk\platform-tools\adb.exe")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(ROOT, "work", "shots")
APK = os.path.join(ROOT, "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from device_capture import load  # noqa: E402
from PIL import Image  # noqa: E402

REGIONS = {
    "topbar": (0, 0, 1260, 308),
    "date+lunar": (0, 308, 1260, 720),
    "yiji": (0, 720, 1260, 1110),
    "audio": (0, 1110, 1260, 1300),
    "huangdi+quad": (0, 1300, 1260, 1660),
    "compass": (0, 1660, 1260, 1930),
    "detail3col": (0, 1930, 1260, 2500),
}


SERIAL = os.environ.get("ADB_SERIAL", "")


def run(*a, timeout=180):
    base = [ADB] + (["-s", SERIAL] if SERIAL else []) + list(a)
    return subprocess.run(base, capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def focus_pkg():
    r = run("shell", "dumpsys", "window")
    for line in (r.stdout or "").splitlines():
        if "mCurrentFocus" in line and "Window{" in line:
            part = line.split("Window{", 1)[1]
            if " " in part:
                win = part.split(" ", 1)[1]
                if "/" in win:
                    pkg = win.split("/")[0].strip()
                    return pkg.split(" ")[-1]
    return ""


def dump(tag):
    dev = f"/sdcard/{tag}.xml"
    local = os.path.join(SHOTS, f"{tag}.xml")
    for _ in range(8):
        run("shell", "rm", "-f", dev)
        if os.path.exists(local):
            os.remove(local)
        r = run("shell", "uiautomator", "dump", "--compressed", dev)
        if "dumped" in (r.stdout + r.stderr):
            run("pull", dev, local)
            if os.path.exists(local):
                try:
                    return load(local)
                except Exception:
                    pass
        time.sleep(0.9)
    return []


def capture(tag, install=False):
    if install:
        run("shell", "am", "force-stop", "app.wannianli")
        r = run("install", "-r", "-d", APK, timeout=300)
        print("[install]", "ok" if "Success" in (r.stdout + r.stderr) else (r.stdout + r.stderr)[-200:])
    for pkg in ("cn.etouch.ecalendar", "app.wannianli.tabfix", "com.vivo.pcsuite"):
        run("shell", "am", "force-stop", pkg)
    run("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.8)
    run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
    time.sleep(2.5)
    nodes = []
    for _ in range(4):
        if focus_pkg() != "app.wannianli":
            run("shell", "am", "force-stop", "com.vivo.pcsuite")
            run("shell", "am", "start", "-n", "app.wannianli/.MainActivity")
            time.sleep(2.0)
        nodes = dump(f"{tag}_nav")
        if any(n["text"] == "黄帝纪元四千七百二十三年" for n in nodes):
            break
        run("shell", "input", "tap", "472", "2650")
        time.sleep(2.2)
    # 滚回顶部（其它会话/上次操作可能把页面滚下去了）
    for _ in range(2):
        run("shell", "input", "swipe", "630", "900", "630", "2300", "250")
        time.sleep(0.8)
    nodes = dump(f"{tag}_top") or nodes
    # 确保日期回到「今天」（其它会话/上次操作可能改了日期）
    import datetime
    today_str = "%d年%02d月%02d日" % (datetime.date.today().year, datetime.date.today().month, datetime.date.today().day)
    for _ in range(3):
        if any(n["text"] == today_str for n in nodes):
            break
        jin = [n for n in nodes if n["desc"] == "回到今天"]
        if not jin:
            break
        b = jin[0]["bounds"]
        run("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
        time.sleep(1.8)
        nodes = dump(f"{tag}_today")
    run("shell", "screencap", "-p", f"/sdcard/{tag}.png")
    run("pull", f"/sdcard/{tag}.png", os.path.join(SHOTS, f"{tag}.png"))
    nodes = dump(tag)
    return nodes


def measure(orig_png, ours_png):
    a = Image.open(orig_png).convert("RGB")
    b = Image.open(ours_png).convert("RGB")
    pa, pb = a.load(), b.load()
    out = {}
    tot = tn = 0
    for name, (x0, y0, x1, y1) in REGIONS.items():
        s = n = 0
        for y in range(y0, y1, 2):
            for x in range(x0, x1, 4):
                ca, cb = pa[x, y], pb[x, y]
                s += abs(ca[0] - cb[0]) + abs(ca[1] - cb[1]) + abs(ca[2] - cb[2])
                n += 1
        out[name] = s / n
        tot += s
        tn += n
    out["TOTAL"] = tot / tn
    return out


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "almanac"
    tag = sys.argv[2] if len(sys.argv) > 2 else "m1"
    install = "--install" in sys.argv
    nodes = capture(tag, install=install)
    rids = sum(1 for n in nodes if n["rid"])
    pkg = focus_pkg()
    ok = (pkg == "app.wannianli") and rids == 0 and any(
        n["text"] == "黄帝纪元四千七百二十三年" for n in nodes)
    print(f"[capture] focus={pkg} rids={rids} texts={len(nodes)} -> {'OK' if ok else 'INVALID'}")
    if not ok:
        print("!! 抓到的不是本机黄历页，测量结果无效")
        sys.exit(2)
    if mode == "picker":
        # 打开日期选择器并校验
        run("shell", "input", "tap", "600", "350")
        time.sleep(2.5)
        pnodes = dump(f"{tag}_picker")
        pkg = focus_pkg()
        pok = (pkg == "app.wannianli") and any(n["text"] == "选择日期" for n in pnodes) \
            and any(n["text"] == "回到今天" for n in pnodes)
        run("shell", "screencap", "-p", f"/sdcard/{tag}_picker.png")
        run("pull", f"/sdcard/{tag}_picker.png", os.path.join(SHOTS, f"{tag}_picker.png"))
        print(f"[picker] focus={pkg} -> {'OK' if pok else 'INVALID'}")
        if not pok:
            sys.exit(2)
        a = Image.open(os.path.join(SHOTS, "orig_picker.png")).convert("RGB")
        b = Image.open(os.path.join(SHOTS, f"{tag}_picker.png")).convert("RGB")
        pa, pb = a.load(), b.load()
        regions = {"header": (0, 1303, 1260, 1512), "seg": (53, 1513, 1207, 1650),
                   "card": (53, 1699, 1207, 2431), "actions": (53, 2431, 1207, 2690),
                   "wheel-year": (165, 1890, 475, 2431), "wheel-month": (475, 1890, 785, 2431),
                   "wheel-day": (785, 1890, 1095, 2431)}
        tot = tn = 0
        for name, (x0, y0, x1, y1) in regions.items():
            s = n = 0
            for y in range(y0, y1, 2):
                for x in range(x0, x1, 2):
                    ca, cb = pa[x, y], pb[x, y]
                    s += abs(ca[0] - cb[0]) + abs(ca[1] - cb[1]) + abs(ca[2] - cb[2])
                    n += 1
            print(f"{name:12s} MAE={s/n:6.2f}")
            tot += s
            tn += n
        print(f"{'TOTAL':12s} MAE={tot/tn:6.2f}")
        sys.exit(0)
    res = measure(os.path.join(SHOTS, "orig_almanac.png"), os.path.join(SHOTS, f"{tag}.png"))
    for k, v in res.items():
        print(f"{k:16s} MAE={v:6.2f}")
