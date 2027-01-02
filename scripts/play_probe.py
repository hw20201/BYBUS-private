"""Black-box Play update on the GitHub-hosted, disposable, account-free emulator."""
import json
import os
from pathlib import Path
import re
import subprocess
import threading
import time
import xml.etree.ElementTree as ET

from play_probe_install import GAME, KNOWN

HOST = "io.github.gravere.bybus"
HOME = f"/data/user/0/{HOST}"
WORK = f"{HOME}/files/container-workspace"
STAGE = f"{HOME}/files/game-package-update/current"
PROFILE = f"{HOME}/virtual/data/user/0/{GAME}"
OUT = Path("evidence")
START = time.monotonic()
REPORT = {"launcher_build": 473, "events": []}


def save():
    (OUT / "result.json").write_text(json.dumps(REPORT, ensure_ascii=False, indent=2))


def note(message):
    print(round(time.monotonic() - START, 1), message, flush=True)
    REPORT["events"].append([round(time.monotonic() - START, 1), message])
    save()


def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def adb(*args, timeout=35, check=True):
    cmd = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                         timeout=timeout, check=check)
    return cmd.stdout.decode(errors="replace").strip()


def sh(command, timeout=35, check=True):
    return adb("shell", command, timeout=timeout, check=check)


def shot(name):
    result = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=25)
    if result.stdout.startswith(b"\x89PNG"):
        (OUT / (name + ".png")).write_bytes(result.stdout)


