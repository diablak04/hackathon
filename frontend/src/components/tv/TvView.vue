<script setup lang="ts">
import { ref, watch, onMounted, onUnmounted } from "vue"
import Hls from "hls.js"
import { useTvStore, type TvChannel } from "@/stores/tvStore"
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import { Slider } from "@/components/ui/slider"
import { Tv, Play, Square, Volume2, VolumeX, Maximize2, Radio, Loader2, AlertCircle, RefreshCw } from "@lucide/vue"

const tv = useTvStore()
const music = useMusicStore()
const videoRef = ref<HTMLVideoElement | null>(null)
let hls: Hls | null = null

function destroyHls() {
  if (hls) {
    hls.destroy()
    hls = null
  }
}

function attachStream(url: string) {
  const video = videoRef.value
  if (!video) return
  destroyHls()

  tv.streamStatus = "loading"
  tv.errorMessage = null

  if (Hls.isSupported()) {
    hls = new Hls({ enableWorker: true, lowLatencyMode: true })
    hls.loadSource(url)
    hls.attachMedia(video)
    hls.on(Hls.Events.MANIFEST_PARSED, () => {
      video.muted = tv.muted
      video.volume = tv.volume / 100
      video.play().then(() => {
        tv.streamStatus = "playing"
      }).catch(() => {
        tv.muted = true
        video.muted = true
        video.play().then(() => {
          tv.streamStatus = "playing"
        }).catch(() => {
          tv.streamStatus = "error"
          tv.errorMessage = "Dotknij Odtwórz, aby uruchomić obraz"
        })
      })
    })
    hls.on(Hls.Events.ERROR, (_, data) => {
      if (data.fatal) {
        tv.streamStatus = "error"
        tv.errorMessage = "Problem z odbiorem kanału — spróbuj inny"
      }
    })
  } else if (video.canPlayType("application/vnd.apple.mpegurl")) {
    video.src = url
    video.muted = tv.muted
    video.volume = tv.volume / 100
    video.play().then(() => {
      tv.streamStatus = "playing"
    }).catch(() => {
      tv.streamStatus = "error"
    })
  } else {
    tv.streamStatus = "error"
    tv.errorMessage = "Przeglądarka nie obsługuje HLS"
  }
}

function handleSelectChannel(channel: TvChannel) {
  if (music.isPlaying) {
    music.togglePlay()
  }
  tv.watchChannel(channel)
  attachStream(channel.streamUrl)
}

function handleStop() {
  destroyHls()
  if (videoRef.value) {
    videoRef.value.pause()
    videoRef.value.removeAttribute("src")
    videoRef.value.load()
  }
  tv.stopTv()
}

function toggleMute() {
  const nextMuted = !tv.muted
  tv.setAudio(tv.volume, nextMuted)
  if (videoRef.value) videoRef.value.muted = nextMuted
}

function onVolumeChange(val: number) {
  tv.setAudio(val, val === 0)
  if (videoRef.value) {
    videoRef.value.volume = val / 100
    videoRef.value.muted = val === 0
  }
}

function toggleFullscreen() {
  const video = videoRef.value
  if (!video) return
  if (document.fullscreenElement) {
    document.exitFullscreen().catch(() => {})
  } else {
    video.requestFullscreen().catch(() => {})
  }
}

watch(
  () => [tv.isPlaying, tv.currentChannel?.streamUrl] as const,
  ([playing, url]) => {
    if (playing && url) attachStream(url)
    else destroyHls()
  }
)

onMounted(() => {
  tv.fetchChannels()
  if (tv.isPlaying && tv.currentChannel) {
    attachStream(tv.currentChannel.streamUrl)
  }
})

onUnmounted(() => {
  destroyHls()
})
</script>

