#!/usr/bin/env python3
"""Deterministic local media + HTML fixtures for the P0 main-path verification.

Produces:
  cover.jpg, img-long.jpg, img-b.jpg          (plain baseline JPEG, never encrypted)
  media/video-b.mp4                           (14s H.264 baseline MP4, ~2MB)
  media/hls/index.m3u8 + key.bin + seg_*.ts   (AES-128 VOD HLS, relative key/segment URIs)
  html/index.html, html/detail.html           (templates with {{ORIGIN}} placeholder)

Only PIL (optional image generation) and system ffmpeg are required.
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
from typing import Any

from PIL import Image, ImageDraw

FFMPEG = os.environ.get("FFMPEG_BIN") or shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"

TITLE = "P0 双视频与长图离线主链路"
POST_ID = "900001"
AUTHOR = "测试作者"
CATEGORY = "旅行"
KEY_HEX_IV = "0x11223344556677889900aabbccddeeff"

# Tags accepted by shared/src/commonMain/kotlin/com/app/mrds/core/media/HlsPlaylist.kt.
HLS_ALLOWED_PREFIX_TAGS = (
    "#EXT-X-TARGETDURATION:",
    "#EXT-X-VERSION:",
    "#EXT-X-MEDIA-SEQUENCE:",
    "#EXT-X-PLAYLIST-TYPE:",
    "#EXT-X-PROGRAM-DATE-TIME:",
    "#EXT-X-KEY:",
    "#EXTINF:",
)
HLS_ALLOWED_EXACT_TAGS = {
    "#EXT-X-INDEPENDENT-SEGMENTS",
    "#EXT-X-DISCONTINUITY",
    "#EXT-X-ENDLIST",
}

MANIFEST_NAME = ".p0-fixtures-manifest.json"
REQUIRED_FILES = (
    "cover.jpg",
    "img-long.jpg",
    "img-b.jpg",
    "media/video-b.mp4",
    "media/hls/index.m3u8",
    "media/hls/key.bin",
    "html/index.html",
    "html/detail.html",
)


def _draw_gradient(width: int, height: int, top: tuple[int, int, int], bottom: tuple[int, int, int]) -> Image.Image:
    img = Image.new("RGB", (width, height), top)
    draw = ImageDraw.Draw(img)
    for y in range(height):
        t = y / max(1, height - 1)
        color = tuple(int(round(top[c] + (bottom[c] - top[c]) * t)) for c in range(3))
        draw.line([(0, y), (width, y)], fill=color)
    return img


def _overlay_shapes(img: Image.Image, seed: int) -> Image.Image:
    base = img.convert("RGBA")
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    w, h = base.size
    palette = [
        (255, 196, 92, 150),
        (64, 210, 190, 135),
        (255, 105, 130, 130),
        (90, 140, 255, 140),
        (245, 245, 245, 95),
    ]
    count = 10 if h < 1000 else 26
    for i in range(count):
        frac = (i + seed) / max(1, count)
        cy = int(h * ((frac * 0.83 + 0.05 * seed) % 1.0))
        cx = int(w * ((frac * 1.7 + 0.13 * seed) % 0.85))
        rw = int(w * (0.12 + 0.04 * ((i + seed) % 4)))
        rh = int(max(30, min(h * 0.08, w * 0.15)))
        color = palette[(i + seed) % len(palette)]
        if i % 2 == 0:
            d.rounded_rectangle([cx - rw, cy - rh, cx + rw, cy + rh], radius=rh // 2, fill=color)
        else:
            d.ellipse([cx - rw, cy - rh, cx + rw, cy + rh], fill=color)
    merged = Image.alpha_composite(base, layer).convert("RGB")
    return merged


def _save_jpegs(root: Path) -> dict[str, int]:
    cover = _overlay_shapes(_draw_gradient(800, 450, (22, 62, 110), (110, 200, 210)), seed=1)
    long_img = _overlay_shapes(_draw_gradient(800, 2200, (26, 32, 68), (235, 128, 84)), seed=3)
    img_b = _overlay_shapes(_draw_gradient(800, 450, (80, 24, 64), (238, 158, 62)), seed=5)

    sizes: dict[str, int] = {}
    for name, im in (("cover.jpg", cover), ("img-long.jpg", long_img), ("img-b.jpg", img_b)):
        p = root / name
        im.save(p, format="JPEG", quality=90, progressive=False, optimize=False)
        with Image.open(p) as check:
            # Sanity: must be baseline JPEG (SOF0, marker 0xFFC0), never progressive.
            marker = check.info.get("progressive") or check.info.get("progression")
            if marker:
                raise RuntimeError(f"Expected baseline JPEG, got progressive: {p}")
        sizes[name] = p.stat().st_size
    return sizes


def _run_ffmpeg(args: list[str], timeout: int = 180) -> None:
    cmd = [FFMPEG, "-y", "-v", "error", *args]
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    if proc.returncode != 0:
        raise RuntimeError(f"ffmpeg failed ({proc.returncode}): {' '.join(cmd)}\n{proc.stderr}")


def _encode_mp4(out_path: Path, seconds: int, hue_shift: int | None = None) -> None:
    vf = "testsrc2=size=640x360:rate=12"
    if hue_shift is not None:
        vf += f",hue=h={hue_shift}"
    _run_ffmpeg([
        "-f", "lavfi", "-i", vf,
        "-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo",
        "-t", str(seconds),
        "-c:v", "libx264", "-preset", "ultrafast",
        "-profile:v", "baseline", "-level", "3.0", "-pix_fmt", "yuv420p",
        "-g", "12", "-keyint_min", "12",
        "-b:v", "1200k", "-maxrate", "1200k", "-bufsize", "2400k",
        "-c:a", "aac", "-b:a", "32k", "-shortest",
        "-movflags", "+faststart",
        str(out_path),
    ])


def _is_hls_line_allowed(line: str) -> bool:
    if not line.startswith("#EXT-X-"):
        return True
    if line in HLS_ALLOWED_EXACT_TAGS:
        return True
    return line.startswith(HLS_ALLOWED_PREFIX_TAGS)


def _build_encrypted_hls(root: Path, hls_dir: Path) -> dict[str, Any]:
    hls_dir.mkdir(parents=True, exist_ok=True)
    for old in hls_dir.glob("seg_*.ts"):
        old.unlink()

    src_mp4 = root / "media" / "video-a-src.tmp.mp4"
    _encode_mp4(src_mp4, seconds=12, hue_shift=110)
    try:
        key_path = hls_dir / "key.bin"
        key_path.write_bytes(bytes(range(16)))

        with tempfile.NamedTemporaryFile("w", suffix=".txt", dir=str(hls_dir), delete=False, encoding="utf-8") as tf:
            # Line 1 is the URI embedded into the m3u8 EXT-X-KEY tag (relative to playlist).
            tf.write("key.bin\n")
            tf.write(str(key_path.resolve()) + "\n")
            # ffmpeg crypto protocol expects 32 hex digits without 0x (it emits IV=0x... in m3u8 itself).
            tf.write(KEY_HEX_IV.removeprefix("0x") + "\n")
            keyinfo_path = tf.name

        try:
            _run_ffmpeg([
                "-i", str(src_mp4),
                "-c", "copy",
                "-hls_time", "3",
                "-hls_playlist_type", "vod",
                "-hls_key_info_file", keyinfo_path,
                "-hls_segment_filename", str(hls_dir / "seg_%03d.ts"),
                str(hls_dir / "index.m3u8"),
            ])
        finally:
            if os.path.exists(keyinfo_path):
                os.unlink(keyinfo_path)
    finally:
        if src_mp4.exists():
            src_mp4.unlink()

    m3u8_path = hls_dir / "index.m3u8"
    raw_lines = m3u8_path.read_text(encoding="utf-8").splitlines()
    filtered: list[str] = []
    removed_tags: list[str] = []
    for line in raw_lines:
        stripped = line.strip()
        if not stripped:
            continue
        if not _is_hls_line_allowed(stripped):
            removed_tags.append(stripped)
            continue
        filtered.append(stripped)

    text = "\n".join(filtered) + "\n"
    m3u8_path.write_text(text, encoding="utf-8")

    # Validate against the exact HlsPlaylist.parse contract.
    if not filtered or filtered[0] != "#EXTM3U":
        raise RuntimeError("HLS playlist missing #EXTM3U header")
    if "#EXT-X-ENDLIST" not in filtered:
        raise RuntimeError("HLS playlist missing #EXT-X-ENDLIST")
    if not any(line.startswith("#EXT-X-KEY:METHOD=AES-128") for line in filtered):
        raise RuntimeError("HLS playlist missing AES-128 EXT-X-KEY")
    for line in filtered:
        if line.startswith("#EXT-X-KEY:"):
            if 'URI="key.bin"' not in line or "://" in line:
                raise RuntimeError(f"Unexpected HLS key URI line: {line}")
        elif not line.startswith("#"):
            if "://" in line or "/" in line or not line.endswith(".ts"):
                raise RuntimeError(f"Non-relative or non-ts segment URI in playlist: {line}")
            if not (hls_dir / line).is_file():
                raise RuntimeError(f"Playlist references missing segment: {line}")

    segments = sorted(p.name for p in hls_dir.glob("seg_*.ts"))
    if not segments:
        raise RuntimeError("No HLS segments generated")
    total_hls_bytes = m3u8_path.stat().st_size + key_path.stat().st_size + sum(
        (hls_dir / s).stat().st_size for s in segments
    )
    return {
        "segments": segments,
        "segmentCount": len(segments),
        "totalBytes": total_hls_bytes,
        "removedTags": removed_tags,
        "m3u8": text,
    }


def _write_html(root: Path) -> None:
    html_dir = root / "html"
    html_dir.mkdir(parents=True, exist_ok=True)

    index_html = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <title>{TITLE} - 列表</title>
  <meta itemprop="url mainEntityOfPage" content="{{{{ORIGIN}}}}/archives/{POST_ID}/">
  <meta itemprop="image" content="{{{{ORIGIN}}}}/cover.jpg">
</head>
<body>
  <main class="archive-list">
    <article>
      <div class="post-card">
        <meta itemprop="url mainEntityOfPage" content="{{{{ORIGIN}}}}/archives/{POST_ID}/">
        <meta itemprop="image" content="{{{{ORIGIN}}}}/cover.jpg">
        <a class="post-card-cover" href="{{{{ORIGIN}}}}/archives/{POST_ID}/" title="{TITLE}">
          <img src="{{{{ORIGIN}}}}/cover.jpg" alt="{TITLE}">
        </a>
        <h2 class="post-card-title"><a href="{{{{ORIGIN}}}}/archives/{POST_ID}/">{TITLE}</a></h2>
        <div class="post-card-info"><span itemprop="author">{AUTHOR}</span><span>{CATEGORY}</span></div>
      </div>
    </article>
  </main>
</body>
</html>
"""

    detail_html = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <title>{TITLE}</title>
  <meta itemprop="url mainEntityOfPage" content="{{{{ORIGIN}}}}/archives/{POST_ID}/">
  <meta itemprop="datePublished" content="2026-12-24T10:00:00+08:00">
