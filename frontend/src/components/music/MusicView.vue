<script setup lang="ts">
import { onMounted } from "vue"
import { useMusicStore, type MoodId, type MusicListMode } from "@/stores/musicStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import MusicGridView from "./MusicGridView.vue"
import MusicCompactView from "./MusicCompactView.vue"
import MusicCarouselView from "./MusicCarouselView.vue"
import MusicNowPlaying from "./MusicNowPlaying.vue"
import {
  Headphones,
  Coffee,
  CloudRain,
  Sparkles,
  LayoutGrid,
  List,
  GalleryHorizontalEnd,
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

const listModes: { id: MusicListMode; icon: unknown; label: string }[] = [
  { id: "grid", icon: LayoutGrid, label: "Siatka 3×3" },
  { id: "compact", icon: List, label: "Miniatury" },
  { id: "carousel", icon: GalleryHorizontalEnd, label: "Karuzela" },
]
</script>

<template>
  <div class="flex flex-1 flex-col gap-4 lg:flex-row lg:gap-5 min-h-0">
    <!-- LEWA/GLOWNA PRZESTRZEN MUZYCZNA -->
    <section class="flex flex-1 flex-col gap-4 rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 min-h-0" :class="MOTION.colorFlow">
      <!-- Gorny pasek: Nastroje + Przelacznik 3 typow list -->
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex flex-wrap items-center gap-2">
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

        <!-- M3 Expressive przelacznik 3 rodzajow list -->
        <div class="flex items-center gap-1 rounded-[22px] bg-[var(--md-surface-high)] p-1.5">
          <button
            v-for="mode in listModes"
            :key="mode.id"
            @click="music.listMode = mode.id"
            :title="mode.label"
            class="flex h-9 items-center gap-1.5 px-3 text-xs font-bold"
            :class="[
              MOTION.button,
              MOTION.morphShape(music.listMode === mode.id),
              music.listMode === mode.id
                ? 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'
                : 'text-[var(--md-on-surface-variant)]',
            ]"
          >
            <component :is="mode.icon" class="h-4 w-4" />
            <span class="hidden sm:inline">{{ mode.label }}</span>
          </button>
        </div>
      </div>

      <!-- Obszar wybranej listy z plynnym przejsciem -->
      <div class="flex-1 overflow-hidden pt-1 min-h-0">
        <Transition
          mode="out-in"
          :enter-active-class="MOTION.viewSwap.enterActive"
          :enter-from-class="MOTION.viewSwap.enterFrom"
          :enter-to-class="MOTION.viewSwap.enterTo"
          :leave-active-class="MOTION.viewSwap.leaveActive"
          :leave-from-class="MOTION.viewSwap.leaveFrom"
          :leave-to-class="MOTION.viewSwap.leaveTo"
        >
          <MusicGridView v-if="music.listMode === 'grid'" key="grid" />
          <MusicCompactView v-else-if="music.listMode === 'compact'" key="compact" />
          <MusicCarouselView v-else key="carousel" />
        </Transition>
      </div>
    </section>

    <!-- PRAWA KOLUMNA: Status + Teraz Gra w stylu Metrolist -->
    <aside class="flex shrink-0 flex-col gap-4 lg:w-80 lg:gap-5 min-h-0">
      <TopStatusPill />
      <MusicNowPlaying />
    </aside>
  </div>
</template>
