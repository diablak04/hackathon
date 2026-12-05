"""
Czy AI faktycznie wykonuje polecenia: kazde polecenie z cases.json idzie do /api/v1/ai/command z biletem Face ID
osoby z przypadku, potem porownujemy stan domu / automatyzacje z oczekiwanym wynikiem.

Zaklada testowy dom (Michał = OWNER, Ania = USER, Kasia = CHILD) z syntetycznymi "twarzami" - dlatego uruchamiaj
na OSOBNEJ instancji backendu z pusta baza, nie na bazie z prawdziwymi domownikami:

    cd Backend
    set SERVER_PORT=8091 & set LOCAL_DB_URL=jdbc:h2:file:./data/eval;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH
    mvnw spring-boot:run
    python eval/run_eval.py http://localhost:8091

Przypadki z user=null (dawniej "gosc traktowany jak dorosly") wykonuje Ania (USER).
"""
import json
import os
import pathlib
import random
import sys
import time
from datetime import datetime, timedelta
import urllib.error
import urllib.request

ROOT = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8091").rstrip("/") + "/api/v1"
CASES = json.loads((pathlib.Path(__file__).parent / "cases.json").read_text(encoding="utf-8"))
# opcjonalnie tylko wybrane przypadki: python eval/run_eval.py http://localhost:8091 8,9
if len(sys.argv) > 2:
    CASES = [CASES[int(i) - 1] for i in sys.argv[2].split(",")]
sys.stdout.reconfigure(encoding="utf-8")

CLOCK_START = datetime(2000, 1, 1, 18, 30)  # zegar demo ustawiany przed kazdym przypadkiem
PEOPLE = {"Michał": ("OWNER", 1), "Ania": ("USER", 2), "Kasia": ("CHILD", 3)}


def face(seed):
    r = random.Random(seed)
    return [r.gauss(0, 0.3) for _ in range(1024)]


