#!/usr/bin/env python3
"""Tiny adb + uiautomator helper used by the screenshot workflow.
Usage: ui.py tap "Text"  |  ui.py tapdesc "Content description"  |  ui.py has "Text"
"""
import re, subprocess, sys, time

def dump():
    for _ in range(5):
        try:
            subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True, timeout=15)
            out = subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True, timeout=10).stdout
            if "<hierarchy" in out:
                return out
        except subprocess.TimeoutExpired:
            pass
        time.sleep(1)
    return ""

def find(attr, value, xml):
    for m in re.finditer(r'<node [^>]*>', xml):
        node = m.group(0)
        a = re.search(attr + r'="([^"]*)"', node)
        if a and a.group(1).strip().lower().startswith(value.lower()):
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def main():
    cmd, value = sys.argv[1], sys.argv[2]
    attr = "content-desc" if cmd == "tapdesc" else "text"
    for _ in range(3):
        pos = find(attr, value, dump())
        if pos:
            if cmd != "has":
                subprocess.run(["adb", "shell", "input", "tap", str(pos[0]), str(pos[1])])
            print(f"{cmd} '{value}' at {pos}")
            return 0
        time.sleep(1.5)
    print(f"NOT FOUND: {value}", file=sys.stderr)
    return 1

if __name__ == "__main__":
    sys.exit(main())
