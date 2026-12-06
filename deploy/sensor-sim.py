"""Symulowany termometr (zamiast ESP32 z KY-028, gdy czujnik fizyczny nie dziala).
Wysyla odczyty co 30 s do huba tym samym API co ESP32 (/api/v1/sensors/readings, klucz SENSOR_KEY z .env).
Temperatura powoli dryfuje wokol celu. Cel na pokaz zmienia sie plikiem, np.:
    echo 18 > ~/hub/sim-temp     # "robi sie zimno" -> automatyzacja "ponizej 20 stopni" sie odpala
    echo 22.5 > ~/hub/sim-temp   # z powrotem normalnie
"""
import json, os, random, time, urllib.request
from pathlib import Path

HUB = os.environ.get("HUB_URL", "http://localhost:8080")
HOME = Path(__file__).resolve().parent
TARGET_FILE = HOME / "sim-temp"
ROOM = os.environ.get("SIM_ROOM", "Salon")


def key():
    for line in (HOME / ".env").read_text().splitlines():
        if line.startswith("SENSOR_KEY="):
            return line.split("=", 1)[1].strip()
    raise SystemExit("brak SENSOR_KEY w .env")


def target(default=22.5):
    try:
        return float(TARGET_FILE.read_text().strip().replace(",", "."))
    except (OSError, ValueError):
        return default


def main():
    k = key()
    t = target()
    while True:
        goal = target()
        t += max(-0.6, min(0.6, (goal - t) * 0.3)) + random.uniform(-0.05, 0.05)
        body = json.dumps({"sensorId": "sym1", "room": ROOM, "temperature": round(t, 1)}).encode()
        req = urllib.request.Request(HUB + "/api/v1/sensors/readings", body,
                                     {"Content-Type": "application/json", "X-Sensor-Key": k})
        try:
            urllib.request.urlopen(req, timeout=10).read()
        except Exception as e:  # noqa: BLE001 - hub restartuje sie, sprobujemy za chwile
            print("hub niedostepny:", e, flush=True)
        time.sleep(30)


main()
