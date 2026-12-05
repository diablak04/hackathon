<script setup lang="ts">
import { onMounted } from "vue"
import { useMusicStore, type MoodId } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import { Slider } from "@/components/ui/slider"
import {
  Headphones,
  Coffee,
  CloudRain,
  Sparkles,
  Play,
  Pause,
  Volume2,
  Radio,
  RefreshCw,
  Music,
} from "@lucide/vue"

const music = useMusicStore()

onMounted(() => {
  music.connectWebSocket()
  music.fetchStations(music.activeMood)
})

function moodIcon(id: MoodId) {
  if (id === "morning") return Coffee
  if (id === "rainy") return CloudRain
  if (id === "christmas") return Sparkles
  return Headphones
}
</script>

<template>
  <div class="flex flex-1 flex-col gap-4 lg:flex-row lg:gap-5">
    <section class="flex flex-1 flex-col gap-4 lg:min-h-0">
      <div class="rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 lg:p-7" :class="MOTION.colorFlow">
        <div class="flex items-center justify-between">
          <div>
            <p class="text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
              Darmowe stacje · Radio Browser & SomaFM
            </p>
            <h2 class="mt-1 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
              Jaki nastrój włączamy w domu?
            </h2>
          </div>
          <span class="rounded-full bg-[var(--md-secondary-container)] px-3.5 py-1 text-xs font-bold text-[var(--md-on-secondary-container)]">
            {{ music.backendOnline ? "Backend Live" : "Tryb Lokalny" }}
          </span>
        </div>

        <div class="mt-5 grid grid-cols-2 gap-3 lg:grid-cols-4">
          <button
            v-for="m in music.moods"
            :key="m.id"
            @click="music.fetchStations(m.id)"
            class="flex flex-col items-start justify-between p-4 text-left"
            :class="[
              MOTION.snappy,
              MOTION.press,
              music.activeMood === m.id
                ? 'rounded-[28px] bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg'
                : 'rounded-[18px] bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-secondary-container)]',
            ]"
          >
            <component :is="moodIcon(m.id)" class="h-6 w-6" />
            <div class="mt-4">
              <p class="text-sm font-bold">{{ m.title }}</p>
              <p class="mt-0.5 text-xs opacity-80">{{ m.subtitle }}</p>
            </div>
          </button>
        </div>
      </div>

      <div class="flex flex-1 flex-col overflow-hidden rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 lg:p-7" :class="MOTION.colorFlow">
        <div class="flex items-center justify-between pb-4">
          <span class="rounded-full bg-[var(--md-surface-high)] px-3.5 py-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Dostępne kanały ({{ music.stations.length }})
          </span>
          <button
            @click="music.fetchStations(music.activeMood)"
            class="flex items-center gap-1.5 rounded-full bg-[var(--md-tertiary-container)] px-4 py-1.5 text-xs font-bold text-[var(--md-on-tertiary-container)]"
            :class="[MOTION.snappy, MOTION.press]"
          >
            <RefreshCw class="h-3.5 w-3.5" :class="music.loading ? 'animate-spin' : ''" />
            Odśwież
          </button>
        </div>

        <div class="grid flex-1 grid-cols-1 gap-3 overflow-y-auto pr-1 sm:grid-cols-2">
          <button
            v-for="st in music.stations"
            :key="st.id"
            @click="music.playStation(st)"
            class="flex items-center justify-between p-4 text-left"
            :class="[
              MOTION.snappy,
              MOTION.press,
              MOTION.morphShape(music.currentStation.id === st.id && music.isPlaying),
              music.currentStation.id === st.id && music.isPlaying
                ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] shadow-md'
                : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-surface-highest)]',
            ]"
          >
            <div class="flex min-w-0 items-center gap-3.5">
              <div
                class="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-[var(--md-primary)] text-[var(--md-on-primary)]"
              >
                <Radio v-if="music.currentStation.id === st.id && music.isPlaying" class="h-5 w-5 animate-pulse" />
                <Play v-else class="ml-0.5 h-4 w-4" />
              </div>
              <div class="min-w-0">
                <p class="truncate text-base font-bold">{{ st.name }}</p>
                <p class="truncate text-xs opacity-75">{{ st.codec }} · {{ st.bitrate }} kbps · {{ st.source }}</p>
              </div>
            </div>
          </button>
        </div>
      </div>
    </section>

    <aside class="flex shrink-0 flex-col gap-4 lg:w-80 lg:gap-5">
      <TopStatusPill />

      <div class="flex flex-1 flex-col justify-between rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/25" :class="MOTION.colorFlow">
        <div class="flex items-center justify-between">
          <span class="rounded-full bg-[var(--md-surface-high)] px-3.5 py-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Teraz gra
          </span>
          <span
            class="rounded-full px-3 py-1 text-xs font-bold"
            :class="music.audioStatus === 'playing' ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : music.audioStatus === 'error' ? 'bg-red-500/20 text-red-300' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]'"
          >
            {{
              music.audioStatus === "playing"
                ? "Na żywo"
                : music.audioStatus === "buffering"
                ? "Łączenie..."
                : music.audioStatus === "error"
                ? "Błąd strumienia"
                : "Gotowy"
            }}
          </span>
        </div>

        <div class="my-6 flex flex-col items-center text-center">
          <div
            class="flex h-28 w-28 items-center justify-center"
            :class="[
              MOTION.spring,
              music.audioStatus === 'playing' ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg' : 'rounded-[28px] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]',
            ]"
          >
            <div v-if="music.audioStatus === 'playing'" class="flex items-end gap-1.5 h-8">
              <span class="w-1.5 h-4 rounded-full bg-current animate-pulse"></span>
              <span class="w-1.5 h-8 rounded-full bg-current animate-pulse"></span>
              <span class="w-1.5 h-5 rounded-full bg-current animate-pulse"></span>
              <span class="w-1.5 h-7 rounded-full bg-current animate-pulse"></span>
            </div>
            <Music v-else class="h-10 w-10" />
          </div>

          <h3 class="mt-5 text-xl font-bold leading-snug text-[var(--md-on-surface)]">
            {{ music.currentStation.name }}
          </h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            {{ music.currentStation.moodLabel }} · {{ music.currentStation.codec }} {{ music.currentStation.bitrate }}k
          </p>
          <p v-if="music.audioError" class="mt-2 text-xs font-semibold text-red-400">
            {{ music.audioError }}
          </p>
        </div>

        <div class="flex flex-col gap-5">
          <div class="flex justify-center">
            <button
              @click="music.togglePlay()"
              class="flex h-16 w-20 items-center justify-center bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg"
              :class="[MOTION.snappy, MOTION.press, MOTION.morphShape(music.isPlaying)]"
            >
              <Pause v-if="music.isPlaying" class="h-7 w-7" />
              <Play v-else class="ml-0.5 h-7 w-7" />
            </button>
          </div>

          <div class="rounded-2xl bg-[var(--md-surface-high)] p-4">
            <div class="mb-2.5 flex items-center justify-between text-xs font-bold text-[var(--md-on-surface-variant)]">
              <span class="flex items-center gap-1.5">
                <Volume2 class="h-4 w-4" />
                Głośność
              </span>
              <span>{{ music.volume }}%</span>
            </div>
            <Slider
              :model-value="[music.volume]"
              :min="0"
              :max="100"
              :step="1"
              @update:model-value="(arr) => arr && arr[0] !== undefined && music.setVolume(arr[0])"
            />
          </div>
        </div>
      </div>
    </aside>
  </div>
</template>
