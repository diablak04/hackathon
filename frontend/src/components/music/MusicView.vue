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
  Disc3,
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
    <!-- SRODEK: Wybor nastroju + lista darmowych stacji -->
    <section class="flex flex-1 flex-col gap-4 lg:min-h-0">
      <!-- Karta wyboru klimatu -->
      <div class="rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)] lg:p-7">
        <div class="flex items-center justify-between">
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-zinc-400">
              Darmowe stacje · Radio Browser & SomaFM
            </p>
            <h2 class="mt-1 text-2xl font-semibold tracking-tight text-zinc-900">
              Jaki nastrój włączamy w domu?
            </h2>
          </div>
          <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-medium text-zinc-600">
            {{ music.backendOnline ? "Backend Live" : "Tryb Lokalny" }}
          </span>
        </div>

        <div class="mt-5 grid grid-cols-2 gap-3 lg:grid-cols-4">
          <button
            v-for="m in music.moods"
            :key="m.id"
            @click="music.fetchStations(m.id)"
            class="flex flex-col items-start justify-between rounded-[24px] p-4 text-left"
            :class="[
              MOTION.snappy,
              MOTION.press,
              music.activeMood === m.id
                ? 'bg-zinc-900 text-white shadow-md'
                : 'bg-zinc-100 text-zinc-800 hover:bg-zinc-200/70',
            ]"
          >
            <component
              :is="moodIcon(m.id)"
              class="h-6 w-6"
              :class="music.activeMood === m.id ? 'text-white' : 'text-zinc-500'"
            />
            <div class="mt-4">
              <p class="text-sm font-semibold">{{ m.title }}</p>
              <p class="mt-0.5 text-xs opacity-70">{{ m.subtitle }}</p>
            </div>
          </button>
        </div>
      </div>

      <!-- Lista stacji dla wybranego nastroju -->
      <div class="flex flex-1 flex-col overflow-hidden rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)] lg:p-7">
        <div class="flex items-center justify-between pb-4">
          <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
            Dostępne kanały ({{ music.stations.length }})
          </span>
          <button
            @click="music.fetchStations(music.activeMood)"
            class="flex items-center gap-1.5 rounded-full bg-zinc-100 px-4 py-1.5 text-xs font-medium text-zinc-600 hover:bg-zinc-200/70"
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
            class="flex items-center justify-between rounded-[22px] p-4 text-left"
            :class="[
              MOTION.snappy,
              MOTION.press,
              music.currentStation.id === st.id && music.isPlaying
                ? 'bg-zinc-900 text-white shadow-sm'
                : 'bg-zinc-100/80 text-zinc-800 hover:bg-zinc-200/70',
            ]"
          >
            <div class="flex min-w-0 items-center gap-3.5">
              <div
                class="flex h-11 w-11 shrink-0 items-center justify-center rounded-full"
                :class="music.currentStation.id === st.id && music.isPlaying ? 'bg-white text-zinc-900' : 'bg-white text-zinc-500'"
              >
                <Radio v-if="music.currentStation.id === st.id && music.isPlaying" class="h-5 w-5 animate-pulse" />
                <Play v-else class="h-4 w-4 ml-0.5" />
              </div>
              <div class="min-w-0">
                <p class="truncate text-base font-semibold">{{ st.name }}</p>
                <p class="truncate text-xs opacity-70">{{ st.codec }} · {{ st.bitrate }} kbps · {{ st.source }}</p>
              </div>
            </div>
          </button>
        </div>
      </div>
    </section>

    <!-- PRAWA KOLUMNA: Odtwarzacz Teraz Gra -->
    <aside class="flex shrink-0 flex-col gap-4 lg:w-80 lg:gap-5">
      <TopStatusPill />

      <div class="flex flex-1 flex-col justify-between rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)]">
        <div class="flex items-center justify-between">
          <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
            Teraz gra
          </span>
          <span class="text-xs font-medium text-zinc-400">
            {{ music.currentStation.source }}
          </span>
        </div>

        <div class="my-6 flex flex-col items-center text-center">
          <div class="flex h-28 w-28 items-center justify-center rounded-full bg-zinc-100 text-zinc-900 shadow-inner">
            <Disc3
              class="h-14 w-14"
              :class="[MOTION.spring, music.isPlaying ? 'animate-spin' : 'opacity-40']"
            />
          </div>
          <h3 class="mt-5 text-xl font-semibold leading-snug text-zinc-900">
            {{ music.currentStation.name }}
          </h3>
          <p class="mt-1 text-sm text-zinc-400">
            {{ music.currentStation.moodLabel }}
          </p>
        </div>

        <div class="flex flex-col gap-5">
          <div class="flex justify-center">
            <button
              @click="music.togglePlay()"
              class="flex h-16 w-16 items-center justify-center rounded-full bg-zinc-900 text-white shadow-md"
              :class="[MOTION.snappy, MOTION.press]"
            >
              <Pause v-if="music.isPlaying" class="h-7 w-7" />
              <Play v-else class="ml-0.5 h-7 w-7" />
            </button>
          </div>

          <div class="rounded-2xl bg-zinc-100 p-4">
            <div class="mb-2.5 flex items-center justify-between text-xs font-medium text-zinc-500">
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
