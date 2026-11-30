#!/usr/bin/env python3
"""Oberflächentest im CI-Emulator (screenshots.yml): Name anlegen, eine Runde „Wie viele?“, „Zeig mal!“ legen,
Ergänzen, Übersicht und Querformat – und Screenshots sammeln."""
import os
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PAKET = "de.oejendorferdamm.dammblitz"
ORDNER = "screenshots"
os.makedirs(ORDNER, exist_ok=True)


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True)


def screenshot(name):
    daten = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    with open(os.path.join(ORDNER, name), "wb") as f:
        f.write(daten)
    print("Screenshot:", name)


def alle_knoten():
    for _ in range(4):
        if adb("shell", "uiautomator", "dump", "/data/local/tmp/d.xml").returncode == 0 and \
                adb("pull", "/data/local/tmp/d.xml", "/tmp/d.xml").returncode == 0:
            try:
                return list(ET.parse("/tmp/d.xml").iter("node"))
            except ET.ParseError:
                pass
        time.sleep(1)
    return []


def knoten(*namen, teil=False):
    for k in alle_knoten():
        t, d = k.get("text") or "", k.get("content-desc") or ""
        if t in namen or d in namen or (teil and any(n in t for n in namen)):
            return [int(v) for v in k.get("bounds").replace("][", ",").strip("[]").split(",")]
    return None


def tippe(*namen, teil=False):
    z = knoten(*namen, teil=teil)
    if z is None:
        print("WARNUNG: nicht gefunden:", namen, file=sys.stderr)
        return False
    adb("shell", "input", "tap", str((z[0] + z[2]) // 2), str((z[1] + z[3]) // 2))
    return True


def warte(*namen, sek=12, teil=False):
    ende = time.time() + sek
    while time.time() < ende:
        if knoten(*namen, teil=teil):
            return True
        time.sleep(0.5)
    print("WARNUNG: kam nicht:", namen, file=sys.stderr)
    return False


def start_sicher():
    """App wieder nach vorn holen, falls ein Schritt danebenging"""
    adb("shell", "am", "start", "-n", f"{PAKET}/.MainActivity")
    time.sleep(2)


def wisch_hoch():
    adb("shell", "input", "swipe", "760", "1700", "760", "500", "400")
    time.sleep(1)


adb("shell", "pm", "clear", PAKET)
adb("shell", "am", "start", "-n", f"{PAKET}/.MainActivity")
time.sleep(4)
screenshot("01-start.png")

tippe("＋ Name"); time.sleep(1)
adb("shell", "input", "text", "Mia"); time.sleep(0.5)
tippe("Dazu"); time.sleep(1)
tippe("＋ Name"); time.sleep(1)
adb("shell", "input", "text", "Ben"); time.sleep(0.5)
tippe("Dazu"); time.sleep(1)
screenshot("02-namen.png")
wisch_hoch()
screenshot("03-einstellungen.png")

# Runde „Wie viele?“ im Zehnerfeld: die Punkte sind 1,6 s nach dem Start zu sehen
tippe("Los geht's, Ben!", teil=True)
time.sleep(1.0)
screenshot("04-blitz.png")
warte("Wie viele?")
screenshot("05-frage.png")
tippe("7")
time.sleep(0.4)
screenshot("06-rueckmeldung.png")
for i in range(12):
    if knoten("Fertig") and knoten("Nochmal"):
        break
    if warte("Wie viele?", sek=6):
        tippe(str(5 + i % 3))
    time.sleep(0.5)
warte("Nochmal", sek=10)
screenshot("07-ergebnis.png")

# „Zeig mal!“
tippe("Fertig"); time.sleep(1.5)
start_sicher()
tippe("Zeig mal!"); time.sleep(0.5)
tippe("Los geht's, Ben!", teil=True)
warte("Legefeld")
f = knoten("Legefeld")
if f:
    b, h = f[2] - f[0], f[3] - f[1]
    for s in range(4):  # vier Plättchen in die obere Reihe
        adb("shell", "input", "tap", str(f[0] + int(b * (s + 0.5) / 5)), str(f[1] + h // 4))
        time.sleep(0.3)
screenshot("08-zeig-mal.png")
tippe("Fertig"); time.sleep(0.4)
screenshot("09-zeig-mal-pruefen.png")
adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1.5)

# Ergänzen im Hochformat (das Emulator-Tablet steht quer)
start_sicher()
tippe("Wie viele fehlen?"); time.sleep(0.5)
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1")
time.sleep(3)
tippe("Los geht's, Ben!", teil=True)
time.sleep(1.0)
screenshot("10-ergaenzen-hochkant.png")
warte("Wie viele fehlen bis 10?")
screenshot("11-ergaenzen-frage-hochkant.png")
adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1.5)
adb("shell", "settings", "put", "system", "user_rotation", "0")
time.sleep(3)

# Übersicht von Ben
start_sicher()
adb("shell", "input", "swipe", "760", "500", "760", "1400", "300")
tippe("Übersicht von Ben ›"); time.sleep(1.5)
screenshot("12-uebersicht.png")

with open(os.path.join(ORDNER, "logcat.txt"), "w") as f:
    f.write(adb("logcat", "-d", "-t", "400", "*:E").stdout)
