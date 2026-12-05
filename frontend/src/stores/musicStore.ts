import { defineStore } from "pinia"
import { ref } from "vue"
import { getBackendWsUrl } from "@/lib/api"
import { apiFetch, HubDeniedError, registerSocket, reportDenial } from "@/lib/hubSession"

export type MoodId = "all" | "lofi" | "morning" | "rainy" | "christmas"
export type AudioStatus = "idle" | "buffering" | "playing" | "error"
export type MusicListMode = "grid" | "compact" | "carousel"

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
    id: "cur-lofi-2",
    name: "Lofi 24/7 Chill",
    mood: "lofi",
    moodLabel: "Comfy Lo-Fi",
    streamUrl: "http://usa9.fastcast4u.com/proxy/jamz?mp=/1",
    codec: "MP3",
    bitrate: 128,
    tags: "chillout, lofi",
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
    id: "cur-morning-2",
    name: "SomaFM Lush",
    mood: "morning",
    moodLabel: "Zimny poranek",
    streamUrl: "https://ice1.somafm.com/lush-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "mellow, warm",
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
    id: "cur-rainy-2",
    name: "SomaFM Deep Space One",
    mood: "rainy",
    moodLabel: "Deszczowy wieczór",
    streamUrl: "https://ice1.somafm.com/deepspaceone-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "deep, night",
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
  {
    id: "cur-xmas-2",
    name: "SomaFM Jolly Soul",
    mood: "christmas",
    moodLabel: "Grudzień i Święta",
    streamUrl: "https://ice1.somafm.com/jollysoul-128-mp3",
    codec: "MP3",
    bitrate: 128,
    tags: "holiday, soul",
    source: "SomaFM",
  },
]

export const useMusicStore = defineStore("music", () => {
  const moods: { id: MoodId; title: string }[] = [
    { id: "all", title: "Wszystkie" },
    { id: "lofi", title: "Lo-Fi" },
    { id: "morning", title: "Poranek" },
    { id: "rainy", title: "Deszcz" },
    { id: "christmas", title: "Święta" },
  ]

  const listMode = ref<MusicListMode>("grid")
  const activeMood = ref<MoodId>("all")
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
      el.play().catch(() => {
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
        registerSocket(ws!)
      }
      ws.onmessage = (msg) => {
        try {
          const parsed = JSON.parse(msg.data)
          if (parsed.type === "ERROR" && parsed.text) reportDenial(parsed.text)
          if ((parsed.type === "RADIO_SYNC" || parsed.type === "RADIO_UPDATED") && parsed.payload) {
            syncFromState(parsed.payload)
          }
        } catch {
          // ignoruj
        }
      }
      ws.onclose = () => {
        ws = null
        backendOnline.value = false
        setTimeout(connectWebSocket, 3000) // serwer wstal po restarcie / chwilowy brak sieci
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
      const res = await apiFetch(`/api/v1/radio/stations?mood=${mood}`)
      if (!res.ok) throw new Error("HTTP " + res.status)
      const data: RadioStation[] = await res.json()
      if (data.length > 0) stations.value = data
      backendOnline.value = true
    } catch {
      stations.value = mood === "all" ? FALLBACK_STATIONS : FALLBACK_STATIONS.filter((s) => s.mood === mood)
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
      await apiFetch(`/api/v1/radio/play`, {
        permission: "PLAY_MUSIC",
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          stationId: station.id,
          mood: station.mood,
          name: station.name,
          streamUrl: station.streamUrl,
        }),
      })
    } catch (e) {
      // brak uprawnien (np. limit dziecka) -> nie gramy lokalnie; offline -> lokalne audio dziala
      if (e instanceof HubDeniedError) {
        isPlaying.value = false
        applyAudioPlayback(false, station, volume.value)
      }
    }
  }

  async function togglePlay() {
    if (isPlaying.value) {
      isPlaying.value = false
      applyAudioPlayback(false, currentStation.value, volume.value)
      try {
        await apiFetch(`/api/v1/radio/stop`, { method: "POST" })
      } catch {
        // offline
      }
    } else {
      await playStation(currentStation.value)
    }
  }

  async function nextStation() {
    if (stations.value.length === 0) return
    const idx = stations.value.findIndex((s) => s.id === currentStation.value.id)
    const next = stations.value[(idx + 1) % stations.value.length]!
    await playStation(next)
  }

  async function prevStation() {
    if (stations.value.length === 0) return
    const idx = stations.value.findIndex((s) => s.id === currentStation.value.id)
    const prev = stations.value[(idx - 1 + stations.value.length) % stations.value.length]!
    await playStation(prev)
  }

  async function setVolume(next: number) {
    volume.value = next
    if (audioEl) audioEl.volume = Math.max(0, Math.min(1, next / 100))
    try {
      await apiFetch(`/api/v1/radio/volume`, {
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
    listMode,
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
    nextStation,
    prevStation,
    setVolume,
  }
})
