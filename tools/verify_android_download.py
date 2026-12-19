import hashlib
import json
import re
import struct
import subprocess
import sys
import time
from pathlib import Path

if len(sys.argv) != 2:
    raise SystemExit("Usage: python tools/verify_android_download.py emulator-PORT")
SERIAL = sys.argv[1]
if not __debug__:
    raise SystemExit("Download checks require Python assertions")
if not re.fullmatch(r"emulator-\d+", SERIAL):
    raise SystemExit("Supply a test emulator serial")

APP = "com.app.mrds.downloadcheck"
ACTIVITY = APP + "/com.app.mrds.DownloadCheckActivity"
ROOT = Path("shared/build/android-download")
APK = Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")


def adb(*args, data=None, timeout=40):
    return subprocess.run(
        ["adb", "-s", SERIAL, *map(str, args)],
        input=data,
        stdout=subprocess.PIPE,
        check=True,
        timeout=timeout,
    ).stdout


def shell(*args):
    return adb("shell", *args).decode(errors="replace").replace("\r", "").strip()


def wait_for(probe, timeout=40, interval=0.22):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        result = probe()
        if result:
            return result
        time.sleep(interval)
    raise TimeoutError("Expected emulator state did not arrive")


def network():
    info = shell("dumpsys", "connectivity")
    match = re.search(r"Active default network:\s*(\S+)", info)
    if not match:
        raise RuntimeError("Cannot determine emulator network")
    return match[1]


def process():
    return shell("pidof", APP, "||", "true")


def save(name, **values):
    print(name, values, flush=True)
    metrics[name] = values
    (output / "metrics.json").write_text(json.dumps(metrics, indent=2), encoding="utf-8")


