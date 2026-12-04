// Nagrywanie "nacisnij i mow" w przegladarce/WebView (MediaRecorder).
// Web Speech API nie dziala w Android WebView, dlatego nagrywamy dzwiek i rozpoznaje go Whisper na serwerze.

export function createVoiceRecorder() {
  let stream: MediaStream | null = null
  let recorder: MediaRecorder | null = null
  let chunks: Blob[] = []
  let startedAt = 0

  return {
    get recording() {
      return recorder?.state === "recording"
    },

    async start() {
      if (recorder?.state === "recording") return
      stream ??= await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true },
      })
      const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4"].find((m) => MediaRecorder.isTypeSupported(m))
      recorder = new MediaRecorder(stream, mime ? { mimeType: mime } : undefined)
      chunks = []
      recorder.ondataavailable = (e) => {
        if (e.data.size > 0) chunks.push(e.data)
      }
      recorder.start()
      startedAt = performance.now()
    },

    /** Konczy nagranie; null gdy nic nie nagrywano. */
    stop(): Promise<{ blob: Blob; durationMs: number } | null> {
      const rec = recorder
      if (!rec || rec.state === "inactive") return Promise.resolve(null)
      return new Promise((resolve) => {
        rec.onstop = () =>
          resolve({
            blob: new Blob(chunks, { type: rec.mimeType || "audio/webm" }),
            durationMs: performance.now() - startedAt,
          })
        rec.stop()
      })
    },
  }
}

/** Odczytanie odpowiedzi na glos, jesli urzadzenie ma polski glos. */
export function speak(text: string) {
  if (!("speechSynthesis" in window)) return
  const u = new SpeechSynthesisUtterance(text)
  u.lang = "pl-PL"
  const voice = speechSynthesis.getVoices().find((v) => v.lang.startsWith("pl"))
  if (voice) u.voice = voice
  speechSynthesis.cancel()
  speechSynthesis.speak(u)
}
