import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { apiClient } from "@/services/apiClient"
import { hubSocket } from "@/services/hubSocket"
import { androidBridge } from "@/services/androidBridge"

export type MoodId = "all" | "lofi" | "morning" | "rainy" | "christmas"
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

interface RadioSyncPayload {
  playing?: boolean
  currentStation?: RadioStation
  volume?: number
}

export const useMusicStore = defineStore("music", () => {
  const moods: { id: MoodId; title: string }[] = [
    { id: "all", title: "Wszystkie" },
    { id: "lofi", title: "Lo-Fi" },
    { id: "morning", title: "Poranek" },
    { id: "rainy", title: "Deszcz" },
    { id: "christmas", title: "Święta" },
  ]

  const activeMood = ref<MoodId>("all")
  const stations = ref<RadioStation[]>([])
  const currentStation = ref<RadioStation | null>(null)
  const isPlaying = ref(false)
  const audioStatus = ref<AudioStatus>("idle")
  const audioError = ref<string | null>(null)
  const volume = ref(70)
  const loading = ref(false)

  const backendOnline = computed(() => hubSocket.status.value === "connected")
  let audioEl: HTMLAudioElement | null = null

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
    if (playing && station) {
      androidBridge.playRadio(station.streamUrl)
      androidBridge.setRadioVolume(vol)
    } else {
      androidBridge.stopRadio()
    }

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

  function syncFromState(state: RadioSyncPayload) {
    if (state.currentStation) currentStation.value = state.currentStation
    if (typeof state.volume === "number") volume.value = state.volume
    if (typeof state.playing === "boolean") {
      isPlaying.value = state.playing
      applyAudioPlayback(state.playing, currentStation.value, volume.value)
    }
  }

  hubSocket.subscribe((msg) => {
    if ((msg.type === "RADIO_SYNC" || msg.type === "RADIO_UPDATED") && msg.payload) {
      syncFromState(msg.payload as RadioSyncPayload)
    }
  })

  async function fetchStations(mood: MoodId = activeMood.value) {
    activeMood.value = mood
    loading.value = true
    audioError.value = null
    try {
      const data = await apiClient.get<RadioStation[]>(`/api/v1/radio/stations?mood=${mood}`)
      stations.value = Array.isArray(data) ? data : []
      if (!currentStation.value && stations.value.length > 0) {
        currentStation.value = stations.value[0]!
      }
    } catch {
      audioError.value = "Brak połączenia z serwerem radia"
    } finally {
      loading.value = false
    }
  }

  async function playStation(station: RadioStation) {
    currentStation.value = station
    isPlaying.value = true
    applyAudioPlayback(true, station, volume.value)

    try {
      await apiClient.post("/api/v1/radio/play", {
        stationId: station.id,
        mood: station.mood,
        name: station.name,
        streamUrl: station.streamUrl,
      })
    } catch {
      // lokalne audio dziala
    }
  }

  async function togglePlay() {
    if (isPlaying.value) {
      isPlaying.value = false
      applyAudioPlayback(false, currentStation.value, volume.value)
      try {
        await apiClient.post("/api/v1/radio/stop")
      } catch {
        // offline
      }
    } else if (currentStation.value) {
      await playStation(currentStation.value)
    }
  }

  async function nextStation() {
    if (stations.value.length === 0) return
    const idx = currentStation.value
      ? stations.value.findIndex((s) => s.id === currentStation.value?.id)
      : -1
    const next = stations.value[(idx + 1) % stations.value.length]!
    await playStation(next)
  }

  async function prevStation() {
    if (stations.value.length === 0) return
    const idx = currentStation.value
      ? stations.value.findIndex((s) => s.id === currentStation.value?.id)
      : 0
    const prev = stations.value[(idx - 1 + stations.value.length) % stations.value.length]!
    await playStation(prev)
  }

  async function setVolume(next: number) {
    volume.value = next
    androidBridge.setRadioVolume(next)
    if (audioEl) audioEl.volume = Math.max(0, Math.min(1, next / 100))
    try {
      await apiClient.patch("/api/v1/radio/volume", { volume: next })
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
    fetchStations,
    playStation,
    togglePlay,
    nextStation,
    prevStation,
    setVolume,
  }
})
