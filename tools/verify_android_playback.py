import hashlib
import io
import json
import re
import struct
import subprocess
import sys
import tarfile
import time
from pathlib import Path

if len(sys.argv) != 2:
    raise SystemExit("Usage: python tools/verify_android_playback.py emulator-PORT")
SERIAL = sys.argv[1]
if not __debug__:
    raise SystemExit("Playback checks require Python assertions")
if not re.fullmatch(r"emulator-\d+", SERIAL):
    raise SystemExit("Supply a test emulator serial")
APP = "com.app.mrds.playbackcheck"
ACTIVITY = APP + "/com.app.mrds.PlaybackCheckActivity"
ROOT = Path("shared/build/android-playback")
APK = Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")


def adb(*args, data=None, timeout=40):
    return subprocess.run(["adb", "-s", SERIAL, *map(str, args)], input=data,
                          stdout=subprocess.PIPE, check=True, timeout=timeout).stdout


def shell(*args):
    return adb("shell", *args).decode().replace("\r", "").strip()


def install():
    assert shell("getprop", "ro.kernel.qemu") == "1"
    metadata = json.loads(APK.with_name("output-metadata.json").read_text())
    if metadata["applicationId"] != APP:
        raise SystemExit("Build the isolated debug APK with -PverifyAndroidPlayback first")
    folder = ROOT / (ROOT / "prepared").read_text().strip()
    index = folder / "offline/index.m3u8"
    parts = [line for line in index.read_text().splitlines() if line and not line.startswith("#")]
    assert parts == [f"{i}.ts" for i in range(11)]
    assert "://" not in index.read_text() and "#EXT-X-KEY" not in index.read_text()
    result = adb("install", "-r", APK, timeout=100).decode()
    assert "Success" in result, result
    files = [folder / "article", index] + [index.parent / part for part in parts]
    payload = io.BytesIO()
    with tarfile.open(fileobj=payload, mode="w", format=tarfile.USTAR_FORMAT) as archive:
        for path in files:
            archive.add(path, arcname=str(path.relative_to(folder).as_posix()))
    shell("run-as", APP, "mkdir", "-p", "files/offline")
    adb("exec-in", "run-as", APP, "tar", "-xf", "-", "-C", "files", data=payload.getvalue())
    expected = [hashlib.sha256(file.read_bytes()).hexdigest() for file in files]
    names = ["files/" + file.relative_to(folder).as_posix() for file in files]

    def copied():
        actual = shell("run-as", APP, "sha256sum", *names, "2>/dev/null", "||", "true")
        return [line.split()[0] for line in actual.splitlines()] == expected

    wait_for(copied, 12)


def start(offline=False):
    output = shell("am", "start", "-W", "--activity-single-top", "-n", ACTIVITY,
                   "--ez", "offline", str(offline).lower())
    assert "Error" not in output, output


def wait_for(probe, timeout=35):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        result = probe()
        if result:
            return result
        time.sleep(0.22)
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
    (output / "metrics.json").write_text(json.dumps(metrics, indent=2))


