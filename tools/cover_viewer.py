#!/usr/bin/env python3
"""
Cat S22 Flip — Live 128x128 Cover Display Viewer & Screenshot Grabber
Zero external dependencies (Python 3 + built-in Tkinter + ADB).
Captures the 100% real hardware cover screen (Display 1, 128x128) via:
    adb exec-out screencap -d 1 -p
"""

import argparse
import datetime
import os
import subprocess
import sys
import threading
import time
import tkinter as tk
from tkinter import ttk

DISPLAY_ID = "1"
BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_SHOT_DIR = os.path.join(BASE_DIR, "docs", "screenshots")


def grab_raw_png(display_id: str = DISPLAY_ID) -> bytes | None:
    try:
        res = subprocess.run(
            ["adb", "exec-out", "screencap", "-d", display_id, "-p"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            timeout=10,
            creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0,
        )
        if res.returncode == 0 and res.stdout.startswith(b"\x89PNG"):
            return res.stdout
    except Exception:
        pass
    return None


def send_adb_key(keycode: str, longpress: bool = False) -> None:
    def _run():
        cmd = ["adb", "shell", "input", "keyevent"]
        if longpress:
            cmd.append("--longpress")
        cmd.append(keycode)
        try:
            subprocess.run(
                cmd,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                timeout=3,
                creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0,
            )
        except Exception:
            pass

    threading.Thread(target=_run, daemon=True).start()


def save_scaled_png_cli(out_path: str, scale: int = 3) -> int:
    data = grab_raw_png()
    if not data:
        print("ERROR: Could not capture Display 1 from Cat S22 Flip via ADB.", file=sys.stderr)
        return 1
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    if scale <= 1:
        with open(out_path, "wb") as f:
            f.write(data)
    else:
        root = tk.Tk()
        root.withdraw()
        raw = tk.PhotoImage(data=data)
        zoomed = raw.zoom(scale, scale)
        zoomed.write(out_path, format="png")
        root.destroy()
    print(f"SAVED: {out_path} ({128 * scale}x{128 * scale})")
    return 0


class CoverViewerApp:
    def __init__(self, root: tk.Tk):
        self.root = root
        self.root.title("CAT S22 FLIP // LIVE COVER VIEWER (128x128)")
        self.root.configure(bg="#000703")
        self.root.resizable(False, False)

        self.running = True
        self.paused = False
        self.latest_png: bytes | None = None
        self.current_photo: tk.PhotoImage | None = None
        self.fps_count = 0
        self.fps_t0 = time.time()
        self.fps_val = 0.0

        # Header
        hdr = tk.Frame(root, bg="#04140a", highlightbackground="#33ff66", highlightthickness=1)
        hdr.pack(fill="x", padx=10, pady=(10, 6))
        tk.Label(
            hdr,
            text="CAT S22 FLIP · DISPLAY 1 LIVE (4x PIXEL-PERFECT)",
            bg="#04140a",
            fg="#33ff66",
            font=("Consolas", 10, "bold"),
            padx=8,
            pady=4,
        ).pack(side="left")
        self.status_lbl = tk.Label(
            hdr,
            text="CONNECTING...",
            bg="#04140a",
            fg="#facc15",
            font=("Consolas", 9, "bold"),
            padx=8,
        )
        self.status_lbl.pack(side="right")

        # Main 512x512 Cover Screen Bezel
        bezel = tk.Frame(root, bg="#000000", highlightbackground="#33ff66", highlightthickness=2, padx=4, pady=4)
        bezel.pack(padx=10, pady=4)
        self.screen_lbl = tk.Label(
            bezel,
            bg="#000603",
            fg="#33ff66",
            text="Waiting for Cat S22 Flip...\n(Display 1 · 128x128)",
            font=("Consolas", 11, "bold"),
            width=512,
            height=512,
            compound="center",
        )
        # Set pixel dimensions cleanly using a blank 512x512 PhotoImage initially
        self.blank_img = tk.PhotoImage(width=512, height=512)
        self.screen_lbl.configure(image=self.blank_img)
        self.screen_lbl.pack()

        # Remote 3-button controls
        ctrl = tk.Frame(root, bg="#000703")
        ctrl.pack(fill="x", padx=10, pady=(6, 4))

        def mk_btn(parent, text, cmd, bg="#062412", fg="#33ff66", width=12):
            return tk.Button(
                parent,
                text=text,
                command=cmd,
                bg=bg,
                fg=fg,
                activebackground="#33ff66",
                activeforeground="#000000",
                relief="solid",
                bd=1,
                font=("Consolas", 9, "bold"),
                width=width,
                cursor="hand2",
            )

        mk_btn(ctrl, "VOL+ (↑)", lambda: send_adb_key("KEYCODE_VOLUME_UP"), width=11).pack(side="left", padx=2)
        mk_btn(ctrl, "VOL- (↓)", lambda: send_adb_key("KEYCODE_VOLUME_DOWN"), width=11).pack(side="left", padx=2)
        mk_btn(ctrl, "● YELLOW", lambda: send_adb_key("285"), bg="#332800", fg="#facc15", width=11).pack(side="left", padx=2)
        mk_btn(ctrl, "HOLD MENU", lambda: send_adb_key("285", True), bg="#2a0a0d", fg="#ff4455", width=11).pack(side="left", padx=2)
        self.pause_btn = mk_btn(ctrl, "PAUSE", self.toggle_pause, width=8)
        self.pause_btn.pack(side="right", padx=2)

        # Screenshot save bar
        shot_bar = tk.Frame(root, bg="#04140a", highlightbackground="#166534", highlightthickness=1, padx=8, pady=6)
        shot_bar.pack(fill="x", padx=10, pady=(4, 10))

        tk.Label(shot_bar, text="NAME:", bg="#04140a", fg="#8ee8a6", font=("Consolas", 9, "bold")).pack(side="left")
        self.name_var = tk.StringVar(value="")
        self.name_entry = tk.Entry(
            shot_bar,
            textvariable=self.name_var,
            bg="#000803",
            fg="#c8ffd8",
            insertbackground="#33ff66",
            relief="solid",
            bd=1,
            font=("Consolas", 9),
            width=22,
        )
        self.name_entry.pack(side="left", padx=(4, 8))

        mk_btn(
            shot_bar,
            "▼ SAVE 384×384 (F5)",
            self.save_screenshot,
            bg="#33ff66",
            fg="#000000",
            width=20,
        ).pack(side="right")

        self.info_lbl = tk.Label(
            root,
            text=f"Folder: {DEFAULT_SHOT_DIR}  |  Keys: ↑/↓ Vol, Space Yellow, M Menu, F5 Save",
            bg="#000703",
            fg="#1e7a40",
            font=("Consolas", 8),
        )
        self.info_lbl.pack(pady=(0, 8))

        # Key bindings (only when name entry is not focused)
        self.root.bind("<Up>", lambda e: None if self.root.focus_get() == self.name_entry else send_adb_key("KEYCODE_VOLUME_UP"))
        self.root.bind("<Down>", lambda e: None if self.root.focus_get() == self.name_entry else send_adb_key("KEYCODE_VOLUME_DOWN"))
        self.root.bind("<space>", lambda e: None if self.root.focus_get() == self.name_entry else send_adb_key("285"))
        self.root.bind("m", lambda e: None if self.root.focus_get() == self.name_entry else send_adb_key("285", True))
        self.root.bind("<F5>", lambda e: self.save_screenshot())
        self.root.protocol("WM_DELETE_WINDOW", self.on_close)

        threading.Thread(target=self.capture_loop, daemon=True).start()
        self.ui_tick()

    def toggle_pause(self):
        self.paused = not self.paused
        self.pause_btn.configure(text="RESUME" if self.paused else "PAUSE")

    def capture_loop(self):
        while self.running:
            if not self.paused:
                png = grab_raw_png()
                if png:
                    self.latest_png = png
                    self.fps_count += 1
                    now = time.time()
                    if now - self.fps_t0 >= 1.0:
                        self.fps_val = self.fps_count / (now - self.fps_t0)
                        self.fps_count = 0
                        self.fps_t0 = now
            time.sleep(0.06)

    def ui_tick(self):
        if not self.running:
            return
        if self.latest_png and not self.paused:
            try:
                raw = tk.PhotoImage(data=self.latest_png)
                zoomed = raw.zoom(4, 4)
                self.current_photo = zoomed
                self.screen_lbl.configure(image=zoomed, text="")
                self.status_lbl.configure(text=f"LIVE · {self.fps_val:.1f} FPS", fg="#33ff66")
            except Exception:
                pass
        elif not self.latest_png:
            self.status_lbl.configure(text="NO DEVICE", fg="#ff3344")
        self.root.after(80, self.ui_tick)

    def save_screenshot(self):
        if not self.latest_png:
            self.info_lbl.configure(text="No frame captured yet!", fg="#ff3344")
            return
        os.makedirs(DEFAULT_SHOT_DIR, exist_ok=True)
        custom = self.name_var.get().strip()
        if custom:
            fname = custom if custom.lower().endswith(".png") else custom + ".png"
        else:
            fname = "cover_" + datetime.datetime.now().strftime("%Y%m%d_%H%M%S") + ".png"
        out_path = os.path.join(DEFAULT_SHOT_DIR, fname)
        try:
            raw = tk.PhotoImage(data=self.latest_png)
            zoomed = raw.zoom(3, 3)
            zoomed.write(out_path, format="png")
            self.info_lbl.configure(text=f"SAVED ✓ {out_path} (384x384)", fg="#33ff66")
        except Exception as e:
            self.info_lbl.configure(text=f"SAVE ERROR: {e}", fg="#ff3344")

    def on_close(self):
        self.running = False
        self.root.destroy()


def main():
    parser = argparse.ArgumentParser(description="Cat S22 Flip Live Cover Viewer & Screenshot Grabber")
    parser.add_argument("--grab", help="Capture a single real screenshot to the given PNG path and exit")
    parser.add_argument("--scale", type=int, default=3, help="Pixel-perfect integer zoom factor for --grab (default: 3 -> 384x384)")
    args = parser.parse_args()

    if args.grab:
        sys.exit(save_scaled_png_cli(args.grab, args.scale))

    root = tk.Tk()
    CoverViewerApp(root)
    root.mainloop()


if __name__ == "__main__":
    main()
