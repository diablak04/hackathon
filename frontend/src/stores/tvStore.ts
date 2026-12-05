import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { apiClient } from "@/services/apiClient"
import { hubSocket } from "@/services/hubSocket"

export type TvStreamStatus = "idle" | "loading" | "playing" | "error"

export interface TvChannel {
  id: string
  name: string
  category: string
  country: string
  streamUrl: string
  logoUrl: string
  quality: string
}

interface TvSyncPayload {
  currentChannel?: TvChannel
  muted?: boolean
  volume?: number
  playing?: boolean
}

export const useTvStore = defineStore("tv", () => {
  const channels = ref<TvChannel[]>([])
  const activeCategory = ref("Wszystkie")
  const currentChannel = ref<TvChannel | null>(null)
  const isPlaying = ref(false)
  const muted = ref(false)
  const volume = ref(75)
  const streamStatus = ref<TvStreamStatus>("idle")
  const errorMessage = ref<string | null>(null)
  const loading = ref(false)

  const backendOnline = computed(() => hubSocket.status.value === "connected")

  const categories = computed(() => [
    "Wszystkie",
    ...new Set(channels.value.map((c) => c.category)),
  ])

  const filteredChannels = computed(() =>
    activeCategory.value === "Wszystkie"
      ? channels.value
      : channels.value.filter((c) => c.category === activeCategory.value)
  )

  hubSocket.subscribe((msg) => {
    if ((msg.type === "TV_SYNC" || msg.type === "TV_UPDATED") && msg.payload) {
      const st = msg.payload as TvSyncPayload
      if (st.currentChannel) currentChannel.value = st.currentChannel
      if (typeof st.muted === "boolean") muted.value = st.muted
      if (typeof st.volume === "number") volume.value = st.volume
      if (typeof st.playing === "boolean") isPlaying.value = st.playing
    }
  })

  async function fetchChannels() {
    loading.value = true
    errorMessage.value = null
    try {
      const data = await apiClient.get<TvChannel[]>("/api/v1/tv/channels")
      channels.value = Array.isArray(data) ? data : []
      if (!currentChannel.value && channels.value.length > 0) {
        currentChannel.value = channels.value[0]!
      }
    } catch {
      errorMessage.value = "Brak połączenia z serwerem TV"
    } finally {
      loading.value = false
    }
  }

  async function watchChannel(channel: TvChannel) {
    currentChannel.value = channel
    isPlaying.value = true
    errorMessage.value = null
    try {
      await apiClient.post("/api/v1/tv/watch", { channelId: channel.id })
    } catch {
      errorMessage.value = "Serwer nie potwierdził zmiany kanału"
    }
  }

  async function stopTv() {
    isPlaying.value = false
    streamStatus.value = "idle"
    try {
      await apiClient.post("/api/v1/tv/stop")
    } catch {
      // lokalne zatrzymanie juz wykonane
    }
  }

  async function setAudio(nextVolume: number, nextMuted: boolean) {
    volume.value = nextVolume
    muted.value = nextMuted
    try {
      await apiClient.patch("/api/v1/tv/audio", {
        volume: nextVolume,
        muted: nextMuted,
      })
    } catch {
      // offline
    }
  }

  return {
    channels,
    categories,
    filteredChannels,
    activeCategory,
    currentChannel,
    isPlaying,
    muted,
    volume,
    streamStatus,
    errorMessage,
    loading,
    backendOnline,
    fetchChannels,
    watchChannel,
    stopTv,
    setAudio,
  }
})
