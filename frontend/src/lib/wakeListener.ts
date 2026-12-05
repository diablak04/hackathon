/**
 * Ciagly nasluch mikrofonu na potrzeby "Hej Dom": wykrywa, kiedy ktos mowi (glosnosc ponad tlo pokoju),
 * i oddaje kazda wypowiedz jako WAV 16 kHz. Trzyma 0,5 s audio "wstecz", zeby nie uciac poczatku ("Hej").
 * Samo slowo "Hej Dom" rozpoznaje backend (Whisper) - tutaj tylko dzielimy dzwiek na wypowiedzi.
 */
export interface Utterance {
  wav: Blob
  durationMs: number
}

const TARGET_RATE = 16000
const PRE_ROLL_S = 0.5
const START_MS = 120 // tyle glosnosci ponad tlem = poczatek mowy
const END_SILENCE_MS = 700 // tyle ciszy = koniec wypowiedzi
const MIN_SPEECH_MS = 600
const MAX_SPEECH_MS = 7000

export class WakeListener {
  private ctx: AudioContext | null = null
  private source: MediaStreamAudioSourceNode | null = null
  private node: ScriptProcessorNode | null = null
  private preRoll: Float32Array[] = []
  private preRollLen = 0
  private speech: Float32Array[] = []
  private speaking = false
  private loudMs = 0
  private quietMs = 0
  private speechMs = 0
  private noise = 0.01 // tlo pokoju (srednia glosnosc, gdy nikt nie mowi)
  paused = false
  /** Ciagly dzwiek 16 kHz (Int16) dla openWakeWord - wolane dla kazdego fragmentu, gdy nasluch nie jest wstrzymany. */
  onPcm: ((pcm: Int16Array) => void) | null = null
  private resampleRest = new Float32Array(0)

  /** Czy wlasnie trwa wypowiedz (glosno ponad tlo). */
  get inSpeech() {
    return this.speaking
  }

  constructor(private onUtterance: (u: Utterance) => void, private onSpeechStart?: () => void) {}

  get running() {
    return this.ctx !== null
  }

  async start(stream: MediaStream) {
    if (this.ctx) return
    this.ctx = new AudioContext()
    await this.ctx.resume().catch(() => {})
    this.source = this.ctx.createMediaStreamSource(stream)
    this.node = this.ctx.createScriptProcessor(4096, 1, 1)
    this.node.onaudioprocess = (e) => this.process(e.inputBuffer.getChannelData(0))
    this.source.connect(this.node)
    this.node.connect(this.ctx.destination) // ScriptProcessor dziala tylko podlaczony (wyjscie to cisza)
  }

  stop() {
    this.node?.disconnect()
    this.source?.disconnect()
    void this.ctx?.close()
    this.ctx = null
    this.node = null
    this.source = null
    this.reset()
  }

  private reset() {
    this.speech = []
    this.speaking = false
    this.loudMs = 0
    this.quietMs = 0
    this.speechMs = 0
  }

  private process(input: Float32Array) {
    const chunk = new Float32Array(input) // bufor jest nadpisywany przez przegladarke
    const ms = (chunk.length / this.ctx!.sampleRate) * 1000
    if (this.paused) {
      this.reset()
      this.resampleRest = new Float32Array(0)
      return
    }
    if (this.onPcm) this.onPcm(this.toPcm16k(chunk))
    let sum = 0
    for (let i = 0; i < chunk.length; i++) sum += chunk[i]! * chunk[i]!
    const rms = Math.sqrt(sum / chunk.length)
    const loud = rms > Math.max(this.noise * 2.5, 0.012)

    if (!this.speaking) {
      this.noise = 0.95 * this.noise + 0.05 * Math.min(rms, 0.1)
      this.pushPreRoll(chunk)
      this.loudMs = loud ? this.loudMs + ms : 0
      if (this.loudMs >= START_MS) {
        this.speaking = true
        this.speech = [...this.preRoll]
        this.speechMs = this.loudMs
        this.quietMs = 0
        this.onSpeechStart?.()
      }
      return
    }

    this.speech.push(chunk)
    this.speechMs += ms
    this.quietMs = loud ? 0 : this.quietMs + ms
    if (this.quietMs >= END_SILENCE_MS || this.speechMs >= MAX_SPEECH_MS) {
      const parts = this.speech
      const durationMs = this.speechMs - this.quietMs
      this.reset()
      this.preRoll = []
      this.preRollLen = 0
      if (durationMs >= MIN_SPEECH_MS) this.onUtterance({ wav: encodeWav(parts, this.ctx!.sampleRate), durationMs })
    }
  }

