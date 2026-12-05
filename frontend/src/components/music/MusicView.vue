<script setup lang="ts">
import { onMounted } from "vue"
import { useMusicStore, type MoodId } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import MusicGridView from "./MusicGridView.vue"
import MusicCompactView from "./MusicCompactView.vue"
import MusicCarouselView from "./MusicCarouselView.vue"
import MusicNowPlaying from "./MusicNowPlaying.vue"
import { Headphones, Coffee, CloudRain, Sparkles, Compass } from "@lucide/vue"

const music = useMusicStore()

onMounted(() => {
  music.connectWebSocket()
  music.fetchStations(music.activeMood)
})

function moodIcon(id: MoodId) {
  if (id === "morning") return Coffee
  if (id === "rainy") return CloudRain
  if (id === "christmas") return Sparkles
  if (id === "lofi") return Headphones
  return Compass
}
</script>

<template>
  <div class="flex flex-1 flex-col gap-4 lg:flex-row lg:gap-5 min-h-0">
    <!-- LEWA/GLOWNA PRZESTRZEN: Jeden scrollowalny widok ze wszystkimi 3 listami pod soba -->
    <section class="flex flex-1 flex-col gap-4 rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 min-h-0" :class="MOTION.colorFlow">
      <!-- Filtry nastrojow (bez zakladek trybow list!) -->
      <div class="flex shrink-0 flex-wrap items-center gap-2">
        <button
          v-for="m in music.moods"
          :key="m.id"
          @click="music.fetchStations(m.id)"
          class="flex h-11 items-center gap-2 px-4 text-sm font-bold"
          :class="[
            MOTION.button,
            MOTION.morphShape(music.activeMood === m.id),
            music.activeMood === m.id
              ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md'
              : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-secondary-container)]',
          ]"
        >
          <component :is="moodIcon(m.id)" class="h-4 w-4" />
          <span>{{ m.title }}</span>
        </button>
      </div>

      <!-- Scrollowalny w dol feed wszystkich 3 rodzajow list jedna pod druga -->
      <div class="flex-1 space-y-7 overflow-y-auto pr-2 pt-1 [scrollbar-width:thin]">
        <div>
          <h3 class="mb-3 text-base font-bold tracking-tight text-[var(--md-on-surface)]">
            Szybki wybór
          </h3>
          <MusicGridView />
        </div>

        <div>
          <h3 class="mb-3 text-base font-bold tracking-tight text-[var(--md-on-surface)]">
            Wszystkie stacje
          </h3>
          <MusicCompactView />
        </div>

        <div class="pb-2">
          <h3 class="mb-3 text-base font-bold tracking-tight text-[var(--md-on-surface)]">
            Odkrywaj w karuzeli
          </h3>
          <MusicCarouselView />
        </div>
      </div>
    </section>

    <!-- PRAWA KOLUMNA: Szerszy panel Teraz Gra (400px) -->
    <aside class="flex shrink-0 flex-col gap-4 lg:w-[400px] min-h-0">
      <TopStatusPill />
      <MusicNowPlaying />
    </aside>
  </div>
</template>
