"""
Sprawdza, czy AI faktycznie wykonuje polecenia: kazde polecenie z cases.json idzie do /api/ai/command,
potem porownujemy stan domu / automatyzacje z oczekiwanym wynikiem.

Uzycie (modul AI musi dzialac):
    python ai/eval/run_eval.py                 # http://localhost:8081
    python ai/eval/run_eval.py http://host:8081

Porownanie modeli: uruchom modul z HUB_AI_PROVIDER=ollama, potem =claude, i porownaj wyniki.
"""
import json
import pathlib
import sys
import time
import urllib.request

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8081").rstrip("/") + "/api/ai"
CASES = json.loads((pathlib.Path(__file__).parent / "cases.json").read_text(encoding="utf-8"))
sys.stdout.reconfigure(encoding="utf-8")


def call(method, path, body=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.load(r)


def check(case, reply, state, before_autos):
    """Zwraca liste problemow (pusta = OK)."""
    exp = case["expect"]
    devices = {d["id"]: d for d in state["devices"]}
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
            for k in ("time", "repeat", "triggerType", "delaySeconds"):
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

    if exp.get("nothing") and reply["done"]:
        problems.append(f"wykonano cos bez powodu: {reply['done']}")

    return problems


def main():
    status = call("GET", "/state")["status"]
    print(f"Model: {status['model']}\n")
    passed, by_model, total_ms = 0, 0, 0
    for i, case in enumerate(CASES, 1):
        call("POST", "/reset", {})
        call("POST", "/clock", {"time": "18:30", "speed": 1})
        for s in case.get("setup", []):
            call("POST", "/command", {"text": s, "user": "Michał", "role": "dorosly"})
        before = {a["id"] for a in call("GET", "/automations")} if not case.get("setup") else set()
        t0 = time.perf_counter()
        reply = call("POST", "/command", {"text": case["text"], "user": case["user"], "role": case["role"]})
        ms = (time.perf_counter() - t0) * 1000
        total_ms += ms
        state = call("GET", "/state")
        problems = check(case, reply, state, before)
        ok = not problems
        passed += ok
        # "llm" = model sam wykonal; "llm+fallback" = model nic nie zrobil, uratowal parser; "fallback" = model padl
        by_model += ok and reply["source"] == "llm"
        who = f"{case['user']}/{case['role']}" if case["user"] else "gosc"
        print(f"{'OK ' if ok else 'ZLE'} {i:2}. „{case['text']}” [{who}] {ms:5.0f} ms, zrodlo: {reply['source']}")
        print(f"      odpowiedz: {reply['reply']}")
        for p in problems:
            print(f"      ! {p}")
    call("POST", "/reset", {})
    n = len(CASES)
    print(f"\nWynik: {passed}/{n} poprawnie ({100 * passed // n}%), "
          f"w tym {by_model}/{n} wykonane przez sam model; sredni czas {total_ms / n:.0f} ms")


if __name__ == "__main__":
    main()
