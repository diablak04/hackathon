import { defineStore } from "pinia"
import { ref } from "vue"
import { getBackendHttpUrl, getBackendWsUrl } from "@/lib/api"

export type MoodId = "lofi" | "morning" | "rainy" | "christmas"
export type AudioStatus = "idle" | "buffering" | "playing" | "error"

export interface RadioStation {
  id: string
  name: string
  mood: string
  moodLabel: string
  streamUrl: string
  codec: string
  bitrate: number
  tags: string
  source: string
}

const FALLBACK_STATIONS: RadioStation[] = [
  {
    id: "cur-lofi-1",
    name: "Nightwave Plaza",
    mood: "lofi",
    moodLabel: "Comfy Lo-Fi",
    streamUrl: "http://radio.plaza.one/mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "lofi, chillwave",
    source: "Curated",
  },
  {
    id: "cur-morning-1",
    name: "SomaFM Groove Salad",
    mood: "morning",
    moodLabel: "Zimny poranek",
    streamUrl: "https://ice1.somafm.com/groovesalad-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "ambient, morning",
    source: "SomaFM",
  },
  {
    id: "cur-rainy-1",
    name: "SomaFM Drone Zone",
    mood: "rainy",
    moodLabel: "Deszczowy wieczór",
    streamUrl: "https://ice1.somafm.com/dronezone-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "ambient, rain",
    source: "SomaFM",
  },
  {
    id: "cur-xmas-1",
    name: "SomaFM Christmas Lounge",
    mood: "christmas",
    moodLabel: "Grudzień i Święta",
    streamUrl: "https://ice1.somafm.com/christmas-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "christmas, lounge",
    source: "SomaFM",
  },
]

export const useMusicStore = defineStore("music", () => {
  const moods: { id: MoodId; title: string; subtitle: string }[] = [
    { id: "lofi", title: "Comfy Lo-Fi", subtitle: "Ciepłe bity bez słów" },
    { id: "morning", title: "Zimny poranek", subtitle: "Spokojny start przy kawie" },
    { id: "rainy", title: "Deszczowy wieczór", subtitle: "Głęboki ambient i cisza" },
    { id: "christmas", title: "Grudzień i Święta", subtitle: "Zimowy retro lounge" },
  ]

  const activeMood = ref<MoodId>("lofi")
  const stations = ref<RadioStation[]>(FALLBACK_STATIONS)
  const currentStation = ref<RadioStation>(FALLBACK_STATIONS[0]!)
  const isPlaying = ref(false)
  const audioStatus = ref<AudioStatus>("idle")
  const audioError = ref<string | null>(null)
  const volume = ref(70)
  const loading = ref(false)
  const backendOnline = ref(false)

  let audioEl: HTMLAudioElement | null = null
  let ws: WebSocket | null = null

  function ensureAudioElement(): HTMLAudioElement | null {
    if (typeof window === "undefined") return null
    if (!audioEl) {
      audioEl = new Audio()
      audioEl.preload = "none"
      audioEl.addEventListener("loadstart", () => {
        if (isPlaying.value) audioStatus.value = "buffering"
      })
      audioEl.addEventListener("waiting", () => {
        if (isPlaying.value) audioStatus.value = "buffering"
      })
      audioEl.addEventListener("playing", () => {
        audioStatus.value = "playing"
        audioError.value = null
      })
      audioEl.addEventListener("pause", () => {
        if (audioStatus.value !== "error") audioStatus.value = "idle"
      })
      audioEl.addEventListener("error", () => {
        audioStatus.value = "error"
        audioError.value = "Strumień niedostępny — wybierz inną stację"
        isPlaying.value = false
      })
    }
    return audioEl
  }

  function applyAudioPlayback(playing: boolean, station: RadioStation | null, vol: number) {
    const el = ensureAudioElement()
    if (!el) return
    el.volume = Math.max(0, Math.min(1, vol / 100))

    if (playing && station) {
      audioError.value = null
      if (el.src !== station.streamUrl) {
        el.src = station.streamUrl
      }
      audioStatus.value = "buffering"
      el.play().catch((err) => {
        console.warn("Audio play warning:", err)
        audioStatus.value = "error"
        audioError.value = "Dotknij Play, aby uruchomić dźwięk"
        isPlaying.value = false
      })
    } else {
      el.pause()
      audioStatus.value = "idle"
    }
  }

  function syncFromState(state: { playing?: boolean; currentStation?: RadioStation; volume?: number }) {
    if (state.currentStation) currentStation.value = state.currentStation
    if (typeof state.volume === "number") volume.value = state.volume
    if (typeof state.playing === "boolean") {
      isPlaying.value = state.playing
      applyAudioPlayback(state.playing, currentStation.value, volume.value)
    }
  }

  function connectWebSocket() {
    if (typeof window === "undefined" || ws) return
    try {
      ws = new WebSocket(getBackendWsUrl())
      ws.onopen = () => {
        backendOnline.value = true
      }
      ws.onmessage = (msg) => {
        try {
          const parsed = JSON.parse(msg.data)
          if ((parsed.type === "RADIO_SYNC" || parsed.type === "RADIO_UPDATED") && parsed.payload) {
            syncFromState(parsed.payload)
          }
        } catch {
          // ignoruj inne komunikaty
        }
      }
      ws.onclose = () => {
        ws = null
        backendOnline.value = false
      }
      ws.onerror = () => {
        backendOnline.value = false
      }
    } catch {
      backendOnline.value = false
    }
  }

  async function fetchStations(mood: MoodId = activeMood.value) {
    activeMood.value = mood
    loading.value = true
    try {
      const res = await fetch(`${getBackendHttpUrl()}/api/v1/radio/stations?mood=${mood}`)
      if (!res.ok) throw new Error("HTTP " + res.status)
      const data: RadioStation[] = await res.json()
      if (data.length > 0) stations.value = data
      backendOnline.value = true
    } catch {
      stations.value = FALLBACK_STATIONS.filter((s) => s.mood === mood)
      backendOnline.value = false
    } finally {
      loading.value = false
    }
  }

  async function playStation(station: RadioStation) {
    currentStation.value = station
    isPlaying.value = true
    applyAudioPlayback(true, station, volume.value)

    try {
      await fetch(`${getBackendHttpUrl()}/api/v1/radio/play`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          stationId: station.id,
          mood: station.mood,
          name: station.name,
          streamUrl: station.streamUrl,
        }),
      })
    } catch {
      // lokalne audio juz gra
    }
  }

  async function togglePlay() {
    if (isPlaying.value) {
      isPlaying.value = false
      applyAudioPlayback(false, currentStation.value, volume.value)
      try {
        await fetch(`${getBackendHttpUrl()}/api/v1/radio/stop`, { method: "POST" })
      } catch {
        // offline
      }
    } else {
      await playStation(currentStation.value)
    }
  }

  async function setVolume(next: number) {
    volume.value = next
    if (audioEl) audioEl.volume = Math.max(0, Math.min(1, next / 100))
    try {
      await fetch(`${getBackendHttpUrl()}/api/v1/radio/volume`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ volume: next }),
      })
    } catch {
      // offline
    }
  }

  return {
    moods,
    activeMood,
    stations,
    currentStation,
    isPlaying,
    audioStatus,
    audioError,
    volume,
    loading,
    backendOnline,
    connectWebSocket,
    fetchStations,
    playStation,
    togglePlay,
    setVolume,
  }
})
