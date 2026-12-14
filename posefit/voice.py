"""Optional offline voice cues on Windows."""

import os
import subprocess
import time


class Voice:
    def __init__(self, cooldown_seconds=4):
        self.cooldown_seconds = cooldown_seconds
        self.last_spoken = float("-inf")
        self.process = None

    def speak(self, cue):
        now = time.monotonic()
        if now - self.last_spoken < self.cooldown_seconds:
            return
        if self.process is not None and self.process.poll() is None:
            return
        self.process = subprocess.Popen(
            [
                "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "Add-Type -AssemblyName System.Speech; "
                "$speaker = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                "$speaker.Speak($env:POSEFIT_VOICE_CUE)",
            ],
            env={**os.environ, "POSEFIT_VOICE_CUE": cue},
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            creationflags=subprocess.CREATE_NO_WINDOW,
        )
        self.last_spoken = now

    def close(self):
        if self.process is not None and self.process.poll() is None:
            self.process.terminate()
            self.process.wait()