def ui():
    for _ in range(3):
        try:
            raw = adb("exec-out", "uiautomator", "dump", "/dev/tty", check=False, timeout=24)
            if "<hierarchy" not in raw or "</hierarchy>" not in raw:
                continue
            root = ET.fromstring(raw[raw.index("<hierarchy"):raw.index("</hierarchy>")+12])
            labels = {}
            for node in root.iter("node"):
                if node.get("package") != HOST:
                    continue
                x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds", "")))
                if x1 >= x2 or y1 >= y2:
                    continue
                for key in ("text", "content-desc"):
                    for value in node.get(key, "").splitlines():
                        label = value.strip()
                        if label and not re.search(r"(?i)https?:|token|password|cookie|authorization", label):
                            labels[label] = ((x1+x2)//2, (y1+y2)//2)
            return labels
        except (ET.ParseError, subprocess.TimeoutExpired):
            time.sleep(1)
    return {}


def log_labels(tree):
    note("Visible: " + " | ".join(label[:85] for label in tree if re.search("[\u4e00-\u9fff]", label)
                               or re.fullmatch(r"[0-9.]+", label))[:900])


def tap(tree, name):
    x, y = tree[name]
    require(0 < x < 720 and 0 < y < 1800, "Target off screen")
    note("Tap " + name)
    sh(f"input tap {x} {y}")
    time.sleep(1.1)


def find(*targets, scroll=False, limit=10):
    for i in range(limit):
        tree = ui()
        if i in [0, 3, limit-1]:
            log_labels(tree)
        skip = next((s for s in ("关闭新手教程", "跳过开屏动画", "跳过引导") if s in tree), None)
        if skip:
            tap(tree, skip)
            continue
        for name in targets:
            if name in tree:
                return tree, name
        if scroll and tree:
            sh("input swipe 345 1350 345 805 520")
        time.sleep(1.1)
    raise RuntimeError("UI target unavailable: " + targets[0])


def open_panel():
    sh(f"am start -W -n {HOST}/com.example.limbuszhcn.MainActivity", timeout=90)
    time.sleep(3)
    tree, name = find("更新与副本", "游戏更新与副本", "更新游戏", limit=14)
    shot("home")
    tap(tree, name)


def state():
    props = sh(f"cat {WORK}/container-state.properties 2>/dev/null", check=False)
    return dict(line.split("=", 1) for line in props.splitlines() if "=" in line and not line.startswith("#"))


def hashes(paths):
    result = {}
    for name, path in paths.items():
        digest = sh("sha256sum '" + path + "'", timeout=240).split()[0]
        require(re.fullmatch("[a-f0-9]{64}", digest), "Invalid SHA-256")
        result[name] = digest
    return result


def active(code):
    props = state()
    require(props.get("source") == "independent" and props["versionCode"] == code and
            props["importedSplits"] == "3", "Wrong active game")
    generation = props["generation"]
    require(re.fullmatch("[a-f0-9-]{36}", generation), "Invalid snapshot id")
    paths = {}
    for i in range(3):
        filename = props[f"entry.{i}"]
        require(re.fullmatch("[a-zA-Z0-9_.-]+\\.apk", filename), "Invalid split entry")
        paths[props[f"split.{i}"] or "base"] = f"{WORK}/imports/{generation}/splits/{filename}"
    return hashes(paths)


def desktop():
    info = sh("dumpsys package " + GAME)
    code = re.search(r"versionCode=(\d+)", info)[1]
    paths = {}
    for line in sh("pm path " + GAME).splitlines():
        path = line.removeprefix("package:")
        require(path.startswith("/data/app/") and path.endswith(".apk") and "'" not in path, "Unknown package path")
        paths[Path(path).stem.removeprefix("split_")] = path
    return dict(code=code, sha256=hashes(paths))


def markers(create=False):
    # Two synthetic markers in VirtualApp's empty game profile. No login or real save data.
    if create:
        if sh(f"test -d {PROFILE} && echo yes", check=False) != "yes":
            note("VirtualApp profile not created yet; using disposable host files for markers")
            REPORT["marker_scope"] = "host"
        else:
            REPORT["marker_scope"] = "virtual-game"
    profile = PROFILE if REPORT["marker_scope"] == "virtual-game" else HOME + "/files/probe473"
    names = {"files": f"{profile}/files", "resource": f"{profile}/files/UnityCache/Shared"}
    if create:
        uid = sh(f"stat -c %u {HOME}")
        require(uid.isdigit() and int(uid) >= 10000, "No app UID")
        for subdir in ("", "files", "files/UnityCache", "files/UnityCache/Shared"):
            p = f"{profile}/{subdir}"
            sh(f"if [ ! -d {p} ]; then mkdir {p} && chown {uid}:{uid} {p}; fi")
        for label, path in names.items():
            p = path + "/probe473.bin"
            sh(f"test ! -e {p} && dd if=/dev/urandom of={p} bs=65536 count=4 2>/dev/null && chown {uid}:{uid} {p}")
    return hashes({k: v+"/probe473.bin" for k, v in names.items()})


def traffic():
    return {name:int(value) for name, value in re.findall(r"\b(eth\d+|wlan\d+|rmnet\d+):\s*(\d+)", sh("cat /proc/net/dev"))}


def monitor(stop, sizes):
    while not stop.is_set():
        try:
            entries = sh(f"stat -c '%n %s' {STAGE}/play-*.tmp {STAGE}/part-*.apk 2>/dev/null", check=False)
            for name, size in re.findall(r"/((?:play|part)-[0-2]\.(?:tmp|apk)) (\d+)", entries):
                sizes[name] = max(sizes.get(name, 0), int(size))
        except subprocess.SubprocessError:
            break
        stop.wait(.22)


def update(code):
    # Reopen at the top after sync, and verify that selection survived process death.
    sh("am force-stop " + HOST)
    open_panel()
    require(state().get("versionCode") == code, "Copy lost after restart")
    for attempt in range(3):
        tree, name = find("检查 Google Play 更新", limit=12)
        shot("02-before-check")
        tap(tree, name)
        deadline = time.monotonic()+145
        while time.monotonic() < deadline:
            tree = ui()
            if "下载并更新独立副本" in tree:
                break
            if any("检查失败" in t or "暂无更高版本" in t or "暂未提供" in t for t in tree):
                log_labels(tree)
                shot(f"check-attempt-{attempt+1}")
                break
            time.sleep(2)
        if "下载并更新独立副本" in tree:
            break
        if attempt < 2:
            time.sleep(15)
    log_labels(tree)
    require("下载并更新独立副本" in tree, "No Google Play offer from the app")
    shot("03-play-offer")
    REPORT["offer"] = [t for t in tree if "预计下载" in t or "→" in t]
    require(any("增量更新" in t for t in REPORT["offer"]), "Refusing a full download")
    before = traffic()
    stop = threading.Event()
    sizes = {}
    observer = threading.Thread(target=monitor, args=(stop, sizes), daemon=True)
    observer.start()
    REPORT["confirmed_import"] = False
    start = time.monotonic()
    try:
        tap(tree, "下载并更新独立副本")
        shot("04-downloading")
        last_log = 0
        while time.monotonic() < start + 760:
            props = state()
            if props.get("source") == "independent" and props.get("versionCode") != code:
                note("Active copy switched to " + props["versionCode"])
                REPORT["seconds_to_switch"] = round(time.monotonic() - start, 2)
                return props["versionCode"]
            tree = ui()
            if time.monotonic() > last_log+18:
                log_labels(tree)
                note("Peak observed staging sizes " + str(dict(sizes)))
                last_log = time.monotonic()
            if "退出游戏并更新独立副本" in tree:
                shot("05-review")
                REPORT["confirmed_import"] = True
                tap(tree, "退出游戏并更新独立副本")
            if any(("失败" in t or "空间不足" in t or "请重新检查" in t) and "检查 Google" not in t for t in tree):
                log_labels(tree)
                if "检查 Google Play 更新" in tree or "下载并更新独立副本" in tree:
                    raise RuntimeError("Update error in launcher")
            time.sleep(1)
        raise RuntimeError("Independent copy did not switch")
    finally:
        stop.set()
        observer.join(5)
        REPORT["staging_peaks"] = dict(sizes)
        REPORT["device_rx_delta"] = {k:v-before[k] for k,v in traffic().items() if k in before}
        save()


def launch():
    tree, name = find("启动游戏", "更新游戏", limit=6)
    if name != "启动游戏":
        note("Launch button replaced by update action; launch not attempted")
        return
    tap(tree, name)
    end = time.monotonic()+210
    first = None
    while time.monotonic() < end:
        resumed = sh("dumpsys activity activities | grep -E 'topResumedActivity=|mResumedActivity:'", check=False)
        now = time.monotonic()
        if "AppSealingAlertDialog" in resumed:
            note("Game displayed a security alert; stopping")
            break
        if HOST + "/" in resumed and "ShadowActivity" in resumed:
            if first is None:
                first = now
                note("Container activity foreground")
            REPORT["foreground_seconds"] = round(now-first, 1)
            if now-first >= 30:
                break
        elif first is not None:
            note("Game activity left foreground")
            break
        elif int(end-now) % 12 < 2:
            tree = ui()
            log_labels(tree)
            if "查看失败原因" in tree:
                tap(tree, "查看失败原因")
                log_labels(ui())
                break
        time.sleep(1)
    shot("09-launch")
    note("Launch observation complete")


def main():
    code = json.loads((OUT/"source.json").read_text())["code"]
    REPORT["old"] = code
    REPORT["sdk"] = sh("getprop ro.build.version.sdk")
    REPORT["build"] = re.search(r"versionCode=(\d+)", sh("dumpsys package " + HOST))[1]
    require(REPORT["sdk"] == "35" and REPORT["build"] == "473", "Unexpected build")
    note("Checking desktop version and all installed splits")
    REPORT["desktop_before"] = desktop()
    require(REPORT["desktop_before"] == dict(code=code, sha256=KNOWN[code]), "Desktop differs from source")
    open_panel()
    tree, name = find("从桌面创建副本", "独立副本", scroll=True)
    shot("00-desktop")
    tap(tree, name)
    tree, name = find("确认同步", limit=5)
    shot("01-sync")
    tap(tree, name)
    end = time.monotonic()+420
    while time.monotonic() < end:
        if state().get("source") == "independent":
            break
        if int(end-time.monotonic()) % 16 < 3:
            tree = ui()
            log_labels(tree)
            if any("失败" in t for t in tree) and "从桌面创建副本" in tree:
                raise RuntimeError("Copy creation failed")
        time.sleep(2)
    if state().get("source") != "independent":
        log_labels(ui())
        raise RuntimeError("No active independent copy after import")
    REPORT["copy_before"] = active(code)
    require(REPORT["copy_before"] == KNOWN[code], "Copy does not match original")
    note("Verified independent copy against all original splits")
    REPORT["markers_before"] = markers(True)
    note("Saved synthetic profile and UnityCache marker hashes")
    target = update(code)
    REPORT["new"] = target
    time.sleep(5)
    shot("06-updated")
    log_labels(ui())
    REPORT["copy_after"] = active(target)
    REPORT["markers_after"] = markers()
    REPORT["desktop_after"] = desktop()
    note("Read back copy, desktop and markers")
    require(int(target)>int(code) and REPORT["copy_after"] == KNOWN.get(target), "Check target against full release")
    require(REPORT["desktop_after"] == REPORT["desktop_before"], "Desktop changed")
    require(REPORT["markers_after"] == REPORT["markers_before"], "Synthetic marker changed")
    sh("am force-stop " + HOST)
    open_panel()
    shot("07-restarted")
    tree, _ = find("当前游戏", "从桌面同步", scroll=True)
    log_labels(tree)
    shot("08-version-comparison")
    require(state().get("versionCode") == target and state().get("source") == "independent", "Update lost on restart")
    REPORT["update_verified"] = True
    note("Verified new game, unchanged desktop, data markers and restart")
    sh("input keyevent 4")
    time.sleep(2)
    launch()


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        note("Stopped: " + (str(error) if isinstance(error, RuntimeError) else type(error).__name__))
        try:
            shot("stopped")
            log_labels(ui())
            props = state()
            REPORT["last_copy"] = {k:props.get(k) for k in ("source", "versionCode", "importedSplits")}
            if "markers_before" in REPORT and not REPORT.get("update_verified"):
                REPORT["desktop_after"] = desktop()
                REPORT["markers_after"] = markers()
                REPORT["copy_after"] = active(props["versionCode"])
        finally:
            save()
        raise
