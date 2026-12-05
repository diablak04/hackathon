<script setup lang="ts">
import { useMusicStore } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import StationArtwork from "./StationArtwork.vue"
import { Radio } from "@lucide/vue"

const music = useMusicStore()
</script>

<template>
  <div class="grid h-full grid-cols-2 gap-3.5 overflow-y-auto pr-1 sm:grid-cols-3">
    <button
      v-for="st in music.stations.slice(0, 9)"
      :key="st.id"
      @click="music.playStation(st)"
      class="group relative aspect-[4/3] overflow-hidden text-left shadow-md"
      :class="[
        MOTION.button,
        MOTION.morphShape(music.currentStation.id === st.id && music.isPlaying),
        music.currentStation.id === st.id && music.isPlaying
          ? 'ring-3 ring-[var(--md-primary)]'
          : 'ring-1 ring-white/10',
      ]"
    >
      <StationArtwork :station="st" />
      <div class="absolute inset-0 bg-gradient-to-t from-black/85 via-black/25 to-transparent"></div>

      <div
        v-if="music.currentStation.id === st.id && music.isPlaying"
        class="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-[12px] bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow"
      >
        <Radio class="h-4 w-4 animate-pulse" />
      </div>

      <div class="absolute inset-x-0 bottom-0 p-3.5">
        <p class="truncate text-sm font-bold text-white">{{ st.name }}</p>
        <p class="truncate text-[11px] font-medium text-white/75">{{ st.moodLabel }}</p>
      </div>
    </button>
  </div>
</template>
