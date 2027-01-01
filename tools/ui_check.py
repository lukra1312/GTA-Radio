#!/usr/bin/env python3
"""Starts the built app on an emulator and walks through the main screens.

Fails if the app crashes or a screen lacks its texts. Except for one attempt to play, the stations
are placeholders, written to the emulator's app data so that the dial has something to show.
Usage: ui_check.py app.apk screenshot-folder
"""
import json
import os
import re
import struct
import subprocess
import sys
import time
import traceback
import zlib
import xml.etree.ElementTree as ET
from pathlib import Path
from xml.sax.saxutils import escape

APP = "app.frequencymobile.radio.youtubelivescan.diagnostic"
ACTIVITY = APP + "/app.frequencymobile.radio.MainActivity"
apk, shots = sys.argv[1], Path(sys.argv[2])
shots.mkdir(parents=True, exist_ok=True)


def adb(*args, check=True, data=None):
    result = subprocess.run(["adb", *args], input=data, capture_output=True, timeout=120)
    if check and result.returncode:
        raise SystemExit(f"adb {args}: {result.stderr.decode()}{result.stdout.decode()}")
    return result.stdout


def crashes():
    log = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    if APP in log:
        print(log[-6000:])
        raise SystemExit("The app crashed")


def nodes():
    for _ in range(8):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        try:
            tree = ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml", check=False))
        except ET.ParseError:
            time.sleep(1)
            continue
        found = []
        for node in tree.iter("node"):
            box = [int(n) for n in re.findall(r"-?\d+", node.get("bounds", ""))]
            for label in {node.get("text"), node.get("content-desc")} - {None, ""}:
                found.append((label, box))
        return found
    return []


def find(label, wait=20):
    """Waits for a text or description that starts with the label."""
    end = time.time() + wait
    while True:
        crashes()
        seen = nodes()
        for text, box in seen:
            if text.startswith(label):
                return box
        if time.time() > end:
            shot("missing")
            raise SystemExit(f"{label!r} is not on screen. Found: {[text for text, _ in seen]}")
        time.sleep(1)


def absent(label):
    assert not any(text.startswith(label) for text, _ in nodes()), f"{label!r} should not be on screen"


def tap(target):
    left, top, right, bottom = find(target) if isinstance(target, str) else target
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    time.sleep(1.5)


def shot(name):
    (shots / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    print("screen:", name, flush=True)


def launch():
    adb("shell", "am", "force-stop", APP)
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    time.sleep(3)


def placeholder_stations(real=False):
    """@param real use the recordings the app ships with, so that playback can be tried"""
    sources = json.loads(Path("app/src/main/assets/station-sources.json").read_text())["stations"]
    games = json.loads(Path("app/src/main/assets/catalog.json").read_text())
    now = int(time.time() * 1000)
    records = {}
    for game in games:
        for station in game["stations"]:
            name = game["id"] + "/" + station["id"]
            video = {"id": sources[name][0] if real and sources.get(name) else "AAAAAAAAAAA", "title": name,
                     "channelId": None, "channel": "test", "seconds": 900 if real else 3600}
            records[name] = {"status": "AVAILABLE", "reason": "test", "validatedAt": now, "primary": {
                "video": video, "score": 100, "referenceSeconds": 3600, "deviation": 0.0, "evidence": "test"}}
    saved = {"directoryVersion": 1_000_000, "records": records, "initialComplete": True,
             "lastAttemptFinished": now, "lastSuccessfulCheck": now}
    xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
           '<boolean name="scan_started" value="true" />\n'
           f'<string name="catalogue">{escape(json.dumps(saved))}</string>\n</map>\n')
    folder = f"/data/data/{APP}/shared_prefs"
    adb("shell", "am", "force-stop", APP)
    Path("/tmp/station_sources.xml").write_text(xml)
    adb("push", "/tmp/station_sources.xml", f"{folder}/station_sources.xml")
    adb("shell", f"chown $(stat -c %u:%g {folder}) {folder}/station_sources.xml && "
                 f"chmod 660 {folder}/station_sources.xml && restorecon -R {folder}")


COLOURS = {"red": (255, 0, 0), "green": (0, 255, 0), "blue": (0, 0, 255)}


def plain_picture(colour):
    """A PNG in one colour."""
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    side = 300
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", side, side, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress((b"\0" + bytes(COLOURS[colour]) * side) * side)) + chunk(b"IEND", b""))


def vice_city():
    game = next(g for g in json.loads(Path("app/src/main/assets/catalog.json").read_text()) if g["id"] == "vc")
    return game["short"], [(s["id"], s["name"]) for s in game["stations"]]


def station_pictures():
    """Blue for every second Vice City station. All others have none of their own and fall back to green."""
    folder = f"/data/data/{APP}/no_backup"
    adb("shell", "am", "force-stop", APP)
    sets = {"_all": "green", **{f"vc_{key}": "blue" for key, _ in vice_city()[1][::2]}}
    for name, colour in sets.items():
        Path("/tmp/picture.png").write_bytes(plain_picture(colour))
        adb("shell", "mkdir", "-p", f"{folder}/backdrops/{name}")
        adb("push", "/tmp/picture.png", f"{folder}/backdrops/{name}/0.jpg")
    data = f"/data/data/{APP}"
    adb("shell", f"chown -R $(stat -c %u:%g {data}/shared_prefs) {folder} && chmod -R 770 {folder} && restorecon -R {folder}")


