<script setup lang="ts">
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import StationArtwork from "./StationArtwork.vue"
import WavyProgressBar from "./WavyProgressBar.vue"
import { Slider } from "@/components/ui/slider"
import { Play, Pause, SkipBack, SkipForward, Volume2, Radio } from "@lucide/vue"

const music = useMusicStore()
</script>

<template>
  <div
    class="flex flex-1 flex-col justify-between rounded-[28px] bg-[var(--md-surface-container)] p-4 lg:p-5 shadow-xl shadow-black/25 overflow-hidden min-h-0"
    :class="MOTION.colorFlow"
  >
    <div class="flex items-center justify-between">
      <span class="text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
        Teraz gra
      </span>
      <span
        class="rounded-[14px] px-2.5 py-0.5 text-xs font-bold"
        :class="music.audioStatus === 'playing' ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]' : music.audioStatus === 'error' ? 'bg-red-500/20 text-red-300' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]'"
      >
        {{
          music.audioStatus === "playing"
            ? "Na żywo"
            : music.audioStatus === "buffering"
            ? "Łączenie..."
            : music.audioStatus === "error"
            ? "Błąd"
            : "Pauza"
        }}
      </span>
    </div>

    <div class="my-2 flex flex-col items-center text-center">
      <div
        class="aspect-square w-full max-w-[190px] overflow-hidden shadow-lg"
        :class="[
          MOTION.cardSpatial,
          music.audioStatus === 'playing' ? 'rounded-[28px] scale-100 ring-2 ring-[var(--md-primary)]/40' : 'rounded-[20px] scale-[0.96] opacity-85',
        ]"
      >
        <StationArtwork v-if="music.currentStation" :station="music.currentStation" />
        <div v-else class="flex h-full w-full items-center justify-center bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]">
          <Radio class="h-10 w-10" />
        </div>
      </div>

      <h3 class="mt-3 w-full truncate text-base lg:text-lg font-bold text-[var(--md-on-surface)]">
        {{ music.currentStation?.name ?? "Brak aktywnej stacji" }}
      </h3>
      <p class="text-xs text-[var(--md-on-surface-variant)] truncate w-full">
        {{ music.currentStation?.moodLabel ?? "Połącz z serwerem radia" }}
      </p>
      <p v-if="music.audioError" class="mt-1 text-[11px] font-semibold text-red-400">
        {{ music.audioError }}
      </p>
    </div>

    <WavyProgressBar :playing="music.audioStatus === 'playing'" />

    <div class="flex flex-col gap-3">
      <div class="flex items-center justify-center gap-2.5">
        <button
          @click="music.prevStation()"
          :disabled="music.stations.length === 0"
          class="flex h-11 w-11 items-center justify-center rounded-[16px] bg-[var(--md-surface-high)] text-[var(--md-on-surface)] disabled:opacity-40"
          :class="MOTION.button"
        >
          <SkipBack class="h-4 w-4" />
        </button>

        <button
          @click="music.togglePlay()"
          :disabled="!music.currentStation"
          class="relative flex h-13 w-20 items-center justify-center rounded-[24px] bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md disabled:opacity-40"
          :class="MOTION.button"
        >
          <span
            v-if="music.audioStatus === 'playing'"
            class="absolute inset-0 rounded-[24px] bg-[var(--md-primary)] opacity-30 animate-ping"
          ></span>
          <Pause v-if="music.isPlaying" class="relative h-6 w-6" />
          <Play v-else class="relative ml-0.5 h-6 w-6" />
        </button>

        <button
          @click="music.nextStation()"
          :disabled="music.stations.length === 0"
          class="flex h-11 w-11 items-center justify-center rounded-[16px] bg-[var(--md-surface-high)] text-[var(--md-on-surface)] disabled:opacity-40"
          :class="MOTION.button"
        >
          <SkipForward class="h-4 w-4" />
        </button>
      </div>

      <div class="rounded-[16px] bg-[var(--md-surface-high)] px-3.5 py-2">
        <div class="mb-1.5 flex items-center justify-between text-[11px] font-bold text-[var(--md-on-surface-variant)]">
          <span class="flex items-center gap-1">
            <Volume2 class="h-3.5 w-3.5" />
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
</template>