<template>
  <div class="flex flex-1 flex-row gap-3 lg:gap-4 h-full min-h-0 min-w-0 overflow-hidden w-full">
    <section class="flex flex-1 flex-col rounded-[32px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/25 lg:p-6 min-h-0 min-w-0" :class="MOTION.colorFlow">
      <div class="flex flex-wrap items-center justify-between gap-3 pb-4">
        <div class="flex items-center gap-3">
          <div class="flex h-11 w-11 items-center justify-center rounded-2xl bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
            <Tv class="h-5 w-5" />
          </div>
          <div>
            <div class="flex items-center gap-2">
              <h2 class="text-xl font-bold tracking-tight text-[var(--md-on-surface)]">
                {{ tv.currentChannel?.name ?? "Telewizja na żywo" }}
              </h2>
              <span
                v-if="tv.streamStatus === 'playing'"
                class="rounded-[20px] bg-[var(--md-primary)] px-2.5 py-0.5 text-xs font-bold text-[var(--md-on-primary)]"
              >
                NA ŻYWO
              </span>
            </div>
            <p class="text-xs text-[var(--md-on-surface-variant)]">
              <template v-if="tv.currentChannel">
                {{ tv.currentChannel.category }} · {{ tv.currentChannel.country }} · {{ tv.currentChannel.quality }}
              </template>
              <template v-else>
                Wybierz kanał z listy po prawej stronie
              </template>
            </p>
          </div>
        </div>

        <div class="flex items-center gap-2">
          <button
            @click="toggleMute"
            class="flex h-11 w-11 items-center justify-center rounded-[16px] bg-[var(--md-surface-high)] text-[var(--md-on-surface)]"
            :class="MOTION.button"
          >
            <VolumeX v-if="tv.muted" class="h-5 w-5" />
            <Volume2 v-else class="h-5 w-5" />
          </button>

          <div class="hidden sm:block w-28 px-2">
            <Slider
              :model-value="[tv.muted ? 0 : tv.volume]"
              :min="0"
              :max="100"
              :step="1"
              @update:model-value="(arr) => arr && arr[0] !== undefined && onVolumeChange(arr[0])"
            />
          </div>

          <button
            v-if="tv.isPlaying"
            @click="handleStop"
            class="flex h-11 items-center gap-2 rounded-[22px] bg-[var(--md-secondary-container)] px-4 text-xs font-bold text-[var(--md-on-secondary-container)]"
            :class="MOTION.button"
          >
            <Square class="h-3.5 w-3.5" />
            Stop
          </button>

          <button
            @click="toggleFullscreen"
            title="Pełny ekran"
            class="flex h-11 w-11 items-center justify-center rounded-[22px] bg-[var(--md-primary)] text-[var(--md-on-primary)]"
            :class="MOTION.button"
          >
            <Maximize2 class="h-4 w-4" />
          </button>
        </div>
      </div>

      <div class="relative flex flex-1 items-center justify-center overflow-hidden rounded-[24px] bg-black min-h-[280px]">
        <video ref="videoRef" playsinline class="h-full w-full object-contain"></video>

        <div
          v-if="!tv.isPlaying || tv.streamStatus !== 'playing'"
          class="absolute inset-0 flex flex-col items-center justify-center bg-black/70 p-6 text-center text-white backdrop-blur-sm"
        >
          <Loader2 v-if="tv.isPlaying && tv.streamStatus === 'loading'" class="h-12 w-12 animate-spin text-[var(--md-primary)]" />
          <AlertCircle v-else-if="tv.streamStatus === 'error'" class="h-12 w-12 text-amber-400" />
          <button
            v-else-if="tv.currentChannel"
            @click="handleSelectChannel(tv.currentChannel)"
            class="flex h-20 w-20 items-center justify-center rounded-[24px] bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg"
            :class="MOTION.button"
          >
            <Play class="ml-1 h-8 w-8" />
          </button>

          <p class="mt-4 text-base font-semibold">
            {{
              tv.streamStatus === "loading"
                ? "Łączenie ze strumieniem HLS..."
                : tv.errorMessage
                ? tv.errorMessage
                : tv.currentChannel
                ? "Wybierz kanał po prawej lub kliknij Play"
                : "Połącz z serwerem, aby wczytać kanały TV"
            }}
          </p>

          <button
            v-if="!tv.currentChannel"
            type="button"
            @click="tv.fetchChannels()"
            class="mt-4 flex items-center gap-2 rounded-[20px] bg-[var(--md-primary)] px-5 py-2.5 text-xs font-bold text-[var(--md-on-primary)]"
            :class="MOTION.button"
          >
            <RefreshCw class="h-4 w-4" />
            Odśwież kanały
          </button>
        </div>
      </div>
    </section>

    <aside class="flex shrink-0 flex-col gap-3 w-80 xl:w-[340px] min-h-0 overflow-hidden">
      <TopStatusPill />

      <div class="flex flex-1 flex-col overflow-hidden rounded-[32px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/25 min-h-0" :class="MOTION.colorFlow">
        <div class="flex items-center justify-between">
          <span class="rounded-[20px] bg-[var(--md-surface-high)] px-3.5 py-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Kanały TV ({{ tv.filteredChannels.length }})
          </span>
          <span class="text-xs font-bold text-[var(--md-primary)]">
            {{ tv.backendOnline ? "Live" : "Offline" }}
          </span>
        </div>

        <div class="mt-3 flex flex-wrap gap-1.5">
          <button
            v-for="cat in tv.categories"
            :key="cat"
            @click="tv.activeCategory = cat"
            class="px-3 py-1 text-xs font-bold"
            :class="[
              MOTION.button,
              MOTION.morphShape(tv.activeCategory === cat),
              tv.activeCategory === cat ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]',
            ]"
          >
            {{ cat }}
          </button>
        </div>

        <div
          v-if="tv.filteredChannels.length === 0"
          class="flex flex-1 flex-col items-center justify-center text-center text-xs text-[var(--md-on-surface-variant)]"
        >
          Brak kanałów z serwera
        </div>

        <div v-else class="mt-4 flex flex-1 flex-col gap-2.5 overflow-y-auto pr-1">
          <button
            v-for="ch in tv.filteredChannels"
            :key="ch.id"
            @click="handleSelectChannel(ch)"
            class="flex items-center justify-between p-3.5 text-left"
            :class="[
              MOTION.button,
              MOTION.morphShape(tv.currentChannel?.id === ch.id && tv.isPlaying),
              tv.currentChannel?.id === ch.id && tv.isPlaying
                ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] shadow-md'
                : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-surface-highest)]',
            ]"
          >
            <div class="flex min-w-0 items-center gap-3">
              <div class="flex h-10 w-10 shrink-0 items-center justify-center rounded-2xl bg-[var(--md-primary)] text-[var(--md-on-primary)]">
                <Radio v-if="tv.currentChannel?.id === ch.id && tv.isPlaying" class="h-4 w-4 animate-pulse" />
                <Play v-else class="ml-0.5 h-4 w-4" />
              </div>
              <div class="min-w-0">
                <p class="truncate text-sm font-bold">{{ ch.name }}</p>
                <p class="truncate text-xs opacity-75">{{ ch.category }} · {{ ch.quality }}</p>
              </div>
            </div>
          </button>
        </div>
      </div>
    </aside>
  </div>
</template>