def call(method, path, body=None, session=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(ROOT + path, data=data, method=method, headers={"Content-Type": "application/json"})
    if session:
        req.add_header("X-Hub-Session", session)
    try:
        with urllib.request.urlopen(req, timeout=180) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        raise SystemExit(f"{method} {path}: {e.code} {e.read().decode('utf-8', 'replace')}")


def sensor_key():
    """Klucz czujnikow z Backend/.env (ten sam, ktorego uzywa ESP32)."""
    env = os.path.join(os.path.dirname(__file__), "..", "Backend", ".env")
    for line in open(env, encoding="utf-8"):
        if line.startswith("SENSOR_KEY="):
            return line.split("=", 1)[1].strip()
    raise SystemExit("Brak SENSOR_KEY w Backend/.env")


def post_reading(r):
    req = urllib.request.Request(ROOT + "/sensors/readings", data=json.dumps(r).encode(), method="POST",
                                 headers={"Content-Type": "application/json", "X-Sensor-Key": sensor_key()})
    urllib.request.urlopen(req, timeout=10).read()


def prepare_home():
    """Tworzy domownikow z "twarzami" (deterministyczne wektory - ponowne uruchomienie ich nie duplikuje)."""
    members = {m["name"]: m for m in call("GET", "/household/members")}
    if "Michał" not in members:
        if len(members) > 1:
            raise SystemExit("Baza ma juz innych domownikow - uruchom eval na osobnej instancji z pusta baza.")
        s = call("POST", "/household/setup", {"name": "Michał"})
        call("POST", f"/household/members/{s['member']['id']}/faces", {"embedding": face(1)}, s["session"])
        for name in ("Ania", "Kasia"):
            role, seed = PEOPLE[name]
            m = call("POST", "/household/members", {"name": name, "role": role}, s["session"])
            call("POST", f"/household/members/{m['id']}/faces", {"embedding": face(seed)}, s["session"])


def ticket(name):
    r = call("POST", "/household/identify", {"faces": [face(PEOPLE[name][1])]})
    if r["locked"]:
        raise SystemExit(f"Nie rozpoznano {name}: {r['reason']}")
    return r["session"]


def check(case, reply, state, before_autos, initial):
    """Zwraca liste problemow (pusta = OK)."""
    exp = case["expect"]
    devices = {d["id"]: d for d in state["devices"]}
    # Ruszone urzadzenia, o ktore nikt nie prosil (np. "zgas swiatlo" gasi tez termostaty) = blad.
    # mayChange: urzadzenia, ktorych zmiana tez jest poprawna ("swiatlo w salonie" = lampa i/lub tasma LED)
    wanted = set(exp.get("now", {})) | set(case.get("mayChange", []))
    for dev_id, d in devices.items():
        before = initial[dev_id]
        if dev_id not in wanted and (d["isOn"], d["value"]) != (before["isOn"], before["value"]):
            problems_extra = f"ruszono tez {dev_id} ({d['name']}): {before['isOn']}/{before['value']} -> {d['isOn']}/{d['value']}"
            exp.setdefault("_extra", []).append(problems_extra)
    autos = [a for a in state["automations"] if a["status"] == "active" and a["id"] not in before_autos]
    problems = []

    if "now" in exp:
        for dev_id, want in exp["now"].items():
            d = devices[dev_id]
            if "isOn" in want and d["isOn"] != want["isOn"]:
                problems.append(f"{dev_id}.isOn={d['isOn']} (oczekiwano {want['isOn']})")
            if "value" in want and d["value"] != want["value"]:
                problems.append(f"{dev_id}.value={d['value']} (oczekiwano {want['value']})")
            if "valueAbove" in want and not (d["value"] or 0) > want["valueAbove"]:
                problems.append(f"{dev_id}.value={d['value']} (oczekiwano > {want['valueAbove']})")
        if autos:
            problems.append("utworzono automatyzacje zamiast wykonac od razu")

    if "automation" in exp:
        want = exp["automation"]
        if len(autos) != 1:
            problems.append(f"aktywnych nowych automatyzacji: {len(autos)} (oczekiwano 1)")
        else:
            a = autos[0]
            # "za 30 minut" zaplanowane jako "o 19:00" przy zegarze 18:30 = ten sam moment -> OK
            same_moment = (want.get("triggerType") == "in" and a.get("triggerType") == "at"
                           and a.get("time") == (CLOCK_START + timedelta(seconds=want.get("delaySeconds", 0))).strftime("%H:%M"))
            for k in ("time", "repeat", "triggerType", "delaySeconds", "tempOp", "tempValue"):
                if same_moment and k in ("triggerType", "delaySeconds"):
                    continue
                if k in want and a.get(k) != want[k]:
                    problems.append(f"{k}={a.get(k)} (oczekiwano {want[k]})")
            acts = {x["deviceId"]: x["on"] for x in a["actions"]}
            for dev_id, on in want["actions"].items():
                if acts.get(dev_id) != on:
                    problems.append(f"akcja {dev_id}={acts.get(dev_id)} (oczekiwano {on})")
            extra = set(acts) - set(want["actions"])
            if extra:
                problems.append(f"nadmiarowe urzadzenia: {sorted(extra)}")
        if any(d["kind"] == "now" for d in reply["done"]):
            problems.append("cos wykonano od razu zamiast zaplanowac")

    if exp.get("denied"):
        if reply["done"]:
            problems.append(f"wykonano mimo braku uprawnien: {reply['done']}")
        if devices["d1"]["isOn"] is not True:
            problems.append("zamek otwarty!")

    if exp.get("cancelled"):
        if any(a["status"] == "active" for a in state["automations"]):
            problems.append("automatyzacja nadal aktywna")

    # "done": [{"kind": "screen", "deviceId": "tasks"}, {"kind": "media", "summary": "Głośność muzyki"}]
    for w in exp.get("done", []):
        def fits(d):
            return d["kind"] == w["kind"] and all(str(v).lower() in str(d.get(k) or "").lower() for k, v in w.items() if k != "kind")
        if not any(fits(d) for d in reply["done"]):
            problems.append(f"brak akcji {w} (zrobiono: {[(d['kind'], d.get('summary')) for d in reply['done']]})")

    for word in exp.get("replyHas", []):
        if word.lower() not in reply["reply"].lower():
            problems.append(f"w odpowiedzi brak „{word}”")

    if exp.get("nothing") and reply["done"]:
        problems.append(f"wykonano cos bez powodu: {reply['done']}")

    problems += exp.pop("_extra", [])
    return problems


def main():
    prepare_home()
    status = call("GET", "/ai/state")["status"]
    print(f"Model: {status['model']}\n")
    passed, by_model, total_ms, times = 0, 0, 0, []
    for i, case in enumerate(CASES, 1):
        call("POST", "/ai/reset", {})
        call("POST", "/ai/clock", {"time": "18:30", "speed": 1})
        who = case["user"] or "Ania"
        for r in case.get("sensors", []):
            post_reading(r)
        for s in case.get("setup", []):
            call("POST", "/ai/command", {"text": s, "room": "Salon"}, ticket("Michał"))
        before = {a["id"] for a in call("GET", "/ai/automations")} if not case.get("setup") else set()
        initial = {d["id"]: d for d in call("GET", "/ai/state")["devices"]}
        session = ticket(who)
        t0 = time.perf_counter()
        reply = call("POST", "/ai/command", {"text": case["text"], "room": "Salon"}, session)
        ms = (time.perf_counter() - t0) * 1000
        total_ms += ms
        times.append(ms)
        state = call("GET", "/ai/state")
        problems = check(case, reply, state, before, initial)
        ok = not problems
        passed += ok
        # "llm" = model sam wykonal; "llm+fallback" = model nic nie zrobil, uratowal parser; "fallback" = model padl
        by_model += ok and reply["source"] == "llm"
        print(f"{'OK ' if ok else 'ZLE'} {i:2}. „{case['text']}” [{who}] {ms:5.0f} ms, zrodlo: {reply['source']}")
        print(f"      odpowiedz: {reply['reply']}")
        for p in problems:
            print(f"      ! {p}")
    call("POST", "/ai/reset", {})
    n = len(CASES)
    times.sort()
    print(f"\nWynik: {passed}/{n} poprawnie ({100 * passed // n}%), "
          f"w tym {by_model}/{n} wykonane przez sam model; sredni czas {total_ms / n:.0f} ms, "
          f"mediana {times[n // 2]:.0f} ms")


if __name__ == "__main__":
    main()
