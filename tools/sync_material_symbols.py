"""Rebuild MRDS's offline Material Symbols font. Run with Python and fonttools[woff]."""
from io import BytesIO
from pathlib import Path
import re
import urllib.request

from fontTools.fontBuilder import FontBuilder
from fontTools.ttLib import TTFont
from fontTools.pens.ttGlyphPen import TTGlyphPen

ROOT = Path(__file__).resolve().parents[1] / "shared/src/commonMain"
API = "https://fonts.googleapis.com/css2?family=Material+Symbols+Rounded:opsz,wght,FILL,GRAD@24,400,{},0&icon_names="
# Names are the ligatures published on fonts.google.com/icons. Only stateful icons need both fills.
ICONS = {
    "Appearance": "dark_mode",
    "Wifi": "wifi",
    "Storage": "storage",
    "Sort": "sort",
    "Pages": "book_2",
    "ArrowUp": "arrow_upward",
    "Home": "home",
    "Download": "download",
    "Person": "person",
    "Search": "search",
    "ArrowBack": "arrow_back",
    "ArrowForward": "arrow_forward",
    "Close": "close",
    "GridView": "grid_view",
    "ViewList": "view_list",
    "Bookmark": "bookmark",
    "Schedule": "schedule",
    "ChatBubble": "chat_bubble",
    "OpenInFull": "open_in_full",
    "CloseFullscreen": "fullscreen_exit",
    "Fullscreen": "fullscreen",
    "KeyboardArrowDown": "keyboard_arrow_down",
    "ChevronLeft": "chevron_left",
    "ChevronRight": "chevron_right",
    "PlayArrow": "play_arrow",
    "Pause": "pause",
    "Refresh": "refresh",
    "Settings": "settings",
    "WifiOff": "wifi_off",
    "ErrorOutline": "error",
    "CheckCircle": "check_circle",
    "History": "history",
    "Image": "image",
    "VideoLibrary": "video_library",
    "Description": "article",
    "MoreVert": "more_vert",
    "SwapVert": "swap_vert",
    "Check": "check",
    "Folder": "folder",
    "Videocam": "videocam",
    "PhotoLibrary": "photo_library",
    "FormatSize": "format_size",
    "MoreHoriz": "more_horiz",
    "Sunny": "sunny",
    "Book": "menu_book",
}
BOTH = {"Home", "Download", "Person", "GridView", "ViewList", "Schedule", "ChatBubble",
        "Appearance", "Pages", "Settings", "Wifi", "Storage", "Description", "PlayArrow", "Bookmark"}
SOLID = {"CheckCircle", "Pause"}


def fetch(fill):
    url = API.format(fill) + ",".join(sorted(ICONS.values()))
    css = urllib.request.urlopen(url, timeout=30).read().decode()
    src = re.search(r"url\((https://fonts\.gstatic\.com/[^)]+)\)", css)[1]
    return TTFont(BytesIO(urllib.request.urlopen(src, timeout=30).read()))


def symbols(font):
    # Resolve the font's ligatures and static FILL substitutions before removing GSUB.
    chars = {glyph: chr(code) for code, glyph in font.getBestCmap().items()}
    names, substitutions = {}, {}
    for lookup in font["GSUB"].table.LookupList.Lookup:
        for sub in lookup.SubTable:
            table = getattr(sub, "ExtSubTable", sub)
            substitutions.update(getattr(table, "mapping", {}))
            for first, items in getattr(table, "ligatures", {}).items():
                for item in items:
                    name = "".join(chars.get(c, "?") for c in [first, *item.Component])
                    names[name] = item.LigGlyph
    return {name: substitutions.get(g, g) for name, g in names.items()}


def main():
    fonts = [fetch(0), fetch(1)]
    lookup = list(map(symbols, fonts))
    upm = fonts[0]["head"].unitsPerEm
    glyphs = {".notdef": TTGlyphPen(None).glyph()}
    metrics = {".notdef": (upm, 0)}
    cmap, entries = {}, []
    for key, name in ICONS.items():
        variants = (0, 1) if key in BOTH else (int(key in SOLID),)
        codes = []
        for fill in variants:
            font = fonts[fill]
            original = lookup[fill][name]
            glyph = font["glyf"][original]
            assert not glyph.isComposite() and glyph.numberOfContours > 0
            code = 0xE000 + len(cmap)
            label = f"uni{code:04X}"
            glyphs[label] = glyph
            metrics[label] = font["hmtx"][original]
            assert metrics[label][0] == upm
            cmap[code] = label
            codes.append(f"'\\u{code:04X}'")
        entries.append(f"    {key}({', '.join(codes)}),")

    builder = FontBuilder(upm, isTTF=True)
    builder.font.recalcTimestamp = False
    builder.font["head"].created = builder.font["head"].modified = 3800000000
    builder.setupGlyphOrder(list(glyphs))
    builder.setupCharacterMap(cmap)
    builder.setupGlyf(glyphs)
    builder.setupHorizontalMetrics(metrics)
    builder.setupHorizontalHeader(ascent=upm, descent=0)
    builder.setupOS2(sTypoAscender=upm, sTypoDescender=0, usWinAscent=upm, usWinDescent=0)
    builder.setupNameTable({
        "familyName": "MRDS Symbols Rounded", "styleName": "Regular",
        "copyright": fonts[0]["name"].getDebugName(0),
        "licenseDescription": "Apache License 2.0. Subset and remapped from Material Symbols Rounded.",
        "licenseInfoURL": "https://www.apache.org/licenses/LICENSE-2.0",
    })
    builder.setupPost()
    dest = ROOT / "composeResources/font/material_symbols_rounded.ttf"
    dest.parent.mkdir(exist_ok=True)
    builder.save(dest)
    target = ROOT / "kotlin/com/app/mrds/core/ui/icon/AppIcons.kt"
    target.write_text("""package com.app.mrds.core.ui.icon

// Generated together with material_symbols_rounded.ttf by tools/sync_material_symbols.py.
// Google Material Symbols Rounded, 24dp / 400 / grade 0. See files/material_symbols_LICENSE.txt.
internal enum class AppIcons(val glyph: Char, val filledGlyph: Char = glyph) {
""" + "\n".join(entries) + "\n}\n", encoding="utf8", newline="\n")
    print(f"{len(entries)} symbols, {len(cmap)} glyphs, {dest.stat().st_size} bytes")


if __name__ == "__main__":
    main()
