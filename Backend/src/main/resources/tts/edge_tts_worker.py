"""Staly proces glosu huba (edge-tts). Backend uruchamia go raz i trzyma - bez ~1 s startu Pythona przy kazdym zdaniu.

Protokol (linie UTF-8): wejscie {"text": ..., "voice": ..., "rate": ...}
wyjscie: "A <base64 mp3>" (kolejne kawalki, od razu - tablet zaczyna mowic od pierwszego), na koncu "E" albo "X <blad>".
"""
import asyncio
import base64
import json
import sys

import edge_tts


async def speak(req):
    c = edge_tts.Communicate(req["text"], req["voice"], rate=req.get("rate", "+0%"))
    async for chunk in c.stream():
        if chunk["type"] == "audio" and chunk["data"]:
            sys.stdout.write("A " + base64.b64encode(chunk["data"]).decode() + "\n")
            sys.stdout.flush()


def main():
    sys.stdin.reconfigure(encoding="utf-8")
    loop = asyncio.new_event_loop()
    sys.stdout.write("R\n")  # gotowy
    sys.stdout.flush()
    for line in sys.stdin:
        if not line.strip():
            continue
        try:
            loop.run_until_complete(speak(json.loads(line)))
            sys.stdout.write("E\n")
        except Exception as e:  # noqa: BLE001 - blad wraca do backendu, proces zyje dalej
            sys.stdout.write("X " + str(e).replace("\n", " ") + "\n")
        sys.stdout.flush()


if __name__ == "__main__":
    main()
