#!/usr/bin/env python3
"""Android emulator three-phase P0 main-path orchestrator.

Phases (cold process per phase via `am force-stop`):
  1. online  (reset=true,  throttled download -> mid-flight pause)
  2. resume  (reset=false, cold process resume -> complete downloads)
  3. offline (reset=false, local server socket closed + airplane mode -> offline reopen)

Never runs Gradle. Installs an existing APK built by the caller.
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import threading
import time
import traceback
from typing import Any
import uuid

REPO_ROOT = Path(__file__).resolve().parent.parent
TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import p0_fixture_media  # noqa: E402
import p0_local_server  # noqa: E402

PKG_DEFAULT = "com.app.mrds.p0check"
ACTIVITY_DEFAULT = "com.app.mrds.P0CheckActivity"
PHASE_ORDER = ("online", "resume", "offline")


def find_adb(explicit: str | None = None) -> str:
    if explicit:
        return explicit
    env_adb = os.environ.get("ADB")
    if env_adb:
        return env_adb
    which = shutil.which("adb")
    if which:
        return which
    for sdk_env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        sdk = os.environ.get(sdk_env)
        if sdk:
            cand = os.path.join(sdk, "platform-tools", "adb")
            if os.path.isfile(cand):
                return cand
    cand = str(Path.home() / "Library/Android/sdk/platform-tools/adb")
    if os.path.isfile(cand):
        return cand
    raise RuntimeError("adb not found; pass --adb or set ANDROID_HOME")


class Adb:
    def __init__(self, binary: str, serial: str) -> None:
        self.binary = binary
        self.serial = serial

    def __call__(
        self,
        *args: str,
        timeout: float = 60.0,
        check: bool = True,
        binary: bool = False,
    ) -> subprocess.CompletedProcess[Any]:
        cmd = [self.binary, "-s", self.serial, *args]
        proc = subprocess.run(
            cmd,
            capture_output=True,
            text=not binary,
            timeout=timeout,
        )
        if check and proc.returncode != 0:
            out = proc.stdout if isinstance(proc.stdout, str) else proc.stdout.decode("utf-8", "replace")
            err = proc.stderr if isinstance(proc.stderr, str) else proc.stderr.decode("utf-8", "replace")
            raise RuntimeError(f"adb command failed ({proc.returncode}): {' '.join(cmd)}\nstdout={out}\nstderr={err}")
        return proc

    def shell(self, *args: str, timeout: float = 30.0, check: bool = True) -> str:
        return self.shell_out(*args, timeout=timeout, check=check).stdout.strip()

    def shell_out(self, *args: str, timeout: float = 30.0, check: bool = True) -> subprocess.CompletedProcess[str]:
        return self(*args, timeout=timeout, check=check)  # type: ignore[return-value]

    def pidof(self, pkg: str) -> str:
        return self.shell("shell", "pidof", pkg, check=False).strip()

    def screenshot(self, dest: Path) -> bool:
        try:
            proc = self.__call__("exec-out", "screencap", "-p", timeout=30, check=False, binary=True)
            if proc.returncode == 0 and isinstance(proc.stdout, bytes) and len(proc.stdout) > 0:
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes(proc.stdout)
                return True
        except Exception:
            pass
        return False

    def logcat_tail(self, pkg_hint: str = "P0Check", lines: int = 400) -> str:
        proc = self("logcat", "-d", "-t", str(lines), timeout=30, check=False)
        text = proc.stdout or ""
        filtered = [
            ln for ln in text.splitlines()
            if pkg_hint in ln or "AndroidRuntime" in ln or "FATAL" in ln or "P0Scenario" in ln
        ]
        return "\n".join(filtered[-160:]) if filtered else "\n".join(text.splitlines()[-80:])


def find_free_port() -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind(("127.0.0.1", 0))
        return int(s.getsockname()[1])


def request_stats(records: list[dict[str, Any]]) -> dict[str, Any]:
    mp4 = [r for r in records if r["path"].lower().endswith(".mp4")]
    ts = [r for r in records if r["path"].lower().endswith(".ts")]
    mp4_range = [r for r in mp4 if r.get("range")]
    ts_range = [r for r in ts if r.get("range")]
    by_path: dict[str, dict[str, int]] = {}
    for r in records:
        entry = by_path.setdefault(r["path"], {"count": 0, "rangeRequests": 0, "status206": 0, "sentBytes": 0})
        entry["count"] += 1
        if r.get("range"):
            entry["rangeRequests"] += 1
        if r.get("status") == 206:
            entry["status206"] += 1
        entry["sentBytes"] += int(r.get("sent") or 0)
    return {
        "totalRequests": len(records),
        "totalSentBytes": sum(int(r.get("sent") or 0) for r in records),
        "rangeRequestCount": sum(1 for r in records if r.get("range")),
        "status206Count": sum(1 for r in records if r.get("status") == 206),
        "abortedCount": sum(1 for r in records if r.get("clientAborted")),
        "mp4Requests": len(mp4),
        "mp4RangeRequests": len(mp4_range),
        "mp4Range206Count": sum(1 for r in mp4_range if r.get("status") == 206),
        "tsRequests": len(ts),
        "tsRangeRequests": len(ts_range),
        "tsPartialDownloadCount": sum(1 for r in ts if r.get("sent", 0) < r.get("expected", 0)),
        "byPath": by_path,
    }


class AndroidRunner:
    def __init__(self, args: argparse.Namespace) -> None:
        self.args = args
        self.adb = Adb(find_adb(args.adb), args.serial)
        self.run_id = args.run_id or ("p0" + uuid.uuid4().hex[:10])
        self.component = f"{args.package}/{args.activity}"
        self.server: p0_local_server.P0HTTPServer | None = None
        self.server_thread: threading.Thread | None = None
        self.port = 0
        self.network_modified = False
        self.orig_airplane = "0"
        self.metrics: dict[str, Any] = {
            "platform": "android",
            "serial": args.serial,
            "runId": self.run_id,
            "package": args.package,
            "phases": {},
        }

    # ---- device file helpers ----
    def read_device_file(self, rel: str) -> str:
        proc = self.adb.shell_out("shell", "run-as", self.args.package, "cat", f"files/{rel}", check=False)
        if proc.returncode != 0:
            return ""
        out = proc.stdout or ""
        # run-as may print prefix errors to stderr only; stdout must be payload
        return out

    def lifecycle_log(self) -> str:
        return self.read_device_file(f"p0-lifecycle-{self.run_id}.log")

    def write_control(self, obj: dict[str, Any]) -> None:
        assert self.args.control_path is not None
        tmp = self.args.control_path + ".tmp"
        Path(tmp).write_text(json.dumps(obj), encoding="utf-8")
        os.replace(tmp, self.args.control_path)

    # ---- server lifecycle ----
    def start_local_server(self) -> None:
        fixtures = Path(self.args.fixtures).resolve()
        self.args.control_path = str(Path(self.args.work_dir) / "control.json")
        self.write_control({"throttleKbps": self.args.online_throttle_kbps})
        log_path = str(Path(self.args.work_dir) / "requests.jsonl")
        Path(log_path).write_text("", encoding="utf-8")
        self.server = p0_local_server.make_server(
            str(fixtures), self.port, log_path=log_path, control_path=self.args.control_path
        )
        self.port = int(self.server.server_address[1])
        self.server_thread = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.1}, daemon=True)
        self.server_thread.start()
        self.metrics["serverPort"] = self.port

    def stop_local_server(self) -> bool:
        if self.server is not None:
            p0_local_server.stop_server(self.server, self.server_thread)
            self.server = None
            self.server_thread = None
        # Verify loopback port is truly closed.
        try:
            with socket.create_connection(("127.0.0.1", self.port), timeout=1.0):
                return False
        except OSError:
            return True

    # ---- phase execution ----
    def run_phase(self, phase: str, timeout_s: float, throttle_kbps: float | None = None) -> dict[str, Any]:
        assert self.server is not None
        pkg = self.args.package
        reset = phase == "online"

        self.adb.shell("shell", "am", "force-stop", pkg, check=False)
        for _ in range(20):
            if not self.adb.pidof(pkg):
                break
            time.sleep(0.5)
        self.adb.shell(
            "shell", "run-as", pkg, "rm", "-f", f"files/p0-report-{self.run_id}-{phase}.json", check=False
        )

        if throttle_kbps is not None:
            self.write_control({"throttleKbps": 0 if phase == "online" else throttle_kbps})

        records_start = self.server.record_count()
        start_ts = time.time()
        self.adb.shell(
            "shell", "am", "start", "-n", self.component,
            "--es", "phase", phase,
            "--es", "runId", self.run_id,
            "--es", "serverOrigin", f"http://127.0.0.1:{self.port}",
            "--ez", "reset", "true" if reset else "false",
            timeout=30,
        )

        deadline = time.time() + timeout_s
        report: dict[str, Any] | None = None
        last_progress_log = time.time()
        missing_pid_since: float | None = None
        while time.time() < deadline:
            raw = self.read_device_file(f"p0-report-{self.run_id}-{phase}.json").strip()
            if raw.startswith("{"):
                try:
                    cand = json.loads(raw)
                    if cand.get("finished") is True and cand.get("phase", phase) == phase:
                        report = cand
                        break
                except json.JSONDecodeError:
                    pass
            pid = self.adb.pidof(pkg)
            if pid:
                missing_pid_since = None
            else:
                if missing_pid_since is None:
                    missing_pid_since = time.time()
                elif time.time() - missing_pid_since > 25.0 and time.time() - start_ts > 30.0:
                    # Give the process a chance to have just flushed its report before failing.
                    raw2 = self.read_device_file(f"p0-report-{self.run_id}-{phase}.json").strip()
                    if raw2.startswith("{"):
                        continue
                    break
            if time.time() - last_progress_log > 15:
                last_progress_log = time.time()
                print(f"[android:{phase}] waiting for report... elapsed={int(time.time() - start_ts)}s pid={pid or 'none'}", flush=True)
            time.sleep(2.0)

        elapsed = round(time.time() - start_ts, 2)
        records_now = self.server.get_records()
        req_slice = records_now[records_start:]
        stats = request_stats(req_slice)
        screenshot_path = Path(self.args.work_dir) / f"{phase}-screen.png"
        self.adb.screenshot(screenshot_path)

        phase_info: dict[str, Any] = {
            "elapsedSeconds": elapsed,
            "recordsOffset": records_start,
            "http": stats,
            "screenshot": str(screenshot_path) if screenshot_path.exists() else None,
        }

        if report is None:
            logcat = self.adb.logcat_tail()
            logcat_file = Path(self.args.work_dir) / f"logcat-timeout-{phase}.txt"
            logcat_file.write_text(logcat, encoding="utf-8")
            phase_info["timedOut"] = True
            self.metrics["phases"][phase] = phase_info
            raise TimeoutError(f"Android phase '{phase}' timed out after {elapsed}s. Logcat tail:\n{logcat[-3000:]}")

        report_file = Path(self.args.work_dir) / f"report-{phase}.json"
        report_file.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        phase_info["allPassed"] = bool(report.get("allPassed"))
        phase_info["steps"] = report.get("steps", [])
        phase_info["scenarioMetrics"] = report.get("metrics", {})
        self.metrics["phases"][phase] = phase_info
        print(f"[android:{phase}] finished allPassed={report.get('allPassed')} in {elapsed}s", flush=True)

        if not report.get("allPassed"):
            failed = [
                f"{s.get('name')}: {s.get('detail')}"
                for s in report.get("steps", [])
                if not s.get("passed")
            ]
            raise AssertionError(f"Android phase '{phase}' allPassed=false. Failed steps:\n" + "\n".join(failed))
        return report

    def lifecycle_check(self) -> None:
        pkg = self.args.package
        before_pid = self.adb.pidof(pkg)
        before_log = self.lifecycle_log()
        before_starts = before_log.count("LIFECYCLE_ON_START")

        self.adb.shell("shell", "input", "keyevent", "KEYCODE_HOME")
        time.sleep(2.5)
        bg_pid = self.adb.pidof(pkg)
        stop_log = self.lifecycle_log()
        has_on_stop = "LIFECYCLE_ON_STOP" in stop_log

        # Bring the existing activity back to front without creating a second instance.
        self.adb.shell("shell", "am", "start", "--activity-single-top", "-n", self.component, check=False)
        time.sleep(2.5)
        fg_pid = self.adb.pidof(pkg)
        fg_log = self.lifecycle_log()
        after_starts = fg_log.count("LIFECYCLE_ON_START")

        result = {
            "pidBeforeHome": before_pid,
            "pidInBackground": bg_pid,
            "pidAfterReturn": fg_pid,
            "pidSurvived": bool(before_pid) and bg_pid == before_pid and fg_pid == before_pid,
            "lifecycleLogSeen": bool(stop_log or fg_log),
            "onStopLogged": has_on_stop,
            "onStartCountBefore": before_starts,
            "onStartCountAfter": after_starts,
            "onStartIncreased": after_starts > before_starts,
            "lifecycleLogTail": fg_log.splitlines()[-8:],
        }
        self.metrics["lifecycle"] = result
        (Path(self.args.work_dir) / "lifecycle.json").write_text(
            json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8"
        )
        if self.args.skip_lifecycle_check:
            return
        if not result["pidSurvived"]:
            raise AssertionError(f"App process did not survive background roundtrip: {result}")
        if result["lifecycleLogSeen"] and (not has_on_stop or after_starts <= before_starts):
            raise AssertionError(f"Lifecycle ON_STOP/ON_START not recorded as expected: {result}")

    def restore_network(self) -> None:
        if not self.network_modified:
            return
        try:
            target = self.orig_airplane if self.orig_airplane in ("0", "1") else "0"
            self.adb.shell("shell", "settings", "put", "global", "airplane_mode_on", target, check=False)
            mode = "enable" if target == "1" else "disable"
            self.adb.shell("shell", "cmd", "connectivity", f"airplane-mode", mode, check=False)
        except Exception:
            pass
        try:
            self.adb.shell("shell", "svc", "wifi", "enable", check=False)
            self.adb.shell("shell", "svc", "data", "enable", check=False)
        except Exception:
            pass
        self.network_modified = False

    def enable_airplane_isolation(self) -> None:
        orig = self.adb.shell("shell", "settings", "get", "global", "airplane_mode_on", check=False).strip()
        self.orig_airplane = orig if orig in ("0", "1") else "0"
        self.network_modified = True
        steps: dict[str, str] = {}
        for label, cmd in [
            ("settingsPut", ("shell", "settings", "put", "global", "airplane_mode_on", "1")),
            ("airplaneEnable", ("shell", "cmd", "connectivity", "airplane-mode", "enable")),
            ("wifiDisable", ("shell", "svc", "wifi", "disable")),
            ("dataDisable", ("shell", "svc", "data", "disable")),
        ]:
            p = self.adb.shell_out(*cmd, check=False)
            steps[label] = f"rc={p.returncode} {(p.stderr or '').strip()[:120]}"
        time.sleep(1.5)
        self.metrics["offlineAirplane"] = steps

    def execute(self) -> dict[str, Any]:
        args = self.args
        work_dir = Path(args.work_dir)
        work_dir.mkdir(parents=True, exist_ok=True)

        fixtures = Path(args.fixtures)
        summary = p0_fixture_media.generate_fixtures(str(fixtures), force=args.regenerate_fixtures)
        self.metrics["fixtures"] = {"outDir": str(fixtures.resolve()), "videoBBytes": summary["videoBBytes"], "hlsTotalBytes": summary["hlsTotalBytes"]}

        state = self.adb("get-state", check=False).stdout.strip()
        if state != "device":
            raise RuntimeError(f"Android device '{args.serial}' not ready (get-state={state!r}). Boot emulator first.")

        if not args.skip_install:
            apk = Path(args.apk)
            if not apk.is_file():
                raise FileNotFoundError(f"APK not found: {apk}. Build it with root's Gradle task before running this script.")
            self.adb("install", "-r", "-t", str(apk.resolve()), timeout=240)
        self.metrics["apkInstalled"] = not args.skip_install

        self.port = args.server_port or find_free_port()
        self.start_local_server()

        origin = f"http://127.0.0.1:{self.port}"
        self.metrics["serverOrigin"] = origin

        self.adb("reverse", f"tcp:{self.port}", f"tcp:{self.port}", timeout=30)
        rev_list = self.adb("reverse", "--list", check=False).stdout or ""
        if f"tcp:{self.port}" not in rev_list:
            raise RuntimeError(f"adb reverse not listed: {rev_list}")
        self.metrics["adbReverse"] = rev_list.strip()

        online_report: dict[str, Any] | None = None
        requested = [p for p in PHASE_ORDER if p in args.phase_list]

        for phase in requested:
            if phase == "online":
                online_report = self.run_phase("online", args.timeout, args.online_throttle_kbps)
                if not args.skip_lifecycle_check:
                    try:
                        self.lifecycle_check()
                    except Exception as exc:
                        self.metrics["lifecycleError"] = str(exc)
                        if not args.lenient_lifecycle:
                            raise
            elif phase == "resume":
                self.run_phase("resume", args.timeout, args.resume_throttle_kbps)
                online_bytes = (self.metrics["phases"].get("online", {}).get("http", {}) or {}).get("totalSentBytes")
                resume_http = self.metrics["phases"]["resume"]["http"]
                self.metrics["resumeHttpComparison"] = {
                    "onlineSentBytes": online_bytes,
                    "resumeSentBytes": resume_http["totalSentBytes"],
                    "resumeMp4RangeRequests": resume_http["mp4RangeRequests"],
                    "resumeTsRequests": resume_http["tsRequests"],
                }
            elif phase == "offline":
                # Kill process cold, close server socket, cut radios.
                self.adb.shell("shell", "am", "force-stop", args.package, check=False)
                for _ in range(20):
                    if not self.adb.pidof(args.package):
                        break
                    time.sleep(0.5)
                port_closed = self.stop_local_server()
                self.metrics["offlinePortClosed"] = port_closed
                if not port_closed:
                    raise RuntimeError(f"Local server port {self.port} still accepting connections after shutdown")
                if not args.skip_airplane:
                    self.enable_airplane_isolation()
                try:
                    self.run_phase_offline_only_server_closed(args.timeout)
                finally:
                    self.restore_network()
                    self.metrics["networkRestored"] = True

        self.metrics["passed"] = True
        return self.metrics

    def run_phase_offline_only_server_closed(self, timeout_s: float) -> dict[str, Any]:
        # Server is stopped, so read directly from device files without touching self.server.
        saved_server = self.server
        self.server = None
        try:
            return self._poll_device_report("offline", timeout_s)
        finally:
            self.server = saved_server

    def _poll_device_report(self, phase: str, timeout_s: float) -> dict[str, Any]:
        pkg = self.args.package
        self.adb.shell("shell", "run-as", pkg, "rm", "-f", f"files/p0-report-{self.run_id}-{phase}.json", check=False)
        start_ts = time.time()
        self.adb.shell(
            "shell", "am", "start", "-n", self.component,
            "--es", "phase", phase,
            "--es", "runId", self.run_id,
            "--es", "serverOrigin", f"http://127.0.0.1:{self.port}",
            "--ez", "reset", "false",
            timeout=30,
        )
        deadline = start_ts + timeout_s
        report: dict[str, Any] | None = None
        last_progress_log = time.time()
        while time.time() < deadline:
            raw = self.read_device_file(f"p0-report-{self.run_id}-{phase}.json").strip()
            if raw.startswith("{"):
                try:
                    cand = json.loads(raw)
                    if cand.get("finished") is True and cand.get("phase", phase) == phase:
                        report = cand
                        break
                except json.JSONDecodeError:
                    pass
            if time.time() - last_progress_log > 15:
                last_progress_log = time.time()
                print(f"[android:{phase}] waiting for report... elapsed={int(time.time() - start_ts)}s", flush=True)
            time.sleep(2.0)

        elapsed = round(time.time() - start_ts, 2)
        screenshot_path = Path(self.args.work_dir) / f"{phase}-screen.png"
        self.adb.screenshot(screenshot_path)
        info: dict[str, Any] = {
            "elapsedSeconds": elapsed,
            "screenshot": str(screenshot_path) if screenshot_path.exists() else None,
        }
        if report is None:
            logcat = self.adb.logcat_tail()
            (Path(self.args.work_dir) / f"logcat-timeout-{phase}.txt").write_text(logcat, encoding="utf-8")
            info["timedOut"] = True
            self.metrics["phases"][phase] = info
            raise TimeoutError(f"Android offline phase timed out after {elapsed}s. Logcat tail:\n{logcat[-3000:]}")

        report_file = Path(self.args.work_dir) / f"report-{phase}.json"
        report_file.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        sm = report.get("metrics", {}) or {}
        info["allPassed"] = bool(report.get("allPassed"))
        info["steps"] = report.get("steps", [])
        info["scenarioMetrics"] = sm
        if "offlineMp4PosMs" in sm:
            self.metrics["offlineMp4PosMs"] = sm["offlineMp4PosMs"]
        if "offlineHlsPosMs" in sm:
            self.metrics["offlineHlsPosMs"] = sm["offlineHlsPosMs"]
        self.metrics["phases"][phase] = info
        print(f"[android:{phase}] finished allPassed={report.get('allPassed')} in {elapsed}s", flush=True)
        if not report.get("allPassed"):
            failed = [f"{s.get('name')}: {s.get('detail')}" for s in report.get("steps", []) if not s.get("passed")]
            raise AssertionError(f"Android offline allPassed=false:\n" + "\n".join(failed))
        return report


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description="Run Android emulator P0 three-phase verification.")
    p.add_argument("--fixtures", default=str(REPO_ROOT / "shared/build/p0-verification/fixtures"))
    p.add_argument("--work-dir", default=None)
    p.add_argument("--serial", default="emulator-5554")
    p.add_argument("--server-port", type=int, default=0, help="0 for auto free port")
    p.add_argument("--apk", default=str(REPO_ROOT / "androidApp/build/outputs/apk/debug/androidApp-debug.apk"))
    p.add_argument("--package", default=PKG_DEFAULT)
    p.add_argument("--activity", default=ACTIVITY_DEFAULT)
    p.add_argument("--adb", default=None)
    p.add_argument("--run-id", default=None, help="Alphanumeric run id (auto-generated if omitted)")
    p.add_argument("--phases", default="online,resume,offline")
    p.add_argument("--timeout", type=float, default=240.0)
    p.add_argument("--online-throttle-kbps", type=float, default=90.0)
    p.add_argument("--resume-throttle-kbps", type=float, default=180.0)
    p.add_argument("--skip-install", action="store_true")
    p.add_argument("--skip-airplane", action="store_true")
    p.add_argument("--skip-lifecycle-check", action="store_true")
    p.add_argument("--lenient-lifecycle", action="store_true", help="Record lifecycle mismatch without failing run")
    p.add_argument("--regenerate-fixtures", action="store_true")
    return p


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    if not args.work_dir:
        ts = time.strftime("%Y%m%d-%H%M%S")
        args.work_dir = str(REPO_ROOT / "shared/build/p0-verification" / f"android-{ts}")
    requested = [s.strip() for s in args.phases.split(",") if s.strip()]
    invalid = [p for p in requested if p not in PHASE_ORDER]
    if invalid:
        parser.error(f"Unknown phases: {invalid}")
    args.phase_list = requested

    runner = AndroidRunner(args)
    exit_code = 0
    try:
        runner.execute()
    except Exception as exc:
        exit_code = 1
        runner.metrics["passed"] = False
        runner.metrics["error"] = f"{type(exc).__name__}: {exc}"
        print(f"[android] FAILED: {type(exc).__name__}: {exc}", file=sys.stderr, flush=True)
        traceback.print_exc()
    finally:
        try:
            runner.stop_local_server()
        except Exception:
            pass
        try:
            runner.restore_network()
        except Exception:
            pass
        try:
            runner.adb("reverse", "--remove", f"tcp:{runner.port}", check=False, timeout=15)
        except Exception:
            pass
        work_dir = Path(args.work_dir)
        work_dir.mkdir(parents=True, exist_ok=True)
        (work_dir / "metrics.json").write_text(
            json.dumps(runner.metrics, ensure_ascii=False, indent=2), encoding="utf-8"
        )

    print("\n=== Android P0 Summary ===")
    print(f"runId={runner.run_id} workDir={args.work_dir} passed={runner.metrics.get('passed')}")
    for phase, info in runner.metrics.get("phases", {}).items():
        http = info.get("http") or {}
        print(
            f"  {phase:8s} allPassed={info.get('allPassed')} elapsed={info.get('elapsedSeconds')}s "
            f"reqs={http.get('totalRequests', '-')} range206={http.get('status206Count', '-')} "
            f"mp4Range={http.get('mp4RangeRequests', '-')}"
        )
    if runner.metrics.get("lifecycle"):
        lc = runner.metrics["lifecycle"]
        print(f"  lifecycle pidSurvived={lc.get('pidSurvived')} onStop={lc.get('onStopLogged')} onStartInc={lc.get('onStartIncreased')}")
    print(f"metrics: {Path(args.work_dir) / 'metrics.json'}")
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
