"""Staly proces openWakeWord dla huba. Backend uruchamia go raz; kazdy tablet = osobny strumien z wlasnym modelem.

Protokol (linie UTF-8):
  wejscie: "S <id>" nowy strumien | "F <id> <base64 PCM 16-bit 16 kHz mono>" dzwiek | "E <id>" koniec strumienia
  wyjscie: "R <model>" gotowy | "W <id> <wynik>" wykryto slowo | "X <blad>"
Argumenty: model (np. hey_jarvis albo sciezka do wlasnego .onnx), prog (np. 0.5).
"""
import base64
import os
import sys
import time

import numpy as np
import openwakeword
import openwakeword.utils
from openwakeword.model import Model

FRAME = 1280          # 80 ms przy 16 kHz - tyle openWakeWord bierze naraz
COOLDOWN_S = 2.0      # po wykryciu chwila przerwy (jedno "Hey Jarvis" = jedno wybudzenie)


def main():
    model_arg = sys.argv[1] if len(sys.argv) > 1 else "hey_jarvis"
    threshold = float(sys.argv[2]) if len(sys.argv) > 2 else 0.5
    if not model_arg.endswith(".onnx"):
        openwakeword.utils.download_models([model_arg])  # raz, potem z dysku
    key = os.path.splitext(os.path.basename(model_arg))[0] if model_arg.endswith(".onnx") else model_arg

    streams = {}  # id -> [Model, bufor int16, czas ostatniego wykrycia]

    def new_model():
        return Model(wakeword_models=[model_arg], inference_framework="onnx")

    new_model()  # sprawdzenie, ze model sie laduje, zanim powiemy "gotowy"
    sys.stdout.write(f"R {key}\n")
    sys.stdout.flush()

    for line in sys.stdin:
        try:
            parts = line.rstrip("\n").split(" ", 2)
            cmd, sid = parts[0], parts[1] if len(parts) > 1 else ""
            if cmd == "S":
                streams[sid] = [new_model(), np.zeros(0, dtype=np.int16), 0.0, 0.0, 0, 0]  # + max wynik, max glosnosc, ramki
            elif cmd == "E":
                streams.pop(sid, None)
            elif cmd == "F" and sid in streams:
                st = streams[sid]
                pcm = np.frombuffer(base64.b64decode(parts[2]), dtype="<i2")
                st[1] = np.concatenate([st[1], pcm])
                while len(st[1]) >= FRAME:
                    frame, st[1] = st[1][:FRAME], st[1][FRAME:]
                    score = max(st[0].predict(frame).values())
                    now = time.monotonic()
                    # diagnostyka co ~3 s: najwyzszy wynik i glosnosc (czy w ogole slychac mowe)
                    st[3] = max(st[3], score)
                    st[4] = max(st[4], int(np.abs(frame.astype(np.int32)).max()))
                    st[5] += 1
                    if st[5] >= 38:
                        sys.stdout.write(f"L {sid} {st[3]:.2f} {st[4]}\n")
                        sys.stdout.flush()
                        st[3], st[4], st[5] = 0.0, 0, 0
                    if score >= threshold and now - st[2] > COOLDOWN_S:
                        st[2] = now
                        st[0].reset()
                        sys.stdout.write(f"W {sid} {score:.2f}\n")
                        sys.stdout.flush()
        except Exception as e:  # noqa: BLE001 - blad jednej ramki nie zabija procesu
            sys.stdout.write("X " + str(e).replace("\n", " ") + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