</head>
<body>
  <article>
    <h1 class="post-title">{TITLE}</h1>
    <div class="post-meta"><a href="{{{{ORIGIN}}}}/author/a01/">{AUTHOR}</a><a href="{{{{ORIGIN}}}}/category/travel/">{CATEGORY}</a></div>
    <div class="post-content" itemprop="articleBody">
      <p>第一段主链路正文，记录开始的位置与阅读锚点。</p>
      <img src="{{{{ORIGIN}}}}/cover.jpg" alt="封面图">
      <div class="dplayer" data-video_id="vidhls" data-config='{{"video":{{"url":"{{{{ORIGIN}}}}/media/hls/index.m3u8"}}}}'></div>
      <p>第二段正文，位于第一段视频之后。</p>
      <img src="{{{{ORIGIN}}}}/img-long.jpg" alt="长图样本">
      <div class="dplayer" data-video_id="vidmp4" data-config='{{"video":{{"url":"{{{{ORIGIN}}}}/media/video-b.mp4"}}}}'></div>
      <p>第三段收尾正文。</p>
      <img src="{{{{ORIGIN}}}}/img-b.jpg" alt="尾图">
      <div class="tags"><a href="{{{{ORIGIN}}}}/tag/p0check/">P0验证</a></div>
    </div>
  </article>
