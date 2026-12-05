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
  <div class="flex flex-1 flex-row gap-3 lg:gap-4 h-full min-h-0 min-w-0 overflow-hidden w-full">
    <!-- LEWA STRONA: Feed 3 list z wlasnym pionowym scrollem -->
    <section class="flex flex-1 flex-col gap-3 rounded-[28px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/20 min-h-0 min-w-0 overflow-hidden" :class="MOTION.colorFlow">
      <div class="flex shrink-0 flex-wrap items-center gap-2">
        <button
          v-for="m in music.moods"
          :key="m.id"
          @click="music.fetchStations(m.id)"
          class="flex h-10 items-center gap-2 px-3.5 text-xs font-bold"
          :class="[
            MOTION.button,
            MOTION.morphShape(music.activeMood === m.id),
            music.activeMood === m.id
              ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md'
              : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface)] hover:bg-[var(--md-secondary-container)]',
          ]"
        >
          <component :is="moodIcon(m.id)" class="h-3.5 w-3.5" />
          <span>{{ m.title }}</span>
        </button>
      </div>

      <div class="flex-1 space-y-6 overflow-y-auto overflow-x-hidden pr-2 min-h-0 min-w-0 [scrollbar-width:thin]">
        <div>
          <h3 class="mb-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Szybki wybór (3×3)
          </h3>
          <MusicGridView />
        </div>

        <div>
          <h3 class="mb-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Wszystkie stacje
          </h3>
          <MusicCompactView />
        </div>

        <div class="pb-2 min-w-0 overflow-hidden">
          <h3 class="mb-2 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Odkrywaj w karuzeli
          </h3>
          <MusicCarouselView />
        </div>
      </div>
    </section>

    <!-- PRAWA STRONA: Player -->
    <aside class="flex shrink-0 flex-col gap-3 w-80 xl:w-[340px] h-full min-h-0 overflow-hidden">
      <TopStatusPill />
      <MusicNowPlaying />
    </aside>
  </div>
</template>
