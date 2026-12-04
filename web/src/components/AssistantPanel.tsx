import { useState, type RefObject } from "react";
import type { Presence } from "../useCamera";

export type Phase = "idle" | "listening" | "thinking";

interface Props {
  videoRef: RefObject<HTMLVideoElement | null>;
  presence: Presence;
  cameraError: string | null;
  modelsReady: boolean;
  phase: Phase;
  reply: { text: string; heard?: string; ok: boolean } | null;
  onPressStart: () => void;
  onPressEnd: () => void;
  onText: (text: string) => void;
}

function greeting(p: Presence) {
  const h = new Date().getHours();
  const hello = h < 12 ? "Dzień dobry" : h < 18 ? "Cześć" : "Dobry wieczór";
  if (p.kind === "member") return `${hello}, ${p.match.name}!`;
  if (p.kind === "guest") return `${hello}! Nie znam Cię jeszcze.`;
  return "Podejdź bliżej, żebym Cię rozpoznał.";
}

export function AssistantPanel(props: Props) {
  const { videoRef, presence, cameraError, modelsReady, phase, reply } = props;
  const [text, setText] = useState("");

  return (
    <div className="card flex h-full flex-col gap-5">
      <div className="flex items-center gap-4">
        <div className="relative h-20 w-20 shrink-0 overflow-hidden rounded-2xl bg-black/40">
          <video ref={videoRef} muted playsInline className="h-full w-full scale-x-[-1] object-cover" />
          <span
            className={`absolute bottom-1 right-1 h-3 w-3 rounded-full ${
              presence.kind === "member" ? "bg-emerald-400" : presence.kind === "guest" ? "bg-amber-400" : "bg-slate-500"
            }`}
          />
        </div>
        <div className="min-w-0">
          <p className="text-2xl font-semibold leading-tight">{greeting(presence)}</p>
          <p className="text-sm text-slate-400">
            {cameraError ??
              (!modelsReady
                ? "Ładuję rozpoznawanie twarzy…"
                : presence.kind === "member"
                  ? `Rozpoznano (${Math.round(presence.match.similarity * 100)}%)`
                  : presence.kind === "guest"
                    ? "Dodaj się w ustawieniach jako domownik"
                    : "Kamera aktywna")}
          </p>
        </div>
      </div>

      <div className="flex min-h-28 flex-1 flex-col justify-center rounded-2xl bg-black/20 p-4">
        {phase === "listening" && <p className="text-xl text-sky-300">Słucham…</p>}
        {phase === "thinking" && <p className="text-xl text-sky-300">Myślę…</p>}
        {phase === "idle" && reply && (
          <>
            {reply.heard && <p className="mb-1 text-sm text-slate-400">„{reply.heard}”</p>}
            <p className={`text-xl leading-snug ${reply.ok ? "text-white" : "text-amber-200"}`}>{reply.text}</p>
          </>
        )}
        {phase === "idle" && !reply && (
          <p className="text-lg text-slate-400">Przytrzymaj przycisk i powiedz, co ma zrobić dom.</p>
        )}
      </div>

      <div className="flex flex-col items-center gap-4">
        <button
          onPointerDown={(e) => {
            e.currentTarget.setPointerCapture(e.pointerId);
            props.onPressStart();
          }}
          onPointerUp={props.onPressEnd}
          onPointerCancel={props.onPressEnd}
          onContextMenu={(e) => e.preventDefault()}
          disabled={phase === "thinking"}
          className={`flex h-28 w-28 touch-none items-center justify-center rounded-full text-5xl shadow-lg transition ${
            phase === "listening" ? "listening scale-110 bg-sky-400 text-slate-900" : "bg-sky-500/90 hover:bg-sky-400"
          } disabled:opacity-50`}
          aria-label="Przytrzymaj i mów"
        >
          🎙️
        </button>
        <form
          className="flex w-full gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            if (text.trim()) props.onText(text.trim());
            setText("");
          }}
        >
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder="…albo wpisz polecenie"
            className="min-w-0 flex-1 rounded-2xl border border-white/10 bg-white/5 px-4 py-3 outline-none focus:border-sky-400"
          />
          <button className="rounded-2xl bg-white/10 px-4 py-3 hover:bg-white/20" disabled={phase === "thinking"}>
            Wyślij
          </button>
        </form>
      </div>
    </div>
  );
}
