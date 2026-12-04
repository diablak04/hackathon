import { useState, type FormEvent } from "react";
import { api, hhmm, type HubState } from "../api";

interface Props {
  state: HubState;
  onClose: () => void;
  captureSamples: (count: number, onProgress: (n: number) => void) => Promise<number[][]>;
}

const SAMPLES = 5;

export function SettingsPanel({ state, onClose, captureSamples }: Props) {
  const [name, setName] = useState("");
  const [role, setRole] = useState("dorosly");
  const [enrolling, setEnrolling] = useState<{ id: string; done: number } | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [time, setTime] = useState("18:59");
  const [speed, setSpeed] = useState(1);

  async function enroll(memberId: string, who: string) {
    setMessage(`Patrz w kamerę, ${who}…`);
    setEnrolling({ id: memberId, done: 0 });
    const samples = await captureSamples(SAMPLES, (n) => setEnrolling({ id: memberId, done: n }));
    for (const s of samples) await api.addFace(memberId, s);
    setEnrolling(null);
    setMessage(
      samples.length === 0
        ? "Nie widzę twarzy. Stań bliżej kamery i spróbuj jeszcze raz."
        : `Zapisano ${samples.length} ujęć twarzy: ${who}.`,
    );
  }

  async function addMember(e: FormEvent) {
    e.preventDefault();
    if (!name.trim()) return;
    const m = await api.addMember(name.trim(), role);
    setName("");
    await enroll(m.id, m.name);
  }

  const status = state.status;

  return (
    <div className="fixed inset-0 z-20 flex items-start justify-center overflow-y-auto bg-black/70 p-4 backdrop-blur-sm">
      <div className="card w-full max-w-3xl space-y-6 bg-slate-900/95">
        <div className="flex items-center justify-between">
          <h2 className="text-2xl font-semibold">Ustawienia</h2>
          <button onClick={onClose} className="rounded-xl bg-white/10 px-4 py-2 hover:bg-white/20">
            Zamknij
          </button>
        </div>

        <section>
          <h3 className="mb-2 text-lg font-semibold">Domownicy</h3>
          <ul className="mb-3 space-y-2">
            {state.members.map((m) => (
              <li key={m.id} className="flex items-center gap-3 rounded-2xl bg-white/5 p-3">
                <span className="flex-1">
                  <span className="font-semibold">{m.name}</span>{" "}
                  <span className="text-sm text-slate-400">
                    {m.role === "dziecko" ? "dziecko" : "dorosły"} · twarz: {m.faceCount} ujęć
                  </span>
                </span>
                <button
                  onClick={() => enroll(m.id, m.name)}
                  disabled={!!enrolling}
                  className="rounded-xl bg-sky-500/80 px-3 py-2 text-sm hover:bg-sky-400 disabled:opacity-50"
                >
                  {enrolling?.id === m.id ? `${enrolling.done}/${SAMPLES}` : "Dodaj ujęcia twarzy"}
                </button>
                <button
                  onClick={() => api.removeMember(m.id)}
                  className="rounded-xl bg-white/10 px-3 py-2 text-sm hover:bg-rose-500/40"
                >
                  Usuń
                </button>
              </li>
            ))}
          </ul>
          <form onSubmit={addMember} className="flex flex-wrap gap-2">
            <input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Imię, np. Jan"
              className="min-w-40 flex-1 rounded-2xl border border-white/10 bg-white/5 px-4 py-3 outline-none focus:border-sky-400"
            />
            <select
              value={role}
              onChange={(e) => setRole(e.target.value)}
              className="rounded-2xl border border-white/10 bg-slate-800 px-4 py-3"
            >
              <option value="dorosly">Dorosły</option>
              <option value="dziecko">Dziecko</option>
            </select>
            <button disabled={!!enrolling} className="rounded-2xl bg-emerald-500/80 px-4 py-3 hover:bg-emerald-400">
              Dodaj i nagraj twarz
            </button>
          </form>
          {message && <p className="mt-2 text-sky-300">{message}</p>}
          <p className="mt-2 text-xs text-slate-500">
            Zapisujemy tylko wektory cech twarzy, nie zdjęcia. Dzieci nie mogą sterować zamkiem drzwi.
          </p>
        </section>

        <section>
          <h3 className="mb-2 text-lg font-semibold">Zegar demo</h3>
          <p className="mb-2 text-sm text-slate-400">
            Teraz w domu: <b className="text-white">{hhmm(state.clock.now)}</b>, tempo ×{state.clock.speed}
          </p>
          <div className="flex flex-wrap gap-2">
            <input
              type="time"
              value={time}
              onChange={(e) => setTime(e.target.value)}
              className="rounded-2xl border border-white/10 bg-slate-800 px-4 py-3"
            />
            <select
              value={speed}
              onChange={(e) => setSpeed(Number(e.target.value))}
              className="rounded-2xl border border-white/10 bg-slate-800 px-4 py-3"
            >
              <option value={1}>×1</option>
              <option value={10}>×10</option>
              <option value={60}>×60 (minuta = sekunda)</option>
            </select>
            <button onClick={() => api.setClock(time, speed)} className="rounded-2xl bg-sky-500/80 px-4 py-3">
              Ustaw
            </button>
            <button onClick={() => api.resetClock()} className="rounded-2xl bg-white/10 px-4 py-3">
              Prawdziwy czas
            </button>
            <button onClick={() => api.resetDemo()} className="rounded-2xl bg-rose-500/60 px-4 py-3">
              Reset demo
            </button>
          </div>
        </section>

        {status && (
          <section className="text-sm text-slate-400">
            <h3 className="mb-1 text-lg font-semibold text-slate-200">Stan systemu</h3>
            <p>AI (Claude): {status.ai && !status.aiError ? "działa" : `parser zapasowy${status.aiError ? ` – ${status.aiError}` : ""}`}</p>
            <p>Rozpoznawanie mowy (Whisper): {status.stt ? "skonfigurowane" : "brak STT_API_KEY w .env"}</p>
            <p>Prawdziwa żarówka: {status.realBulb ? "podłączona (Tuya)" : "nie skonfigurowana – symulacja"}</p>
          </section>
        )}
      </div>
    </div>
  );
}