</body>
</html>
"""
    (html_dir / "index.html").write_text(index_html, encoding="utf-8")
    (html_dir / "detail.html").write_text(detail_html, encoding="utf-8")


def _collect_summary(root: Path, extra: dict[str, Any] | None = None) -> dict[str, Any]:
    files: dict[str, dict[str, Any]] = {}
    for rel in REQUIRED_FILES:
        p = root / rel
        if not p.is_file():
            raise FileNotFoundError(f"Missing fixture file: {p}")
        files[rel] = {"path": rel, "bytes": p.stat().st_size}

    seg_files = sorted(p.name for p in (root / "media" / "hls").glob("seg_*.ts"))
    hls_bytes = (
        (root / "media" / "hls" / "index.m3u8").stat().st_size
        + (root / "media" / "hls" / "key.bin").stat().st_size
        + sum((root / "media" / "hls" / s).stat().st_size for s in seg_files)
    )
    summary: dict[str, Any] = {
        "outDir": str(root),
        "postId": POST_ID,
        "files": files,
        "sizes": {rel: info["bytes"] for rel, info in files.items()},
        "videoBBytes": files["media/video-b.mp4"]["bytes"],
        "hlsSegmentCount": len(seg_files),
        "hlsSegments": seg_files,
        "hlsTotalBytes": hls_bytes,
    }
    if extra:
        summary["extra"] = extra
    return summary


def generate_fixtures(out_dir: str, force: bool = False) -> dict[str, Any]:
    root = Path(out_dir).resolve()
    root.mkdir(parents=True, exist_ok=True)
    manifest_path = root / MANIFEST_NAME

    if not force and all((root / rel).is_file() for rel in REQUIRED_FILES):
        if manifest_path.is_file():
            try:
                cached = json.loads(manifest_path.read_text(encoding="utf-8"))
                if isinstance(cached, dict) and "sizes" in cached:
                    cached["outDir"] = str(root)
                    return cached
            except Exception:
                pass

    if not Path(FFMPEG).exists():
        raise RuntimeError(f"ffmpeg not found at {FFMPEG}; set FFMPEG_BIN")

    _save_jpegs(root)
    mp4_path = root / "media" / "video-b.mp4"
    mp4_path.parent.mkdir(parents=True, exist_ok=True)
    _encode_mp4(mp4_path, seconds=14)

    # Ensure MP4 is large enough (~2MB) that throttled download can be paused mid-flight.
    if mp4_path.stat().st_size < 900_000:
        _run_ffmpeg([
            "-i", str(mp4_path), "-c", "copy", str(mp4_path.with_suffix(".copy.mp4")),
        ])
        mp4_path.with_suffix(".copy.mp4").unlink(missing_ok=True)
        # Re-encode with higher bitrate floor by looping pattern at higher target bitrate.
        _run_ffmpeg([
            "-f", "lavfi", "-i", "testsrc2=size=640x360:rate=12",
            "-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo",
            "-t", "14",
            "-c:v", "libx264", "-preset", "ultrafast",
            "-profile:v", "baseline", "-level", "3.0", "-pix_fmt", "yuv420p",
            "-g", "12", "-keyint_min", "12",
            "-b:v", "1800k", "-minrate", "1400k", "-maxrate", "1800k", "-bufsize", "3600k",
            "-c:a", "aac", "-b:a", "32k", "-shortest",
            "-movflags", "+faststart",
            str(mp4_path),
        ])

    hls_info = _build_encrypted_hls(root, root / "media" / "hls")
    _write_html(root)

    summary = _collect_summary(root, extra={"hlsRemovedTags": hls_info["removedTags"]})
    manifest_path.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    return summary


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate deterministic P0 media and HTML fixtures.")
    parser.add_argument("--out", required=True, help="Output fixture directory")
    parser.add_argument("--force", action="store_true", help="Regenerate even if fixtures already exist")
    args = parser.parse_args()
    summary = generate_fixtures(args.out, force=args.force)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