def centred():
    """The Vice City station in front on the dial."""
    game, stations = vice_city()
    for text, _ in nodes():
        for index, (_, name) in enumerate(stations):
            if text.startswith(f"{name}, {game}"):
                return index, name
    raise SystemExit(f"No station on the dial. Found: {[text for text, _ in nodes()]}")


def expect_colour(colour):
    for attempt in range(4):
        raw = adb("exec-out", "screencap")
        across, down = struct.unpack("<II", raw[:8])
        pixels = raw[len(raw) - across * down * 4:]
        spots = [(y * across + x) * 4 for y in range(down // 20, down * 19 // 20, 37) for x in range(5, across, 41)]
        middle = [sorted(pixels[spot + channel] for spot in spots)[len(spots) // 2] for channel in range(3)]
        strongest = max(range(3), key=lambda channel: middle[channel])
        if COLOURS[colour][strongest] and middle[strongest] > 2 * sorted(middle)[1]:
            print("background:", colour, middle)
            return
        time.sleep(1)
    shot("wrong-background")
    raise SystemExit(f"The background is not {colour}: {middle}")


SONG_CHECK = """
import app.frequencymobile.radio.*;
import java.util.List;
public class SongCheck {
    public static void main(String[] arguments) {
        try {
            java.util.regex.Pattern.compile("\\\\{\\\\s*}");
            System.out.println("PATTERN accepted");
        } catch (RuntimeException error) {
            System.out.println("PATTERN rejected by Android");
        }
        List<RadioDiscovery.Track> tracks = TrackListKt.parseTrackList(
                "0:00 Test Band - \\"First\\" ()\\n3:20 [] Sample Duo - Second\\n1:02:05 {} Demo Trio - Third", 7200000L);
        for (RadioDiscovery.Track track : tracks) System.out.println("SONG " + track.startMs() + " " + track.label());
    }
}
"""


def check_song_names():
    """Reads a song list with the app's own code on Android, whose patterns are stricter than those of the unit tests."""
    work = Path("/tmp/songcheck")
    work.mkdir(exist_ok=True)
    (work / "SongCheck.java").write_text(SONG_CHECK)
    (work / "stub/app/frequencymobile/radio").mkdir(parents=True, exist_ok=True)
    package = "package app.frequencymobile.radio; "
    (work / "stub/app/frequencymobile/radio/RadioDiscovery.java").write_text(
        package + "public interface RadioDiscovery { record Track(long startMs, String label) {} }")
    (work / "stub/app/frequencymobile/radio/TrackListKt.java").write_text(
        package + "public class TrackListKt { public static native java.util.List<RadioDiscovery.Track> "
                  "parseTrackList(String text, long durationMs); }")
    tools = sorted(Path(os.environ["ANDROID_HOME"], "build-tools").iterdir())[-1]
    subprocess.run(["javac", "--release", "17", "-sourcepath", "stub", "-d", "out", "SongCheck.java"], cwd=work, check=True)
    subprocess.run([str(tools / "d8"), "--min-api", "26", "--output", ".", "out/SongCheck.class"], cwd=work, check=True)
    adb("push", str(work / "classes.dex"), "/data/local/tmp/songcheck.dex")
    installed = adb("shell", "pm", "path", APP).decode().split(":", 1)[1].split()[0]
    answer = adb("shell", f"CLASSPATH=/data/local/tmp/songcheck.dex:{installed} app_process / SongCheck 2>&1", check=False).decode()
    print(answer)
    for line in ["SONG 0 Test Band – First", "SONG 200000 Sample Duo – Second", "SONG 3725000 Demo Trio – Third"]:
        assert line in answer, f"Missing: {line}"


def check_playback():
    """Plays a station. Fails only on a crash, as YouTube may refuse the build server."""
    placeholder_stations(real=True)
    launch()
    tap("Vice City,")
    find("Load for the road")
    tap("Play")
    for _ in range(12):
        time.sleep(4)
        crashes()
    print("after Play:", [text for text, _ in nodes()][:14])
    print(adb("shell", "dumpsys", "media_session").decode(errors="replace").split("Sessions Stack")[-1][:1800])
    shot("21-playing")
    assert adb("shell", "pidof", APP, check=False).strip(), "The app is no longer running"


def check_station_pictures():
    station_pictures()
    launch()
    tap("Vice City,")
    find("Load for the road")
    seen = set()
    for step in range(6):
        time.sleep(1.5)
        index, name = centred()
        colour = "green" if index % 2 else "blue"
        print("station:", name)
        expect_colour(colour)
        if colour not in seen:
            shot(f"15-pictures-{colour}")
        seen.add(colour)
        if len(seen) == 2:
            break
        tap("Next station")
    assert len(seen) == 2, "Both kinds of station should have been on show"

    # Choose a picture the way a listener does.
    Path("/tmp/picture.png").write_bytes(plain_picture("red"))
    adb("push", "/tmp/picture.png", "/sdcard/Download/testpicture.png")
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary", check=False)
    tap("Settings")
    for _ in range(6):
        adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5), str(width // 2), str(height * 2 // 5), "200")
    time.sleep(1)
    tap("Own background pictures")
    shot("16-pictures-scope")
    tap(f"For {name}")
    find("REMOVE") if colour == "blue" else absent("REMOVE")
    shot("17-pictures-station")
    tap("CHOOSE PICTURES")
    time.sleep(2)
    shot("18-picture-selection")
    tap("testpicture.png")
    time.sleep(2)
    shot("19-after-selection")
    for attempt in range(3):
        if any(text == "Load for the road" for text, _ in nodes()):
            break
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(1)
    assert centred()[1] == name
    expect_colour("red")
    shot("20-chosen-picture")
    tap("Next station")
    time.sleep(1.5)
    index, _ = centred()
    expect_colour("green" if index % 2 else "blue")
    tap("Previous station")
    time.sleep(1.5)
    assert centred()[1] == name
    expect_colour("red")
    print("Each station shows its own pictures")


adb("root")
adb("wait-for-device")
time.sleep(3)
adb("install", "-r", apk)
adb("shell", "settings", "put", "global", "window_animation_scale", "0")
adb("logcat", "-c", "-b", "all", check=False)

check_song_names()
launch()
find("Games to show")
shot("01-first-start")
placeholder_stations()

launch()
tap("GTA 2, shown")
find("GTA 2, hidden")
shot("02-choose-games")
tap("Done")
find("What’s new in")
shot("03-news")
tap("GOT IT") if any(text == "GOT IT" for text, _ in nodes()) else tap("Got it")
find("Choose a game")
find("Vice City")
absent("GTA 2")
time.sleep(1)
find("Hold a game")
shot("04-games")
left, top, right, bottom = find("Vice City,")
spot = [str((left + right) // 2), str((top + bottom) // 2)]
adb("shell", "input", "swipe", *spot, *spot, "900")
find("Never play")
shot("04-game-menu")
adb("shell", "input", "keyevent", "BACK")
time.sleep(1)
absent("Hold a game")

tap("Play Signal Drift")
time.sleep(1)
shot("04-mini-game")
tap("Signal Drift.")
time.sleep(2)
shot("04-mini-game-running")
tap("Close the game")
find("Choose a game")

tap("Vice City,")
find("Load for the road")
time.sleep(2)
shot("05-dial")
time.sleep(4)
shot("05-dial-moved")
tap("Next station")
time.sleep(1)
shot("06-next-station")
width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size").decode())[-1])
adb("shell", "input", "swipe", str(width * 4 // 5), str(height * 2 // 5), str(width // 5), str(height * 2 // 5), "250")
time.sleep(2)
shot("07-swiped")
adb("shell", "input", "tap", str(width // 2), str(height // 8))
find("Choose a game")
print("The game logo leads back to the games")
find("Games by release year, Newest first")

tap("San Andreas,")
find("Load for the road")
time.sleep(2)
shot("08-other-game")
tap("Load for the road")
time.sleep(3)
shot("09-loading")
adb("shell", "input", "keyevent", "BACK")
find("Choose a game")

# Later screens still run after a failure here, so that one run shows every problem.
problems = []
for check in (check_station_pictures, check_playback):
    try:
        check()
    except (SystemExit, Exception) as error:
        traceback.print_exc()
        problems.append(f"{check.__name__}: {error}")
adb("shell", "rm", "-rf", f"/data/data/{APP}/no_backup/backdrops")
placeholder_stations()

for language, title in {"de": "Spiel wählen", "pl": "Wybierz grę", "fr": "Choisir un jeu"}.items():
    adb("shell", "cmd", "locale", "set-app-locales", APP, "--user", "0", "--locales", language)
    launch()
    find(title)
    shot(f"10-language-{language}")
    if language == "de":
        tap("Einstellungen")
        for _ in range(6):
            adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5), str(width // 2), str(height * 2 // 5), "200")
        time.sleep(1)
        shot("11-settings")
        tap("Eigene Hintergrundbilder")
        tap("Für alle Sender")
        find("BILDER WÄHLEN")
        shot("11b-own-pictures")
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(1)
        tap("Angezeigte Spiele")
        find("GTA 2, ausgeblendet")
        shot("12-games-in-settings")
adb("shell", "cmd", "locale", "set-app-locales", APP, "--user", "0", "--locales", "en")
adb("shell", "settings", "put", "system", "font_scale", "1.6")
launch()
find("Choose a game")
shot("13-large-font")
tap("Favourites")
time.sleep(1)
shot("14-large-font-favourites")
adb("shell", "settings", "put", "system", "font_scale", "1.0")
crashes()
if problems:
    raise SystemExit("\n".join(problems))
print("All screens passed")
