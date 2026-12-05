<script setup lang="ts">
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { useMusicStore } from "@/stores/musicStore"
import { useTvStore } from "@/stores/tvStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { Sparkles, Home, Music, Tv, Thermometer, CheckSquare, Settings } from "@lucide/vue"

const store = useHomeStore()
const musicStore = useMusicStore()
const tvStore = useTvStore()

const navItems: { id: NavSection; icon: unknown; label: string; shapePath: string }[] = [
  {
    id: "home",
    icon: Home,
    label: "Dom",
    // 4-listna koniczyna M3
    shapePath: "M50,6 C65,6 70,18 78,22 C86,26 94,35 94,50 C94,65 86,74 78,78 C70,82 65,94 50,94 C35,94 30,82 22,78 C14,74 6,65 6,50 C6,35 14,26 22,22 C30,18 35,6 50,6 Z",
  },
  {
    id: "music",
    icon: Music,
    label: "Muzyka",
    // 6-platkowy ksztalt falowany M3
    shapePath: "M50,5 C58,5 63,11 70,14 C77,17 85,15 90,22 C95,29 91,37 93,45 C95,53 95,62 90,69 C85,76 77,77 70,82 C63,87 58,95 50,95 C42,95 37,87 30,82 C23,77 15,76 10,69 C5,62 5,53 7,45 C9,37 5,29 10,22 C15,15 23,17 30,14 C37,11 42,5 50,5 Z",
  },
  {
    id: "tv",
    icon: Tv,
    label: "Telewizja",
    // Zaokraglony romb / gwiazda 4-ramienna
    shapePath: "M50,4 C63,19 81,37 96,50 C81,63 63,81 50,96 C37,81 19,63 4,50 C19,37 37,19 50,4 Z",
  },
  {
    id: "climate",
    icon: Thermometer,
    label: "Klimat",
    // Zaokraglony szesciokat
    shapePath: "M44,8 Q50,4 56,8 L84,24 Q90,28 90,35 L90,65 Q90,72 84,76 L56,92 Q50,96 44,92 L16,76 Q10,72 10,65 L10,35 Q10,28 16,24 Z",
  },
  {
    id: "tasks",
    icon: CheckSquare,
    label: "Taski",
    // Miekkie squircle
    shapePath: "M26,8 L74,8 Q92,8 92,26 L92,74 Q92,92 74,92 L26,92 Q8,92 8,74 L8,26 Q8,8 26,8 Z",
  },
]

function toggleAmbient() {
  store.isAmbient = !store.isAmbient
  androidBridge.setBrightness(store.isAmbient ? 15 : 85)
}
</script>

<template>
  <aside class="flex shrink-0 items-center justify-between gap-4 lg:w-20 lg:flex-col lg:py-1">
    <!-- Gorny przycisk Ambient (Cookie FAB) -->
    <button
      @click="toggleAmbient"
      title="Przełącz tryb pasywny"
      class="group relative flex h-16 w-16 items-center justify-center text-[var(--md-on-primary-container)]"
      :class="MOTION.button"
    >
      <svg
        viewBox="0 0 100 100"
        class="h-full w-full fill-[var(--md-primary-container)] drop-shadow-md transition-transform duration-500 ease-[cubic-bezier(0.2,0,0,1)] group-hover:rotate-45"
      >
        <path d="M50,4 C59,4 63,12 71,15 C79,18 87,15 92,22 C97,29 91,37 93,46 C95,55 96,61 91,69 C86,77 78,76 72,83 C66,90 61,96 50,96 C39,96 34,90 28,83 C22,76 14,77 9,69 C4,61 5,55 7,46 C9,37 3,29 8,22 C13,15 21,18 29,15 C37,12 41,4 50,4 Z" />
      </svg>
      <Sparkles class="absolute h-6 w-6" />
    </button>

    <!-- Navigation Rail (bez separatora, rozne ksztalty, krecenie aktywnego, na dole tylko Ustawienia) -->
    <div
      class="flex items-center gap-2 rounded-[32px] bg-[var(--md-surface-container)] p-2 shadow-lg shadow-black/20 lg:flex-1 lg:flex-col lg:justify-between lg:py-5"
      :class="MOTION.colorFlow"
    >
      <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
        <button
          v-for="item in navItems"
          :key="item.id"
          @click="store.activeNav = item.id"
          :title="item.label"
          class="relative flex h-13 w-13 items-center justify-center"
          :class="[
            MOTION.button,
            store.activeNav === item.id ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
          ]"
        >
          <svg
            viewBox="0 0 100 100"
            class="h-full w-full transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
            :class="store.activeNav === item.id
              ? 'fill-[var(--md-primary)] scale-105 animate-[spin_14s_linear_infinite]'
              : 'fill-[var(--md-surface-high)] hover:scale-105'"
          >
            <path :d="item.shapePath" />
          </svg>
          <component :is="item.icon" class="relative z-10 h-5 w-5" />
          <span
            v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
            class="absolute right-1.5 top-1.5 z-20 h-2.5 w-2.5 rounded-full bg-emerald-400 animate-ping"
          ></span>
        </button>
      </div>

      <!-- Na dole tylko przycisk Ustawień (na razie bez akcji) -->
      <button
        @click="() => {}"
        title="Ustawienia"
        class="flex h-12 w-12 items-center justify-center rounded-[18px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-secondary-container)] hover:text-[var(--md-on-secondary-container)]"
        :class="MOTION.button"
      >
        <Settings class="h-5 w-5" />
      </button>
    </div>
  </aside>
</template>
