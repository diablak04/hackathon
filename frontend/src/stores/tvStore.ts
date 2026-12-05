import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { getBackendHttpUrl, getBackendWsUrl } from "@/lib/api"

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

const FALLBACK_CHANNELS: TvChannel[] = [
  {
    id: "euronews-pl",
    name: "Euronews PL",
    category: "Wiadomości",
    country: "PL",
    streamUrl: "https://cdn-euronews.akamaized.net/live/eds/euronews-pl/26382/index.m3u8",
    logoUrl: "",
    quality: "720p",
  },
  {
    id: "bigtime-pl",
    name: "Bigtime · Darmowe Filmy",
    category: "Filmy",
    country: "PL",
    streamUrl: "https://103f01c3ff79408e83c9212f8a374ecc.mediatailor.us-east-1.amazonaws.com/v1/master/0fb304b2320b25f067414d481a779b77db81760d/RakutenTV-eu_BjgtjmeDarmoweFilmy/playlist.m3u8",
    logoUrl: "",
    quality: "720p",
  },
  {
    id: "4fun-tv",
    name: "4Fun TV",
    category: "Muzyka",
    country: "PL",
    streamUrl: "https://stream.4fun.tv:8888/hls/4f.m3u8",
    logoUrl: "",
    quality: "LIVE",
  },
  {
    id: "4fun-kids",
    name: "4Fun Kids",
    category: "Dla dzieci",
    country: "PL",
    streamUrl: "https://stream.4fun.tv:8889/hls/4fk.m3u8",
    logoUrl: "",
    quality: "576i",
  },
  {
    id: "echo24-pl",
    name: "Echo24 TV",
    category: "Regionalna",
    country: "PL",
    streamUrl: "https://echo24new.pl/LiveAppStreamECHO24/streams/GL0VksiIgQUS1672825288490.m3u8",
    logoUrl: "",
    quality: "720p",
  },
  {
    id: "dw-news",
    name: "DW News",
    category: "Wiadomości",
    country: "EN",
    streamUrl: "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8",
    logoUrl: "",
    quality: "1080p",
  },
]

export const useTvStore = defineStore("tv", () => {
  const channels = ref<TvChannel[]>(FALLBACK_CHANNELS)
  const activeCategory = ref("Wszystkie")
  const currentChannel = ref<TvChannel>(FALLBACK_CHANNELS[0]!)
  const isPlaying = ref(false)
  const muted = ref(false)
  const volume = ref(75)
  const streamStatus = ref<TvStreamStatus>("idle")
  const errorMessage = ref<string | null>(null)
  const backendOnline = ref(false)

  let ws: WebSocket | null = null

  const categories = computed(() => [
    "Wszystkie",
    ...new Set(channels.value.map((c) => c.category)),
  ])

  const filteredChannels = computed(() =>
    activeCategory.value === "Wszystkie"
      ? channels.value
      : channels.value.filter((c) => c.category === activeCategory.value)
  )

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
          if ((parsed.type === "TV_SYNC" || parsed.type === "TV_UPDATED") && parsed.payload) {
            const st = parsed.payload
            if (st.currentChannel) currentChannel.value = st.currentChannel
            if (typeof st.muted === "boolean") muted.value = st.muted
            if (typeof st.volume === "number") volume.value = st.volume
            if (typeof st.playing === "boolean") isPlaying.value = st.playing
          }
        } catch {
          // ignoruj inne ramki
        }
      }
      ws.onclose = () => {
        ws = null
        backendOnline.value = false
      }
    } catch {
      backendOnline.value = false
    }
  }

  async function fetchChannels() {
    try {
      const res = await fetch(`${getBackendHttpUrl()}/api/v1/tv/channels`)
      if (!res.ok) throw new Error("HTTP " + res.status)
      const data: TvChannel[] = await res.json()
      if (data.length > 0) channels.value = data
      backendOnline.value = true
    } catch {
      channels.value = FALLBACK_CHANNELS
      backendOnline.value = false
    }
  }

  async function watchChannel(channel: TvChannel) {
    currentChannel.value = channel
    isPlaying.value = true
    errorMessage.value = null
    try {
      await fetch(`${getBackendHttpUrl()}/api/v1/tv/watch`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ channelId: channel.id }),
      })
    } catch {
      // lokalnie juz odtwarzamy
    }
  }

  async function stopTv() {
    isPlaying.value = false
    streamStatus.value = "idle"
    try {
      await fetch(`${getBackendHttpUrl()}/api/v1/tv/stop`, { method: "POST" })
    } catch {
      // offline
    }
  }

  async function setAudio(nextVolume: number, nextMuted: boolean) {
    volume.value = nextVolume
    muted.value = nextMuted
    try {
      await fetch(`${getBackendHttpUrl()}/api/v1/tv/audio`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ volume: nextVolume, muted: nextMuted }),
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
    backendOnline,
    connectWebSocket,
    fetchChannels,
    watchChannel,
    stopTv,
    setAudio,
  }
})
