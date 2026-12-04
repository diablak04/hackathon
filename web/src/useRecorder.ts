import { useRef, useState } from "react";

/** Nagrywanie glosu "nacisnij i mow". Strumien mikrofonu trzymamy po pierwszym uzyciu, zeby kolejne nagrania startowaly od razu. */
export function useRecorder() {
  const [recording, setRecording] = useState(false);
  const stream = useRef<MediaStream | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const chunks = useRef<Blob[]>([]);
  const startedAt = useRef(0);

  async function start() {
    if (recording) return;
    stream.current ??= await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true },
    });
    const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4"].find((m) => MediaRecorder.isTypeSupported(m));
    const rec = new MediaRecorder(stream.current, mime ? { mimeType: mime } : undefined);
    chunks.current = [];
    rec.ondataavailable = (e) => e.data.size > 0 && chunks.current.push(e.data);
    rec.start();
    recorder.current = rec;
    startedAt.current = performance.now();
    setRecording(true);
  }

  /** Konczy nagranie i zwraca dzwiek z czasem trwania. */
  function stop(): Promise<{ blob: Blob; durationMs: number } | null> {
    const rec = recorder.current;
    setRecording(false);
    if (!rec || rec.state === "inactive") return Promise.resolve(null);
    return new Promise((resolve) => {
      rec.onstop = () => {
        const blob = new Blob(chunks.current, { type: rec.mimeType || "audio/webm" });
        resolve({ blob, durationMs: performance.now() - startedAt.current });
      };
      rec.stop();
    });
  }

  return { recording, start, stop };
}

/** Odczytanie odpowiedzi na glos (jesli przegladarka/WebView to obsluguje). */
export function speak(text: string) {
  if (!("speechSynthesis" in window)) return;
  const u = new SpeechSynthesisUtterance(text);
  u.lang = "pl-PL";
  const voice = speechSynthesis.getVoices().find((v) => v.lang.startsWith("pl"));
  if (voice) u.voice = voice;
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
}
