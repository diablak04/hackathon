import { useEffect, useState } from "react";
import { api, hhmm, type CommandResult, type Device } from "./api";
import { AssistantPanel, type Phase } from "./components/AssistantPanel";
import { DeviceGrid } from "./components/DeviceGrid";
import { LogPanel } from "./components/LogPanel";
import { RulesPanel } from "./components/RulesPanel";
import { SettingsPanel } from "./components/SettingsPanel";
import { useCamera } from "./useCamera";
import { useHub } from "./useHub";
import { speak, useRecorder } from "./useRecorder";

export default function App() {
  const [toast, setToast] = useState<string | null>(null);
  const { state, faces, connected, refreshStatus } = useHub((summary) => setToast(`Wykonano: ${summary}`));
  const { videoRef, presence, error: cameraError, modelsReady, captureSamples } = useCamera(faces);
  const recorder = useRecorder();
  const [phase, setPhase] = useState<Phase>("idle");
  const [reply, setReply] = useState<{ text: string; heard?: string; ok: boolean } | null>(null);
  const [settings, setSettings] = useState(false);

  const memberId = presence.kind === "member" ? presence.match.memberId : null;

  // Zegar domu tyka lokalnie miedzy aktualizacjami z serwera (z uwzglednieniem przyspieszenia demo).
  const [clockNow, setClockNow] = useState<string>("");
  useEffect(() => {
    if (!state) return;
    const base = new Date(state.clock.now).getTime();
    const receivedAt = Date.now();
    const tick = () => {
      const t = new Date(base + (Date.now() - receivedAt) * state.clock.speed);
      setClockNow(t.toTimeString().slice(0, 5));
    };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [state?.clock.now, state?.clock.speed]);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 5000);
    return () => clearTimeout(t);
  }, [toast]);

  function showResult(res: CommandResult) {
    setReply({ text: res.reply, heard: res.text, ok: res.ok });
    setPhase("idle");
    speak(res.reply);
    refreshStatus();
  }

  async function pressStart() {
    try {
      await recorder.start();
      setPhase("listening");
    } catch (e) {
      setReply({ text: "Brak dostępu do mikrofonu: " + (e as Error).message, ok: false });
    }
  }

  async function pressEnd() {
    if (!recorder.recording) return;
    const audio = await recorder.stop();
    if (!audio) return setPhase("idle");
    setPhase("thinking");
    try {
      showResult(await api.voice(audio.blob, memberId, audio.durationMs));
    } catch (e) {
      showResult({ ok: false, reply: "Serwer nie odpowiada: " + (e as Error).message });
    }
  }

  async function sendText(text: string) {
    setPhase("thinking");
    try {
      showResult(await api.command(text, memberId));
    } catch (e) {
      showResult({ ok: false, reply: "Serwer nie odpowiada: " + (e as Error).message });
    }
  }

  async function toggle(d: Device) {
    const res = await api.setDevice(d.id, !d.on, null, memberId);
    if (!res.ok && res.error) setToast(res.error);
  }

  if (!state) {
    return (
      <div className="flex h-full items-center justify-center text-xl text-slate-400">
        Łączę z hubem… (czy serwer na porcie 8080 działa?)
      </div>
    );
  }

  return (
    <div className="mx-auto flex min-h-full max-w-[1600px] flex-col gap-4 p-4 lg:p-6">
      <header className="flex items-center justify-between">
        <div>
          <p className="text-5xl font-light tabular-nums">{clockNow || hhmm(state.clock.now)}</p>
          {state.clock.speed !== 1 && <p className="text-xs text-amber-300">Czas demo ×{state.clock.speed}</p>}
        </div>
        <div className="flex items-center gap-3">
          {!connected && <span className="rounded-full bg-rose-500/30 px-3 py-1 text-sm">Brak połączenia</span>}
          <button
            onClick={() => setSettings(true)}
            className="rounded-2xl bg-white/10 px-4 py-3 text-lg hover:bg-white/20"
            aria-label="Ustawienia"
          >
            ⚙️
          </button>
        </div>
      </header>

      <main className="grid flex-1 gap-4 lg:grid-cols-12">
        <section className="lg:sticky lg:top-4 lg:col-span-5 lg:h-[calc(100dvh-8.5rem)] lg:self-start">
          <AssistantPanel
            videoRef={videoRef}
            presence={presence}
            cameraError={cameraError}
            modelsReady={modelsReady}
            phase={phase}
            reply={reply}
            onPressStart={pressStart}
            onPressEnd={pressEnd}
            onText={sendText}
          />
        </section>
        <section className="flex flex-col gap-4 lg:col-span-7">
          <div className="card">
            <h2 className="mb-3 text-lg font-semibold">Dom</h2>
            <DeviceGrid
              devices={state.devices}
              onToggle={toggle}
              onBrightness={(d, v) => api.setDevice(d.id, true, v, memberId)}
            />
          </div>
          <div className="grid gap-4 xl:grid-cols-2">
            <RulesPanel rules={state.rules} onCancel={(r) => api.cancelRule(r.id)} />
            <LogPanel log={state.log} />
          </div>
        </section>
      </main>

      {toast && (
        <div className="fixed bottom-6 left-1/2 z-30 -translate-x-1/2 rounded-2xl bg-sky-500 px-6 py-3 text-lg font-semibold text-slate-900 shadow-xl">
          {toast}
        </div>
      )}

      {settings && <SettingsPanel state={state} onClose={() => setSettings(false)} captureSamples={captureSamples} />}
    </div>
  );
}