  /** Fragment z czestotliwosci karty dzwiekowej -> 16 kHz Int16 (srednia w oknie, reszta przechodzi do nastepnego). */
  private toPcm16k(chunk: Float32Array): Int16Array {
    const all = new Float32Array(this.resampleRest.length + chunk.length)
    all.set(this.resampleRest)
    all.set(chunk, this.resampleRest.length)
    const ratio = this.ctx!.sampleRate / TARGET_RATE
    const outLen = Math.floor(all.length / ratio)
    const out = new Int16Array(outLen)
    for (let i = 0; i < outLen; i++) {
      const from = Math.floor(i * ratio)
      const to = Math.floor((i + 1) * ratio)
      let s = 0
      for (let j = from; j < to; j++) s += all[j]!
      const x = Math.max(-1, Math.min(1, s / Math.max(1, to - from)))
      out[i] = x < 0 ? x * 0x8000 : x * 0x7fff
    }
    this.resampleRest = all.slice(Math.floor(outLen * ratio))
    return out
  }

  private pushPreRoll(chunk: Float32Array) {
    this.preRoll.push(chunk)
    this.preRollLen += chunk.length
    const max = PRE_ROLL_S * this.ctx!.sampleRate
    while (this.preRollLen - this.preRoll[0]!.length > max) this.preRollLen -= this.preRoll.shift()!.length
  }
}

/** Sklejone probki -> mono WAV 16-bit 16 kHz (maly plik, Whisper i tak pracuje na 16 kHz). */
function encodeWav(parts: Float32Array[], rate: number): Blob {
  const total = parts.reduce((n, p) => n + p.length, 0)
  const ratio = rate / TARGET_RATE
  const outLen = Math.floor(total / ratio)
  const all = new Float32Array(total)
  let o = 0
  for (const p of parts) {
    all.set(p, o)
    o += p.length
  }
  const buf = new ArrayBuffer(44 + outLen * 2)
  const v = new DataView(buf)
  const str = (off: number, s: string) => [...s].forEach((c, i) => v.setUint8(off + i, c.charCodeAt(0)))
  str(0, "RIFF")
  v.setUint32(4, 36 + outLen * 2, true)
  str(8, "WAVE")
  str(12, "fmt ")
  v.setUint32(16, 16, true)
  v.setUint16(20, 1, true)
  v.setUint16(22, 1, true)
  v.setUint32(24, TARGET_RATE, true)
  v.setUint32(28, TARGET_RATE * 2, true)
  v.setUint16(32, 2, true)
  v.setUint16(34, 16, true)
  str(36, "data")
  v.setUint32(40, outLen * 2, true)
  for (let i = 0; i < outLen; i++) {
    // usrednianie probek w oknie = prosty filtr przed zmniejszeniem czestotliwosci
    const from = Math.floor(i * ratio)
    const to = Math.min(total, Math.floor((i + 1) * ratio))
    let s = 0
    for (let j = from; j < to; j++) s += all[j]!
    const x = Math.max(-1, Math.min(1, s / Math.max(1, to - from)))
    v.setInt16(44 + i * 2, x < 0 ? x * 0x8000 : x * 0x7fff, true)
  }
  return new Blob([buf], { type: "audio/wav" })
}
