<script setup lang="ts">
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import StationArtwork from "./StationArtwork.vue"
import { Radio, Play } from "@lucide/vue"

const music = useMusicStore()
</script>

<template>
  <div class="grid grid-cols-1 gap-2.5 overflow-y-auto pr-1 sm:grid-cols-2">
    <button
      v-for="st in music.stations"
      :key="st.id"
      @click="music.playStation(st)"
      class="flex items-center justify-between gap-3 p-2.5 pr-4 text-left"
      :class="[
        MOTION.button,
        MOTION.morphShape(music.currentStation.id === st.id && music.isPlaying),
        music.currentStation.id === st.id && music.isPlaying
          ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] shadow-md'
          : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-surface-highest)]',
      ]"
    >
      <div class="flex min-w-0 items-center gap-3">
        <div class="h-12 w-12 shrink-0 overflow-hidden rounded-[14px]">
          <StationArtwork :station="st" />
        </div>
        <div class="min-w-0">
          <p class="truncate text-sm font-bold">{{ st.name }}</p>
          <p class="truncate text-xs opacity-70">{{ st.moodLabel }} · {{ st.codec }}</p>
        </div>
      </div>

      <div
        class="flex h-8 w-8 shrink-0 items-center justify-center rounded-[12px]"
        :class="music.currentStation.id === st.id && music.isPlaying ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]'"
      >
        <Radio v-if="music.currentStation.id === st.id && music.isPlaying" class="h-4 w-4 animate-pulse" />
        <Play v-else class="h-4 w-4" />
      </div>
    </button>
  </div>
</template>
