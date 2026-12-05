<script setup lang="ts">
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { useMusicStore } from "@/stores/musicStore"
import { useTvStore } from "@/stores/tvStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { Sparkles, Home, Music, Tv, Thermometer, CheckSquare, BatteryCharging } from "@lucide/vue"

const store = useHomeStore()
const musicStore = useMusicStore()
const tvStore = useTvStore()

const navItems: { id: NavSection; icon: unknown; label: string }[] = [
  { id: "home", icon: Home, label: "Dom" },
  { id: "music", icon: Music, label: "Muzyka" },
  { id: "tv", icon: Tv, label: "Telewizja" },
  { id: "climate", icon: Thermometer, label: "Klimat" },
  { id: "tasks", icon: CheckSquare, label: "Taski" },
]

function toggleAmbient() {
  store.isAmbient = !store.isAmbient
  androidBridge.setBrightness(store.isAmbient ? 15 : 85)
}
</script>

<template>
  <aside class="flex shrink-0 items-center justify-between gap-4 lg:w-20 lg:flex-col lg:py-1">
    <!-- M3 Expressive Flower/Scalloped FAB -->
    <button
      @click="toggleAmbient"
      title="Przełącz tryb pasywny"
      class="group relative flex h-16 w-16 items-center justify-center text-[var(--md-on-primary-container)]"
      :class="[MOTION.snappy, MOTION.press]"
    >
      <svg
        viewBox="0 0 100 100"
        class="h-full w-full fill-[var(--md-primary-container)] drop-shadow-md transition-transform duration-700 ease-[cubic-bezier(0.34,1.56,0.64,1)] group-hover:rotate-45"
      >
        <path d="M50,4 C59,4 63,12 71,15 C79,18 87,15 92,22 C97,29 91,37 93,46 C95,55 96,61 91,69 C86,77 78,76 72,83 C66,90 61,96 50,96 C39,96 34,90 28,83 C22,76 14,77 9,69 C4,61 5,55 7,46 C9,37 3,29 8,22 C13,15 21,18 29,15 C37,12 41,4 50,4 Z" />
      </svg>
      <Sparkles class="absolute h-6 w-6" />
    </button>

    <!-- Expressive Navigation Rail -->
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
          class="relative flex h-12 w-14 items-center justify-center"
          :class="[
            MOTION.snappy,
            MOTION.press,
            MOTION.morphShape(store.activeNav === item.id),
            store.activeNav === item.id
              ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-md'
              : 'bg-[var(--md-surface-high)]/40 text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-high)]',
          ]"
        >
          <component :is="item.icon" class="h-5 w-5" />
          <span
            v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
            class="absolute right-2.5 top-2 h-2 w-2 rounded-full bg-emerald-400 animate-ping"
          ></span>
        </button>
      </div>

      <div class="hidden h-px w-8 bg-[var(--md-outline-variant)] lg:block"></div>

      <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
        <div
          title="Bateria Docka: 80%"
          class="flex h-10 w-10 items-center justify-center rounded-2xl bg-[var(--md-surface-high)] text-[var(--md-primary)]"
        >
          <BatteryCharging class="h-4 w-4" />
        </div>

        <button
          @click="store.cycleProfile"
          :title="store.activeProfile.name"
          class="flex h-12 w-12 items-center justify-center rounded-[18px] bg-[var(--md-tertiary-container)] text-base font-bold text-[var(--md-on-tertiary-container)] shadow-sm hover:rounded-full"
          :class="[MOTION.snappy, MOTION.press]"
        >
          {{ store.activeProfile.short }}
        </button>
      </div>
    </div>
  </aside>
</template>
