#!/usr/bin/env python3
"""iOS simulator three-phase P0 main-path orchestrator.

Phases (terminate + fresh launch per phase):
  1. online  (--p0-reset=true, throttled download -> mid-flight pause; Settings background roundtrip)
  2. resume  (--p0-reset=false, cold relaunch resume -> complete downloads)
  3. offline (--p0-reset=false, local server closed -> loopback connection refused -> offline reopen)

Never runs xcodebuild. Installs an existing .app built by the caller.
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

DEFAULT_UDID = "EF7A2C18-B96F-429F-9500-208999CA9E04"
DEFAULT_BUNDLE_ID = "com.app.mrds.Mrds"
DEFAULT_APP_PATH = "/tmp/mrds-ios-p0-derived/Build/Products/Debug-iphonesimulator/Mrds.app"
PHASE_ORDER = ("online", "resume", "offline")


def find_xcrun() -> str:
    return shutil.which("xcrun") or "/usr/bin/xcrun"


def run_cmd(cmd: list[str], timeout: float = 60.0, check: bool = True) -> subprocess.CompletedProcess[str]:
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    if check and proc.returncode != 0:
        raise RuntimeError(f"Command failed ({proc.returncode}): {' '.join(cmd)}\nstdout={proc.stdout}\nstderr={proc.stderr}")
    return proc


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


def find_report(
    data_container: str,
    run_id: str,
    phase: str,
    not_before_mtime: float = 0.0,
) -> tuple[str, dict[str, Any]] | None:
    """Content-matched report lookup (independent of exact directory spelling)."""
    root = Path(data_container)
    search_dirs = [root / "Library" / "Application Support", root / "Documents", root / "Library"]
    candidates: list[tuple[float, Path, dict[str, Any]]] = []
    seen: set[Path] = set()
    for base in search_dirs:
        if not base.is_dir():
            continue
        for dirpath, _dirnames, filenames in os.walk(base):
            for name in filenames:
                if not name.endswith(".json"):
                    continue
                full = Path(dirpath) / name
                if full in seen:
                    continue
                seen.add(full)
                try:
                    st = full.stat()
                    if st.st_size > 5 * 1024 * 1024 or st.st_mtime < not_before_mtime - 1.0:
                        continue
                    obj = json.loads(full.read_text(encoding="utf-8"))
                except Exception:
                    continue
                if (
                    isinstance(obj, dict)
                    and obj.get("runId") == run_id
                    and obj.get("phase") == phase
                    and obj.get("finished") is True
                ):
                    candidates.append((st.st_mtime, full, obj))
    if not candidates:
        return None
    candidates.sort(key=lambda item: item[0], reverse=True)
    _, path, obj = candidates[0]
    return str(path), obj


class IOSRunner:
    def __init__(self, args: argparse.Namespace) -> None:
        self.args = args
        self.xcrun = find_xcrun()
        self.udid = args.udid
        self.bundle_id = args.bundle_id
        self.run_id = args.run_id or ("p0" + uuid.uuid4().hex[:10])
        self.server: p0_local_server.P0HTTPServer | None = None
        self.server_thread: threading.Thread | None = None
        self.port = 0
        self.control_path = ""
        self.metrics: dict[str, Any] = {
            "platform": "ios",
            "udid": self.udid,
            "bundleId": self.bundle_id,
            "runId": self.run_id,
            "phases": {},
        }

    def simctl(self, *args: str, timeout: float = 60.0, check: bool = True) -> str:
        return run_cmd([self.xcrun, "simctl", *args], timeout=timeout, check=check).stdout.strip()

    def ensure_booted(self) -> None:
        out = self.simctl("list", "devices", "-j", timeout=60)
        data = json.loads(out)
        found_state = None
        for _runtime, devices in (data.get("devices") or {}).items():
            for dev in devices:
                if dev.get("udid") == self.udid:
                    found_state = dev.get("state")
                    break
            if found_state:
                break
        if found_state is None:
            raise RuntimeError(f"Simulator UDID {self.udid} not found in `xcrun simctl list devices`")
        if found_state != "Booted":
            self.simctl("boot", self.udid, timeout=120)
            self.simctl("bootstatus", self.udid, "-b", timeout=240)

    def app_pids(self) -> list[int]:
        out = self.simctl("spawn", self.udid, "launchctl", "list", check=False, timeout=30)
        pids: list[int] = []
        for line in out.splitlines():
            parts = line.split("\t")
            if len(parts) < 3:
                parts = line.split()
            if len(parts) >= 3 and parts[0].isdigit():
                label = parts[-1].strip()
                if label == self.bundle_id or label.startswith(f"UIKitApplication:{self.bundle_id}"):
                    pids.append(int(parts[0]))
        return pids

    def terminate_and_wait(self, timeout_s: float = 20.0) -> bool:
        self.simctl("terminate", self.udid, self.bundle_id, check=False)
        deadline = time.time() + timeout_s
        while time.time() < deadline:
            if not self.app_pids():
                time.sleep(0.5)
                return True
            time.sleep(0.5)
        return not self.app_pids()

    def data_container(self) -> str:
        path = self.simctl("get_app_container", self.udid, self.bundle_id, "data", timeout=30)
        if not os.path.isdir(path):
            raise RuntimeError(f"App data container not found for {self.bundle_id}: {path}")
        return path

    def screenshot(self, dest: Path) -> bool:
        dest.parent.mkdir(parents=True, exist_ok=True)
        p = run_cmd([self.xcrun, "simctl", "io", self.udid, "screenshot", str(dest)], timeout=45, check=False)
        return p.returncode == 0 and dest.is_file() and dest.stat().st_size > 0

    def process_alive_summary(self) -> str:
        p = run_cmd([self.xcrun, "simctl", "spawn", self.udid, "launchctl", "list"], timeout=30, check=False)
        lines = [ln for ln in p.stdout.splitlines() if self.bundle_id in ln]
        return "\n".join(lines[:10]) or "(bundle id not in launchctl list)"

    def write_control(self, obj: dict[str, Any]) -> None:
        tmp = self.control_path + ".tmp"
        Path(tmp).write_text(json.dumps(obj), encoding="utf-8")
        os.replace(tmp, self.control_path)

    def start_local_server(self) -> None:
        work_dir = Path(self.args.work_dir)
        self.control_path = str(work_dir / "control.json")
        self.write_control({"throttleKbps": self.args.online_throttle_kbps})
        log_path = str(work_dir / "requests.jsonl")
        Path(log_path).write_text("", encoding="utf-8")
        self.server = p0_local_server.make_server(
            str(Path(self.args.fixtures).resolve()),
            self.port,
            log_path=log_path,
            control_path=self.control_path,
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
        try:
            with socket.create_connection(("127.0.0.1", self.port), timeout=1.0):
                return False
        except OSError:
            return True

    def launch_phase(self, phase: str) -> tuple[float, int]:
        reset = phase == "online"
        origin = f"http://127.0.0.1:{self.port}"
        args = [
            self.xcrun, "simctl", "launch", self.udid, self.bundle_id,
            "--mrds-p0-selftest",
            f"--p0-phase={phase}",
            f"--p0-run={self.run_id}",
            f"--p0-origin={origin}",
            f"--p0-reset={'true' if reset else 'false'}",
        ]
        proc = run_cmd(args, timeout=30)
        launched_ts = time.time()
        print(f"[ios:{phase}] launched: {proc.stdout.strip()}", flush=True)
        pid = 0
        for token in proc.stdout.replace(":", " ").split():
            if token.isdigit():
                pid = int(token)
                break
        return launched_ts, pid

    def run_phase(self, phase: str, data_container: str, timeout_s: float, throttle_kbps: float | None = None) -> dict[str, Any]:
        self.terminate_and_wait()
        # Remove any stale report files matching this run/phase in candidate dirs so mtime cannot confuse.
        for base in (Path(data_container) / "Library" / "Application Support", Path(data_container) / "Documents"):
            if base.is_dir():
                for p in base.rglob(f"p0-report-*{phase}*.json"):
                    try:
                        p.unlink()
                    except OSError:
                        pass

        if throttle_kbps is not None and self.server is not None:
            self.write_control({"throttleKbps": 0 if phase == "online" else throttle_kbps})

        records_start = self.server.record_count() if self.server is not None else 0
        launched_ts, pid = self.launch_phase(phase)
        deadline = launched_ts + timeout_s
        last_progress_log = time.time()
        report: dict[str, Any] | None = None
        report_path: str | None = None

        while time.time() < deadline:
            found = find_report(data_container, self.run_id, phase, launched_ts)
            if found is not None:
                report_path, report = found
                break
            if time.time() - last_progress_log > 15:
                last_progress_log = time.time()
                print(
                    f"[ios:{phase}] waiting for report... elapsed={int(time.time() - launched_ts)}s alive={bool(self.app_pids())}",
                    flush=True,
                )
            time.sleep(2.0)

        elapsed = round(time.time() - launched_ts, 2)
        http_stats = None
        if self.server is not None:
            http_stats = request_stats(self.server.get_records()[records_start:])
        screenshot_path = Path(self.args.work_dir) / f"{phase}-screen.png"
        self.screenshot(screenshot_path)

        info: dict[str, Any] = {
            "launchPid": pid,
            "elapsedSeconds": elapsed,
            "recordsOffset": records_start,
            "http": http_stats,
            "reportPath": report_path,
            "screenshot": str(screenshot_path) if screenshot_path.exists() else None,
        }

        if report is None:
            info["timedOut"] = True
            info["launchctlSummary"] = self.process_alive_summary()
            self.metrics["phases"][phase] = info
            fail_shot = Path(self.args.work_dir) / f"fail-{phase}.png"
            self.screenshot(fail_shot)
            raise TimeoutError(
                f"iOS phase '{phase}' timed out after {elapsed}s. launchctl={info['launchctlSummary']}"
            )

        saved_copy = Path(self.args.work_dir) / f"report-{phase}.json"
        saved_copy.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        info["allPassed"] = bool(report.get("allPassed"))
        info["steps"] = report.get("steps", [])
        info["scenarioMetrics"] = report.get("metrics", {})
        self.metrics["phases"][phase] = info
        print(f"[ios:{phase}] finished allPassed={report.get('allPassed')} in {elapsed}s", flush=True)

        if not report.get("allPassed"):
            failed = [f"{s.get('name')}: {s.get('detail')}" for s in report.get("steps", []) if not s.get("passed")]
            raise AssertionError(f"iOS phase '{phase}' allPassed=false:\n" + "\n".join(failed))
        return report

    def lifecycle_log_text(self, data_container: str) -> str:
        exact = (
            Path(data_container)
            / "Library" / "Application Support" / "mrds-p0" / self.run_id
            / f"p0-lifecycle-{self.run_id}.log"
        )
        if exact.is_file():
            return exact.read_text(encoding="utf-8", errors="replace")
        for lf in Path(data_container).rglob(f"p0-lifecycle-{self.run_id}.log"):
            if lf.is_file():
                return lf.read_text(encoding="utf-8", errors="replace")
        return ""

    def lifecycle_check(self, data_container: str) -> None:
        pids_before = self.app_pids()
        log_before = self.lifecycle_log_text(data_container)
        starts_before = log_before.count("LIFECYCLE_ON_START")

        # Push Mrds to background with Settings (or MobileSafari fallback).
        p = run_cmd([self.xcrun, "simctl", "launch", self.udid, "com.apple.Preferences"], timeout=30, check=False)
        if p.returncode != 0:
            run_cmd([self.xcrun, "simctl", "launch", self.udid, "com.apple.mobilesafari"], timeout=30, check=False)
        time.sleep(2.5)
        bg_shot = Path(self.args.work_dir) / "background-screen.png"
        self.screenshot(bg_shot)
        pids_in_bg = self.app_pids()
        log_bg = self.lifecycle_log_text(data_container)
        has_on_stop = "LIFECYCLE_ON_STOP" in log_bg

        # Bring Mrds back to front WITHOUT extra arguments so we do not restart the scenario.
        run_cmd([self.xcrun, "simctl", "launch", self.udid, self.bundle_id], timeout=30, check=False)
        time.sleep(2.5)
        pids_after = self.app_pids()
        log_after = self.lifecycle_log_text(data_container)
        starts_after = log_after.count("LIFECYCLE_ON_START")

        # Check report file still present on disk.
        still_has_report = find_report(data_container, self.run_id, "online") is not None

        result = {
            "pidsBefore": pids_before,
            "pidsInBackground": pids_in_bg,
            "pidsAfterReturn": pids_after,
            "aliveInBackground": bool(pids_in_bg),
            "runningAfterReturn": bool(pids_after),
            "samePidAfterReturn": bool(set(pids_before) & set(pids_after)),
            "reportStillPresent": still_has_report,
            "onStopLogged": has_on_stop,
            "onStartCountBefore": starts_before,
            "onStartCountAfter": starts_after,
            "onStartIncreased": starts_after > starts_before,
            "backgroundScreenshot": str(bg_shot) if bg_shot.exists() else None,
            "lifecycleLogTail": log_after.splitlines()[-8:],
        }
        self.metrics["lifecycle"] = result
        if not result["runningAfterReturn"] or not still_has_report:
            raise AssertionError(f"iOS lifecycle background/foreground check failed: {result}")
        if not self.args.lenient_lifecycle:
            if log_after and (not has_on_stop or starts_after <= starts_before):
                raise AssertionError(f"iOS lifecycle ON_STOP/ON_START not recorded as expected: {result}")

    def execute(self) -> dict[str, Any]:
        args = self.args
        work_dir = Path(args.work_dir)
        work_dir.mkdir(parents=True, exist_ok=True)

        fixtures = Path(args.fixtures)
        summary = p0_fixture_media.generate_fixtures(str(fixtures), force=args.regenerate_fixtures)
        self.metrics["fixtures"] = {
            "outDir": str(fixtures.resolve()),
            "videoBBytes": summary["videoBBytes"],
            "hlsTotalBytes": summary["hlsTotalBytes"],
        }

        self.ensure_booted()

        if not args.skip_install:
            app_path = Path(args.app_path)
            if not app_path.is_dir():
                raise FileNotFoundError(f"iOS .app bundle not found: {app_path}. Build it with xcodebuild first (root).")
            self.simctl("install", self.udid, str(app_path.resolve()), timeout=180)

        data_container = self.data_container()
        self.metrics["dataContainer"] = data_container

        self.port = args.server_port or find_free_port()
        self.start_local_server()

        requested = [p for p in PHASE_ORDER if p in args.phase_list]

        for phase in requested:
            if phase == "online":
                self.run_phase("online", data_container, args.timeout, args.online_throttle_kbps)
                if not args.skip_lifecycle_check:
                    self.lifecycle_check(data_container)
            elif phase == "resume":
                self.run_phase("resume", data_container, args.timeout, args.resume_throttle_kbps)
                online_bytes = (self.metrics["phases"].get("online", {}).get("http") or {}).get("totalSentBytes")
                resume_http = self.metrics["phases"]["resume"]["http"] or {}
                self.metrics["resumeHttpComparison"] = {
                    "onlineSentBytes": online_bytes,
                    "resumeSentBytes": resume_http.get("totalSentBytes"),
                    "resumeMp4RangeRequests": resume_http.get("mp4RangeRequests"),
                    "resumeTsRequests": resume_http.get("tsRequests"),
                }
            elif phase == "offline":
                self.terminate_and_wait()
                port_closed = self.stop_local_server()
                self.metrics["offlinePortClosed"] = port_closed
                if not port_closed:
                    raise RuntimeError(f"Local server port {self.port} still open after shutdown")
                self.run_phase("offline", data_container, max(args.timeout, 180.0), throttle_kbps=None)
                sm = (self.metrics["phases"]["offline"].get("scenarioMetrics") or {})
                if "offlineMp4PosMs" in sm:
                    self.metrics["offlineMp4PosMs"] = sm["offlineMp4PosMs"]
                if "offlineHlsPosMs" in sm:
                    self.metrics["offlineHlsPosMs"] = sm["offlineHlsPosMs"]

        self.metrics["passed"] = True
        return self.metrics


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description="Run iOS simulator P0 three-phase verification.")
    p.add_argument("--fixtures", default=str(REPO_ROOT / "shared/build/p0-verification/fixtures"))
    p.add_argument("--work-dir", default=None)
    p.add_argument("--udid", default=DEFAULT_UDID)
    p.add_argument("--bundle-id", default=DEFAULT_BUNDLE_ID)
    p.add_argument("--app-path", default=DEFAULT_APP_PATH)
    p.add_argument("--server-port", type=int, default=0, help="0 for auto free port")
    p.add_argument("--run-id", default=None, help="Alphanumeric run id (auto-generated if omitted)")
    p.add_argument("--phases", default="online,resume,offline")
    p.add_argument("--timeout", type=float, default=240.0)
    p.add_argument("--online-throttle-kbps", type=float, default=90.0)
    p.add_argument("--resume-throttle-kbps", type=float, default=180.0)
    p.add_argument("--skip-install", action="store_true")
    p.add_argument("--skip-lifecycle-check", action="store_true")
    p.add_argument("--lenient-lifecycle", action="store_true", help="Record lifecycle mismatch without failing run")
    p.add_argument("--regenerate-fixtures", action="store_true")
    return p


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    if not args.work_dir:
        ts = time.strftime("%Y%m%d-%H%M%S")
        args.work_dir = str(REPO_ROOT / "shared/build/p0-verification" / f"ios-{ts}")
    requested = [s.strip() for s in args.phases.split(",") if s.strip()]
    invalid = [p for p in requested if p not in PHASE_ORDER]
    if invalid:
        parser.error(f"Unknown phases: {invalid}")
    args.phase_list = requested

    runner = IOSRunner(args)
    exit_code = 0
    try:
        runner.execute()
    except Exception as exc:
        exit_code = 1
        runner.metrics["passed"] = False
        runner.metrics["error"] = f"{type(exc).__name__}: {exc}"
        print(f"[ios] FAILED: {type(exc).__name__}: {exc}", file=sys.stderr, flush=True)
        traceback.print_exc()
    finally:
        try:
            runner.stop_local_server()
        except Exception:
            pass
        work_dir = Path(args.work_dir)
        work_dir.mkdir(parents=True, exist_ok=True)
        (work_dir / "metrics.json").write_text(
            json.dumps(runner.metrics, ensure_ascii=False, indent=2), encoding="utf-8"
        )

    print("\n=== iOS P0 Summary ===")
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
        print(f"  lifecycle samePid={lc.get('samePidAfterReturn')} reportPresent={lc.get('reportStillPresent')}")
    print(f"metrics: {Path(args.work_dir) / 'metrics.json'}")
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
