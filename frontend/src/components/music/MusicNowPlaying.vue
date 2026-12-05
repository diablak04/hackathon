<script setup lang="ts">
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import StationArtwork from "./StationArtwork.vue"
import WavyProgressBar from "./WavyProgressBar.vue"
import { Slider } from "@/components/ui/slider"
import { Play, Pause, SkipBack, SkipForward, Volume2 } from "@lucide/vue"

const music = useMusicStore()
</script>

<template>
  <div
    class="flex flex-1 flex-col justify-between rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/25"
    :class="MOTION.colorFlow"
  >
    <div class="flex items-center justify-between">
      <span class="text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
        Teraz gra
      </span>
      <span
        class="rounded-[16px] px-3 py-1 text-xs font-bold"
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

    <!-- Okladka reagujaca na granie -->
    <div class="my-4 flex flex-col items-center text-center">
      <div
        class="aspect-square w-44 overflow-hidden shadow-xl"
        :class="[
          MOTION.cardSpatial,
          music.audioStatus === 'playing' ? 'rounded-[32px] scale-100 ring-2 ring-[var(--md-primary)]/40' : 'rounded-[22px] scale-95 opacity-85',
        ]"
      >
        <StationArtwork :station="music.currentStation" />
      </div>

      <h3 class="mt-4 w-full truncate text-xl font-bold text-[var(--md-on-surface)]">
        {{ music.currentStation.name }}
      </h3>
      <p class="mt-0.5 text-sm text-[var(--md-on-surface-variant)]">
        {{ music.currentStation.moodLabel }}
      </p>
      <p v-if="music.audioError" class="mt-1.5 text-xs font-semibold text-red-400">
        {{ music.audioError }}
      </p>
    </div>

    <!-- Falujacy progress bar z Metrolist -->
    <WavyProgressBar :playing="music.audioStatus === 'playing'" />

    <!-- Przyciski sterowania w stylu Metrolist Expressive -->
    <div class="mt-2 flex flex-col gap-4">
      <div class="flex items-center justify-center gap-3">
        <button
          @click="music.prevStation()"
          class="flex h-12 w-12 items-center justify-center bg-[var(--md-surface-high)] text-[var(--md-on-surface)]"
          :class="[MOTION.button, MOTION.morphShape(music.isPlaying)]"
        >
          <SkipBack class="h-5 w-5" />
        </button>

        <button
          @click="music.togglePlay()"
          class="relative flex h-16 w-24 items-center justify-center bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-lg"
          :class="[MOTION.button, MOTION.morphShape(music.isPlaying)]"
        >
          <span
            v-if="music.audioStatus === 'playing'"
            class="absolute inset-0 rounded-[28px] bg-[var(--md-primary)] opacity-30 animate-ping"
          ></span>
          <Pause v-if="music.isPlaying" class="relative h-7 w-7" />
          <Play v-else class="relative ml-0.5 h-7 w-7" />
        </button>

        <button
          @click="music.nextStation()"
          class="flex h-12 w-12 items-center justify-center bg-[var(--md-surface-high)] text-[var(--md-on-surface)]"
          :class="[MOTION.button, MOTION.morphShape(music.isPlaying)]"
        >
          <SkipForward class="h-5 w-5" />
        </button>
      </div>

      <div class="rounded-[20px] bg-[var(--md-surface-high)] px-4 py-3">
        <div class="mb-2 flex items-center justify-between text-xs font-bold text-[var(--md-on-surface-variant)]">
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
</template>
