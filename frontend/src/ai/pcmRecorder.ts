// Nagrywanie mikrofonu jako surowe PCM 16 kHz, 16 bit, mono - taki format oczekuje backend (AudioWavUtils).
// Kawalki leca na biezaco przez WebSocket, wiec po puszczeniu przycisku serwer ma juz cale nagranie.

export interface PcmRecorder {
  start(onChunk: (pcm: ArrayBuffer) => void): Promise<void>
  stop(): number // zwraca dlugosc nagrania w ms
  readonly recording: boolean
}

const TARGET_RATE = 16000

export function createPcmRecorder(): PcmRecorder {
  let stream: MediaStream | null = null
  let ctx: AudioContext | null = null
  let source: MediaStreamAudioSourceNode | null = null
  let processor: ScriptProcessorNode | null = null
  let startedAt = 0
  let recording = false

  return {
    get recording() {
      return recording
    },

    async start(onChunk) {
      if (recording) return
      if (!window.isSecureContext) throw new Error("mikrofon wymaga HTTPS albo localhost")
      stream ??= await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      })
      ctx ??= new AudioContext()
      if (ctx.state === "suspended") await ctx.resume()
      source = ctx.createMediaStreamSource(stream)
      // ScriptProcessor jest przestarzaly, ale dziala wszedzie (tez w Android WebView) i nie wymaga osobnego pliku.
      processor = ctx.createScriptProcessor(4096, 1, 1)
      const ratio = ctx.sampleRate / TARGET_RATE
      processor.onaudioprocess = (ev) => {
        const input = ev.inputBuffer.getChannelData(0)
        const outLen = Math.floor(input.length / ratio)
        const out = new Int16Array(outLen)
        for (let i = 0; i < outLen; i++) {
          // prosta decymacja ze srednia z okna - wystarcza dla mowy
          const from = Math.floor(i * ratio)
          const to = Math.min(input.length, Math.floor((i + 1) * ratio))
          let sum = 0
          for (let j = from; j < to; j++) sum += input[j] ?? 0
          const v = Math.max(-1, Math.min(1, sum / Math.max(1, to - from)))
          out[i] = v < 0 ? v * 0x8000 : v * 0x7fff
        }
        onChunk(out.buffer)
      }
      source.connect(processor)
      processor.connect(ctx.destination)
      startedAt = performance.now()
      recording = true
    },

    stop() {
      if (!recording) return 0
      recording = false
      processor?.disconnect()
      source?.disconnect()
      processor = null
      source = null
      return performance.now() - startedAt
    },
  }
}