def screenshot(name):
    (output / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


class Session:
    def __init__(self, offline):
        start(offline)
        self.pid = process()
        assert self.pid.isdigit()
        self.event("open offline=" + ("true network=false" if offline else "false network=true"))
        if not offline:
            self.event("article=8316 matched=true quality=h264")
        self.ready()
        self.event("frame pos=")
        self.slider = self.bounds("slider")
        self.button = self.bounds("button")

    def logs(self):
        data = adb("logcat", "-d", "--pid=" + self.pid, "-v", "epoch", "-s", "PlaybackCheck:I").decode()
        return [(float(t), line.strip()) for t, line in re.findall(r"(\d+\.\d+) +.*?PlaybackCheck: ([^\n]+)", data)]

    def event(self, pattern, after=0, timeout=35):
        def find():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                match = re.match(pattern, line)
                if match:
                    return match
        return wait_for(find, timeout)

    def bounds(self, name):
        return tuple(map(int, self.event(name + r" x=(\d+) y=(\d+) w=(\d+)").groups()))

    def ready(self, playing=None, low=0, high=54000, after=0, saved=False):
        def read():
            for ts, line in reversed(self.logs()):
                if ts <= after:
                    break
                if line.startswith("failure"):
                    raise RuntimeError(line)
                if not line.startswith("tick "):
                    continue
                fields = dict(item.split("=") for item in line.split()[1:])
                pos = int(fields["pos"])
                if fields["native"] != "3" or fields["width"] != "852" or fields["height"] != "480":
                    return
                if playing is not None and fields["play"] != str(playing).lower():
                    return
                if low <= pos <= high and (not saved or int(fields["saved"]) == pos):
                    return ts, pos, fields["intent"] == "true"
                return
        return wait_for(read)

    def visible_frame(self):
        # Sample inside the video surface, excluding status labels and controls.
        x, y, width = self.bounds("video")

        def contrast():
            data = adb("exec-out", "screencap")
            w, h, fmt, _ = struct.unpack("<4I", data[:16])
            assert fmt in (1, 2) and len(data) == 16 + 4 * w * h
            green = [data[17 + 4 * (row * w + col)]
                     for row in range(y - width // 5, y + width // 5, 8)
                     for col in range(x - width // 3, x + width // 3, 8)]
            span = max(green) - min(green)
            return span if span > 30 else None

        return wait_for(contrast, 12)

    def tap(self):
        shell("input", "touchscreen", "tap", *self.button[:2])

    def drag(self, fraction, playing):
        x, y, width = self.slider
        ts, pos, _ = self.ready(playing)
        left = x - width // 2
        begin = left + round(width * pos / 53033)
        end = left + round(width * fraction) if fraction else 1
        shell("input", "touchscreen", "swipe", begin, y, end, y, 850)
        event = self.event(r"drag target=(\d+) moves=(\d+)", ts)
        target, moves = map(int, event.groups())
        assert moves >= 3 and abs(target - fraction * 53033) < 4400
        if not fraction:
            assert target == 0, f"Seek to start landed at {target} ms"
        _, actual, _ = self.ready(playing, max(0, target - 150), target + (3000 if playing else 150),
                                  after=ts, saved=not playing)
        return dict(targetMs=target, actualMs=actual, moves=moves)

    def background(self, playing):
        ts, pos, _ = self.ready(playing)
        shell("input", "keyevent", "KEYCODE_HOME")
        match = self.event(r"released saved=(\d+) intent=(true|false)", ts)
        saved = int(match[1])
        assert match[2] == str(playing).lower() and abs(pos - saved) < 2500
        time.sleep(2)
        stamp, last = self.logs()[-1]
        assert last.startswith("released") and process() == self.pid
        start()
        self.event(f"start saved={saved} intent={match[2]}", stamp)
        _, resumed, _ = self.ready(playing, saved - 150, saved + (3500 if playing else 150), stamp)
        if playing:
            self.ready(True, resumed + 750)
        else:
            time.sleep(1.2)
            self.ready(False, saved - 150, saved + 150, saved=True)
        save("backgroundPlaying" if playing else "backgroundPaused", beforeMs=pos,
             savedMs=saved, restoredMs=resumed)


def verify():
    assert shell("cmd", "connectivity", "airplane-mode") == "disabled"
    assert network().isdigit()
    wifi = shell("settings", "get", "global", "wifi_on")
    data = shell("settings", "get", "global", "mobile_data")
    assert wifi in ("0", "1") and data in ("0", "1")
    install()
    player = Session(False)
    _, pos, intent = player.ready()
    if intent:
        player.tap()
        player.ready(False)
    if pos > 2500:
        player.drag(0, False)
    player.tap()
    _, first, _ = player.ready(True, 1000, 7000)
    save("online", pid=player.pid, positionMs=first, size="852x480")
    screenshot("online")
    save("forward", **player.drag(0.56, True))
    player.tap()
    ts, paused, _ = player.ready(False, saved=True)
    _, still, _ = player.ready(False, paused - 80, paused + 80, ts + 1.2)
    player.tap()
    _, resumed, _ = player.ready(True, paused + 900, paused + 5500)
    save("pause", pausedMs=paused, driftMs=still - paused, resumedMs=resumed)
    player.background(True)
    player.tap()
    player.ready(False)
    save("backward", **player.drag(0.28, False))
    player.background(False)
    _, saved, _ = player.ready(False, saved=True)
    save("pausedFrame", pixelSpan=player.visible_frame())
    screenshot("paused")
    try:
        shell("cmd", "connectivity", "airplane-mode", "enable")
        shell("svc", "data", "disable")
        shell("svc", "wifi", "disable")
        wait_for(lambda: network() in ("none", "null"))
        shell("am", "force-stop", APP)
        assert not process()
        local = Session(True)
        assert local.pid != player.pid
        local.event(f"start saved={saved} intent=false")
        _, restored, _ = local.ready(False, saved - 150, saved + 150, saved=True)
        save("coldOffline", pid=local.pid, network=network(), savedMs=saved, restoredMs=restored,
             pixelSpan=local.visible_frame())
        screenshot("cold")
        save("rewind", **local.drag(0, False))
        local.tap()
        local.ready(True, 1000, 6000)
        screenshot("replay")
        checkpoint = local.event(r"tick pos=\d+ play=true .* saved=([5-9]\d{3})", timeout=16)
        save("periodic", positionMs=int(checkpoint[1]))
        finished = local.event(r"tick pos=(\d+) play=false .*native=4 .*saved=0", timeout=75)
        assert abs(int(finished[1]) - 53033) < 250 and network() in ("none", "null")
        save("ended", positionMs=int(finished[1]), progressCleared=True, network=network())
    finally:
        shell("cmd", "connectivity", "airplane-mode", "disable")
        shell("svc", "wifi", "enable" if wifi == "1" else "disable")
        shell("svc", "data", "enable" if data == "1" else "disable")
        wait_for(lambda: network().isdigit())
        save("restored", network=network())


if __name__ == "__main__":
    output = ROOT / time.strftime("run-%Y%m%d-%H%M%S")
    output.mkdir(parents=True)
    metrics = {}
    verify()