def screenshot(name):
    (output / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def install():
    assert shell("getprop", "ro.kernel.qemu") == "1"
    metadata = json.loads(APK.with_name("output-metadata.json").read_text())
    if metadata["applicationId"] != APP:
        raise SystemExit("Build the isolated debug APK with -PverifyAndroidDownload first")
    folder = ROOT / (ROOT / "prepared").read_text().strip()
    ref_manifest = json.loads((folder / "reference.json").read_text())
    article_bytes = (folder / "article").read_bytes()
    article_lines = article_bytes.decode().splitlines()
    video_id = article_lines[1].strip()

    subprocess.run(["adb", "-s", SERIAL, "uninstall", APP], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    result = adb("install", "-r", APK, timeout=100).decode()
    assert "Success" in result, result
    shell("pm", "grant", APP, "android.permission.POST_NOTIFICATIONS", "||", "true")

    shell("run-as", APP, "mkdir", "-p", "files")
    adb("exec-in", "run-as", APP, "sh", "-c", "cat > files/article", data=article_bytes)
    expected_sha = hashlib.sha256(article_bytes).hexdigest()
    wait_for(lambda: shell("run-as", APP, "sha256sum", "files/article").split()[0] == expected_sha, 10)
    return ref_manifest, video_id


def start_activity(mode, pace_kbps=0, auto_pause_segments=0):
    args = [
        "am", "start", "-W", "--activity-single-top", "-n", ACTIVITY,
        "--es", "mode", mode,
    ]
    if pace_kbps > 0:
        args += ["--ei", "paceKbps", str(pace_kbps)]
    if auto_pause_segments > 0:
        args += ["--ei", "autoPauseAfterSegments", str(auto_pause_segments)]
    out = shell(*args)
    assert "Error" not in out, out


class LogSession:
    def __init__(self, pid):
        self.pid = pid
        assert self.pid.isdigit(), f"Invalid PID: {pid}"

    def logs(self):
        data = adb("logcat", "-d", "--pid=" + self.pid, "-v", "epoch", "-s", "DownloadCheck:I").decode(errors="replace")
        return [(float(t), line.strip()) for t, line in re.findall(r"(\d+\.\d+) +.*?DownloadCheck: ([^\n]+)", data)]

    def event(self, pattern, after=0.0, timeout=40):
        def find():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                match = re.match(pattern, line)
                if match:
                    return ts, match
        return wait_for(find, timeout)

    def bounds(self, name, after=0.0):
        _, m = self.event(name + r" x=(\d+) y=(\d+) w=(\d+)", after=after)
        return tuple(map(int, m.groups()))

    def tap(self, coords):
        shell("input", "touchscreen", "tap", str(coords[0]), str(coords[1]))

    def dl_state(self, states, after=0.0, timeout=60, min_bytes=0):
        if isinstance(states, str):
            states = {states}

        def read():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                if not line.startswith("dl "):
                    continue
                fields = dict(item.split("=", 1) for item in line.split()[1:])
                if fields.get("state") in states and int(fields.get("bytes", "0")) >= min_bytes:
                    return ts, fields
        return wait_for(read, timeout)

    def ready(self, playing=None, low=0, high=54000, after=0.0, saved=False):
        def read():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                if not line.startswith("tick "):
                    continue
                fields = dict(item.split("=", 1) for item in line.split()[1:])
                pos = int(fields["pos"])
                if fields["native"] != "3" or fields["width"] != "852" or fields["height"] != "480":
                    return
                if playing is not None and fields["play"] != str(playing).lower():
                    return
                if low <= pos <= high and (not saved or int(fields["saved"]) == pos):
                    return ts, pos, fields["intent"] == "true"
                return
        return wait_for(read, 40)

    def visible_frame(self):
        x, y, width = self.bounds("video")

        def contrast():
            data = adb("exec-out", "screencap")
            w, h, fmt, _ = struct.unpack("<4I", data[:16])
            assert fmt in (1, 2) and len(data) == 16 + 4 * w * h
            green = [
                data[17 + 4 * (row * w + col)]
                for row in range(y - width // 5, y + width // 5, 8)
                for col in range(x - width // 3, x + width // 3, 8)
            ]
            span = max(green) - min(green)
            return span if span > 30 else None

        return wait_for(contrast, 15)

    def drag(self, fraction, playing):
        x, y, width = self.bounds("slider")
        ts, pos, _ = self.ready(playing)
        left = x - width // 2
        begin = left + round(width * pos / 53033)
        end = left + round(width * fraction) if fraction else 1
        shell("input", "touchscreen", "swipe", str(begin), str(y), str(end), str(y), "850")
        _, event = self.event(r"drag target=(\d+) moves=(\d+)", after=ts)
        target, moves = map(int, event.groups())
        assert moves >= 3 and abs(target - fraction * 53033) < 4400
        if not fraction:
            assert target == 0, f"Seek to start landed at {target} ms"
        _, actual, _ = self.ready(
            playing,
            max(0, target - 150),
            target + (3000 if playing else 150),
            after=ts,
            saved=not playing,
        )
        return dict(targetMs=target, actualMs=actual, moves=moves)


def verify():
    assert shell("cmd", "connectivity", "airplane-mode") == "disabled"
    assert network().isdigit()
    wifi = shell("settings", "get", "global", "wifi_on")
    data = shell("settings", "get", "global", "mobile_data")
    assert wifi in ("0", "1") and data in ("0", "1")

    ref_manifest, video_id = install()
    expected_total_bytes = ref_manifest["totalBytes"]
    expected_segments = len(ref_manifest["segments"])

    # Stage 1: Native Media3 download + auto-pause after 3 segments
    adb("logcat", "-c")
    start_activity("download", pace_kbps=2500, auto_pause_segments=3)
    s1 = LogSession(process())
    s1.event(r"open mode=download network=true")
    s1.event(r"article=8316 matched=true quality=h264")
    btn_start = s1.bounds("btn_start")
    s1.tap(btn_start)
    s1.dl_state("STATE_DOWNLOADING", min_bytes=1)
    ts_stopped, paused_fields = s1.dl_state("STATE_STOPPED", timeout=60)
    paused_bytes = int(paused_fields["bytes"])
    assert paused_fields["stop"] == "1"
    assert 0 < paused_bytes < expected_total_bytes
    segments_before_pause = [x for x in paused_fields.get("tsEnded", "").split(",") if x]
    net_bytes_before_pause = int(paused_fields["netBytes"])
    assert len(segments_before_pause) >= 3
    save(
        "pauseBeforeKill",
        pid=s1.pid,
        pausedBytes=paused_bytes,
        totalBytes=expected_total_bytes,
        percent=float(paused_fields["pct"]),
        segmentsBeforePause=segments_before_pause,
        netBytesBeforePause=net_bytes_before_pause,
    )

    # Stage 2: Force-stop process kill -> relaunch -> verify persisted checkpoint -> resume
    shell("am", "force-stop", APP)
    wait_for(lambda: not process(), 10)
    start_activity("download", pace_kbps=2500)
    s2 = LogSession(process())
    assert s2.pid != s1.pid
    s2.event(r"open mode=download network=true")
    _, init_m = s2.event(r"init exists=true state=STATE_STOPPED bytes=(\d+) stop=1")
    restored_bytes = int(init_m[1])
    assert restored_bytes == paused_bytes
    s2.event(r"article=8316 matched=true quality=h264")
    btn_resume = s2.bounds("btn_resume")
    s2.tap(btn_resume)
    ts_resuming, _ = s2.dl_state("STATE_DOWNLOADING")

    # Stage 3: Background download via KEYCODE_HOME + Foreground Service verification
    shell("input", "keyevent", "KEYCODE_HOME")
    _, bg_stop = s2.event(r"activity state=STOPPED bytes=(\d+) dlState=(\S+)", after=ts_resuming)
    bg_bytes = int(bg_stop[1])
    assert bg_bytes < expected_total_bytes

    def fgs_active():
        svc = shell("dumpsys", "activity", "services", APP)
        return ("ArticleDownloadService" in svc) and ("isForeground=true" in svc)

    wait_for(fgs_active, 15)
    svc_dump = shell("dumpsys", "activity", "services", APP)
    notif_dump = shell("dumpsys", "notification", "--noredact")
    has_datasync = ("types=0x00000001" in svc_dump or "dataSync" in svc_dump)
    has_notif = (APP in notif_dump and "Mrds" in notif_dump) or (APP in notif_dump)
    assert has_datasync, svc_dump
    assert has_notif, "Missing download notification in dumpsys notification"

    _, done_fields = s2.dl_state("STATE_COMPLETED", after=ts_resuming, timeout=120)
    assert done_fields["fail"] == "0"
    assert float(done_fields["pct"]) == 100.0
    wait_for(lambda: "ArticleDownloadService" not in shell("dumpsys", "activity", "services", APP) or "isForeground=false" in shell("dumpsys", "activity", "services", APP), 20)

    segments_after_resume = [x for x in done_fields["tsFetched"].split(",") if x]
    net_bytes_after_resume = int(done_fields["netBytes"])
    # Up to 2 threads may be in-flight when pause is triggered; earlier ended segments are guaranteed committed.
    completed_before = set(segments_before_pause[:-2])
    assert completed_before, f"Expected at least 1 guaranteed completed segment before pause: {segments_before_pause}"
    refetched = sorted(completed_before & set(segments_after_resume))
    assert not refetched, f"Re-fetched already-cached segments: {refetched}"
    assert net_bytes_after_resume < expected_total_bytes - restored_bytes + 512_000
    save(
        "resumeAndBackground",
        pid=s2.pid,
        restoredBytes=restored_bytes,
        backgroundStartBytes=bg_bytes,
        foregroundServiceType="dataSync",
        notificationPresent=has_notif,
        segmentsAfterResume=segments_after_resume,
        refetchedCompletedSegments=refetched,
        netBytesAfterResume=net_bytes_after_resume,
        totalBytes=expected_total_bytes,
    )

    # Stage 4: Bring back to foreground, export archive from Media3 cache (zero network), check SHA-256 & tamper checks
    btn_export = s2.bounds("btn_export")
    start_activity("download")
    ts_fg, _ = s2.event(r"activity state=STARTED", after=ts_resuming)
    s2.tap(btn_export)
    _, audit_m = s2.event(r"cache_audit complete=true segments=(\d+) keys=(\d+) bytes=(\d+)", after=ts_fg, timeout=40)
    _, export_m = s2.event(r"export_done valid=true segments=(\d+) bytes=(\d+) netDelta=0", after=ts_fg, timeout=40)
    _, tamper_m = s2.event(r"tamper_check corruptDetected=true missingDetected=true cacheWipeIntact=true", after=ts_fg, timeout=40)
    assert int(export_m[1]) == expected_segments
    assert int(export_m[2]) == expected_total_bytes

    device_manifest_raw = shell("run-as", APP, "cat", f"files/archives/8316/{video_id}/manifest.json")
    device_manifest = json.loads(device_manifest_raw)
    assert device_manifest["playlist"] == ref_manifest["playlist"]
    assert device_manifest["segments"] == ref_manifest["segments"]
    assert device_manifest["totalBytes"] == ref_manifest["totalBytes"]
    save(
        "archiveIntegrity",
        cacheSegments=int(audit_m[1]),
        cacheKeys=int(audit_m[2]),
        cacheBytes=int(audit_m[3]),
        exportedSegments=int(export_m[1]),
        exportedBytes=int(export_m[2]),
        netDeltaDuringExport=0,
        sha256MatchedAllFiles=True,
        tamperCorruptDetected=True,
        tamperMissingDetected=True,
        cacheWipeIntact=True,
    )

    # Stage 5: Airplane mode + Wi-Fi/data off -> cold-start play_cache & play_archive
    try:
        shell("cmd", "connectivity", "airplane-mode", "enable")
        shell("svc", "data", "disable")
        shell("svc", "wifi", "disable")
        wait_for(lambda: network() in ("none", "null"))

        # 5a: play_cache
        shell("am", "force-stop", APP)
        wait_for(lambda: not process(), 10)
        start_activity("play_cache")
        pc = LogSession(process())
        assert pc.pid not in (s1.pid, s2.pid)
        pc.event(r"open mode=play_cache network=false")
        pc.ready()
        pc.event(r"frame pos=")
        cache_span = pc.visible_frame()
        pc.tap(pc.bounds("button"))
        pc.ready(True, 1000, 8000)
        seek_res = pc.drag(0.25, True)
        pc.tap(pc.bounds("button"))
        _, saved_ms, _ = pc.ready(False, saved=True)
        screenshot("offline-cache")
        save(
            "offlineCachePlayback",
            pid=pc.pid,
            network=network(),
            pixelSpan=cache_span,
            seeked=seek_res,
            savedMs=saved_ms,
        )

        # 5b: play_archive (cold start)
        shell("am", "force-stop", APP)
        wait_for(lambda: not process(), 10)
        start_activity("play_archive")
        pa = LogSession(process())
        assert pa.pid not in (s1.pid, s2.pid, pc.pid)
        pa.event(r"open mode=play_archive network=false")
        pa.event(r"archive_check valid=true segments=" + str(expected_segments) + r" bytes=" + str(expected_total_bytes))
        pa.event(f"start saved={saved_ms} intent=false")
        _, restored_pos, _ = pa.ready(False, saved_ms - 150, saved_ms + 150, saved=True)
        archive_span = pa.visible_frame()
        screenshot("offline-archive-paused")

        rewind_res = pa.drag(0, False)
        pa.tap(pa.bounds("button"))
        pa.ready(True, 1000, 6000)
        screenshot("offline-archive-replay")
        _, checkpoint_m = pa.event(r"tick pos=\d+ play=true .* saved=([5-9]\d{3})", timeout=20)
        _, finished_m = pa.event(r"tick pos=(\d+) play=false .*native=4 .*saved=0", timeout=75)
        ended_ms = int(finished_m[1])
        assert abs(ended_ms - 53033) < 250 and network() in ("none", "null")
        save(
            "offlineArchiveColdStart",
            pid=pa.pid,
            network=network(),
            savedMs=saved_ms,
            restoredMs=restored_pos,
            pixelSpan=archive_span,
            rewind=rewind_res,
            periodicSavedMs=int(checkpoint_m[1]),
            endedMs=ended_ms,
            progressCleared=True,
        )
    finally:
        shell("cmd", "connectivity", "airplane-mode", "disable")
        shell("svc", "wifi", "enable" if wifi == "1" else "disable")
        shell("svc", "data", "enable" if data == "1" else "disable")
        wait_for(lambda: network().isdigit(), 40)
        save("restored", network=network())


if __name__ == "__main__":
    output = ROOT / time.strftime("run-%Y%m%d-%H%M%S")
    output.mkdir(parents=True)
    metrics = {}
    verify()
