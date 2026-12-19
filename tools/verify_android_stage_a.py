import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
from pathlib import Path

APP = "com.app.mrds.stageacheck"
ACTIVITY = APP + "/com.app.mrds.StageACheckActivity"
ROOT = Path("shared/build/android-stage-a")
APK = Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")


def adb(serial, *args, data=None, timeout=40):
    return subprocess.run(
        ["adb", "-s", serial, *map(str, args)],
        input=data,
        stdout=subprocess.PIPE,
        check=True,
        timeout=timeout,
    ).stdout


def shell(serial, *args):
    return adb(serial, "shell", *args).decode(errors="replace").replace("\r", "").strip()


def wait_for(probe, timeout=45, interval=0.25):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        result = probe()
        if result:
            return result
        time.sleep(interval)
    raise TimeoutError("Expected emulator state did not arrive")


def network(serial):
    info = shell(serial, "dumpsys", "connectivity")
    match = re.search(r"Active default network:\s*(\S+)", info)
    if not match:
        raise RuntimeError("Cannot determine emulator network")
    return match[1]


def process(serial):
    return shell(serial, "pidof", APP, "||", "true")


def install(serial):
    assert shell(serial, "getprop", "ro.kernel.qemu") == "1"
    metadata = json.loads(APK.with_name("output-metadata.json").read_text())
    if metadata["applicationId"] != APP:
        raise SystemExit("Build the isolated debug APK with -PverifyAndroidStageA first")
    subprocess.run(["adb", "-s", serial, "uninstall", APP], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    result = adb(serial, "install", "-r", APK, timeout=100).decode()
    assert "Success" in result, result


def start_activity(serial, mode, offline=False):
    args = ["am", "start", "-W", "--activity-single-top", "-n", ACTIVITY, "--es", "mode", mode]
    if offline:
        args += ["--ez", "offline", "true"]
    out = shell(serial, *args)
    assert "Error" not in out, out


def screenshot(serial, out_dir, name):
    data = adb(serial, "exec-out", "screencap", "-p")
    path = out_dir / f"{name}.png"
    path.write_bytes(data)
    return hashlib.sha256(data).hexdigest()


class LogSession:
    def __init__(self, serial, pid):
        self.serial = serial
        self.pid = pid
        assert pid.isdigit(), f"Invalid PID: {pid}"

    def logs(self):
        data = adb(self.serial, "logcat", "-d", "--pid=" + self.pid, "-v", "epoch", "-s", "StageACheck:I").decode(errors="replace")
        return [(float(t), line.strip()) for t, line in re.findall(r"(\d+\.\d+) +.*?StageACheck: ([^\n]+)", data)]

    def event(self, pattern, after=0.0, timeout=45):
        def find():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                m = re.match(pattern, line)
                if m:
                    return ts, m
        return wait_for(find, timeout)

    def bounds(self, name):
        _, m = self.event(name + r" x=(\d+) y=(\d+) w=(\d+)")
        return tuple(map(int, m.groups()))

    def tap(self, coords):
        shell(self.serial, "input", "touchscreen", "tap", str(coords[0]), str(coords[1]))

    def double_tap(self, x, y):
        shell(
            self.serial,
            f"input motionevent DOWN {x} {y} && input motionevent UP {x} {y} && "
            f"sleep 0.08 && input motionevent DOWN {x} {y} && input motionevent UP {x} {y}",
        )


def verify_stage_a1(serial, save):
    assert shell(serial, "cmd", "connectivity", "airplane-mode") == "disabled"
    assert network(serial).isdigit()
    wifi = shell(serial, "settings", "get", "global", "wifi_on")
    data = shell(serial, "settings", "get", "global", "mobile_data")

    adb(serial, "logcat", "-c")
    start_activity(serial, "network")
    s = LogSession(serial, process(serial))
    s.event(r"open mode=network")
    _, m_online = s.event(r"net connected=true kind=(\S+) gen=(\d+)")
    gen0 = int(m_online[2])

    s.tap(s.bounds("btn_discover"))
    _, m_disc = s.event(r"discover ok=true host=(\S+) categories=(\d+) posts=(\d+) article8316=true lines=(\d+)", timeout=90)

    try:
        shell(serial, "cmd", "connectivity", "airplane-mode", "enable")
        shell(serial, "svc", "data", "disable")
        shell(serial, "svc", "wifi", "disable")
        wait_for(lambda: network(serial) in ("none", "null"))
        ts_off, m_off = s.event(r"net connected=false kind=OFFLINE gen=(\d+)", timeout=25)
        gen_off = int(m_off[1])
        assert gen_off > gen0

        shell(serial, "cmd", "connectivity", "airplane-mode", "disable")
        shell(serial, "svc", "wifi", "enable" if wifi == "1" else "disable")
        shell(serial, "svc", "data", "enable" if data == "1" else "disable")
        wait_for(lambda: network(serial).isdigit(), 40)
        _, m_back = s.event(r"net connected=true kind=(\S+) gen=(\d+)", after=ts_off, timeout=25)
        gen_back = int(m_back[2])
        assert gen_back > gen_off
    finally:
        shell(serial, "cmd", "connectivity", "airplane-mode", "disable")
        shell(serial, "svc", "wifi", "enable" if wifi == "1" else "disable")
        shell(serial, "svc", "data", "enable" if data == "1" else "disable")
        wait_for(lambda: network(serial).isdigit(), 40)

    s.tap(s.bounds("btn_stale_recover"))
    _, m_rec = s.event(r"stale_recover ok=true host=(\S+) article8316=true", timeout=90)
    save(
        "stageA1Network",
        pid=s.pid,
        discoveredHost=m_disc[1],
        categories=int(m_disc[2]),
        posts=int(m_disc[3]),
        lines=int(m_disc[4]),
        connectivityGenerations=[gen0, gen_off, gen_back],
        recoveredKind=m_back[1],
        staleRecoveredHost=m_rec[1],
    )


def verify_stage_a2(serial, out_dir, save):
    assert shell(serial, "cmd", "connectivity", "airplane-mode") == "disabled"
    assert network(serial).isdigit()
    wifi = shell(serial, "settings", "get", "global", "wifi_on")
    data = shell(serial, "settings", "get", "global", "mobile_data")

    # 1. Tall image (46368, 800x1736) online + zoom + pan + meminfo + FileKit export
    shell(serial, "am", "force-stop", APP)
    wait_for(lambda: not process(serial), 10)
    adb(serial, "logcat", "-c")
    start_activity(serial, "tall_image")
    t1 = LogSession(serial, process(serial))
    t1.event(r"open mode=tall_image offline=false")
    _, m_ready = t1.event(r"tall_ready w=(\d+) h=(\d+) maxScale=([\d.]+) ready=true", timeout=90)
    img_x, img_y, _ = t1.bounds("image")
    h_initial = screenshot(serial, out_dir, "tall-initial")

    # Double-tap to zoom in and wait for zoomed state + tiles
    t1.double_tap(img_x, img_y)
    ts_zoom, m_zoom = t1.event(r"tall_state scale=([\d.]+) offsetX=(-?\d+) offsetY=(-?\d+) tiles=(\d+) sample=(\d+) javaMb=(\d+) nativeMb=(\d+)")
    if float(m_zoom[1]) <= 1.2:
        t1.double_tap(img_x, img_y)
        ts_zoom, m_zoom = t1.event(r"tall_state scale=([2-9]\d*\.\d+|1\.[3-9]\d*) offsetX=(-?\d+) offsetY=(-?\d+) tiles=(\d+) sample=(\d+) javaMb=(\d+) nativeMb=(\d+)")
    assert float(m_zoom[1]) > 1.2 and int(m_zoom[4]) > 0

    # Pan to top and bottom while zoomed
    shell(serial, "input", "touchscreen", "swipe", str(img_x), str(img_y - 250), str(img_x), str(img_y + 350), "450")
    time.sleep(0.8)
    h_top = screenshot(serial, out_dir, "tall-zoom-top")
    shell(serial, "input", "touchscreen", "swipe", str(img_x), str(img_y + 350), str(img_x), str(img_y - 350), "450")
    _, m_pan = t1.event(r"tall_state scale=([\d.]+) offsetX=(-?\d+) offsetY=(-?\d+) tiles=(\d+) sample=(\d+) javaMb=(\d+) nativeMb=(\d+)", after=ts_zoom)
    time.sleep(0.6)
    h_bottom = screenshot(serial, out_dir, "tall-zoom-bottom")
    assert h_top != h_bottom and h_initial != h_top

    meminfo = shell(serial, "dumpsys", "meminfo", APP)
    pss_match = re.search(r"TOTAL PSS:\s+(\d+)", meminfo)
    total_pss_kb = int(pss_match[1]) if pss_match else None

    t1.tap(t1.bounds("btn_export_img"))
    _, m_fk = t1.event(r"filekit_img ok=true bytes=(\d+) sha256=([0-9a-f]{64}) sourceIntact=true", timeout=30)

    # 2. Cold-start offline tall image rendering from Coil disk cache
    try:
        shell(serial, "cmd", "connectivity", "airplane-mode", "enable")
        shell(serial, "svc", "data", "disable")
        shell(serial, "svc", "wifi", "disable")
        wait_for(lambda: network(serial) in ("none", "null"))
        shell(serial, "am", "force-stop", APP)
        wait_for(lambda: not process(serial), 10)
        start_activity(serial, "tall_image", offline=True)
        t2 = LogSession(serial, process(serial))
        assert t2.pid != t1.pid
        t2.event(r"open mode=tall_image offline=true")
        t2.event(r"tall_offline_cache source=DISK", timeout=25)
        t2.event(r"tall_ready w=800 h=1736 maxScale=([\d.]+) ready=true", timeout=25)
        screenshot(serial, out_dir, "tall-offline")
    finally:
        shell(serial, "cmd", "connectivity", "airplane-mode", "disable")
        shell(serial, "svc", "wifi", "enable" if wifi == "1" else "disable")
        shell(serial, "svc", "data", "enable" if data == "1" else "disable")
        wait_for(lambda: network(serial).isdigit(), 40)

    save(
        "stageA2TallImage",
        onlinePid=t1.pid,
        offlinePid=t2.pid,
        width=int(m_ready[1]),
        height=int(m_ready[2]),
        maxScale=float(m_ready[3]),
        zoomScale=float(m_pan[1]),
        foregroundTiles=int(m_pan[4]),
        sampleSize=int(m_pan[5]),
        javaHeapMb=int(m_pan[6]),
        nativeHeapMb=int(m_pan[7]),
        totalPssKb=total_pss_kb,
        filekitExportBytes=int(m_fk[1]),
        filekitExportSha256=m_fk[2],
        filekitSourceIntact=True,
        offlineDiskVerified=True,
    )

    # 3. Android Media3 MP4 Range resume after 403 expired URL refresh + FileKit + disk guard
    shell(serial, "am", "force-stop", APP)
    wait_for(lambda: not process(serial), 10)
    start_activity(serial, "mp4_edge")
    m = LogSession(serial, process(serial))
    m.event(r"open mode=mp4_edge")
    _, m_mp4 = m.event(r"mp4_edge ok=true rangeOffset=(\d+) exportedBytes=(\d+) shaMatch=true filekitMatch=true diskGuard=true", timeout=45)
    assert int(m_mp4[1]) > 0
    save(
        "stageA2Mp4Edge",
        pid=m.pid,
        rangeResumeOffset=int(m_mp4[1]),
        exportedBytes=int(m_mp4[2]),
        shaMatch=True,
        filekitMatch=True,
        diskSpaceGuardTriggered=True,
    )


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("serial")
    parser.add_argument("--stage", choices=["a1", "all"], default="all")
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", args.serial):
        raise SystemExit("Supply a test emulator serial")

    out_dir = ROOT / time.strftime("run-%Y%m%d-%H%M%S")
    out_dir.mkdir(parents=True)
    metrics = {}

    def save(name, **values):
        print(name, values, flush=True)
        metrics[name] = values
        (out_dir / "metrics.json").write_text(json.dumps(metrics, indent=2), encoding="utf-8")

    install(args.serial)
    verify_stage_a1(args.serial, save)
    if args.stage == "all":
        verify_stage_a2(args.serial, out_dir, save)


if __name__ == "__main__":
    main()
