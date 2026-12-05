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
    <!-- M3 Large FAB (zaokraglony kwadrat Material You) -->
    <button
      @click="toggleAmbient"
      title="Przełącz tryb pasywny"
      class="flex h-16 w-16 items-center justify-center rounded-[22px] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] shadow-sm"
      :class="[MOTION.snappy, MOTION.press]"
    >
      <Sparkles class="h-6 w-6" />
    </button>

    <!-- M3 Navigation Rail -->
    <div
      class="flex items-center gap-2 rounded-[32px] bg-[var(--md-surface-lowest)] p-2 shadow-sm lg:flex-1 lg:flex-col lg:justify-between lg:py-5"
      :class="MOTION.colorFlow"
    >
      <div class="flex items-center gap-2 lg:flex-col lg:gap-2.5">
        <button
          v-for="item in navItems"
          :key="item.id"
          @click="store.activeNav = item.id"
          :title="item.label"
          class="relative flex h-11 w-14 items-center justify-center rounded-full"
          :class="[
            MOTION.snappy,
            MOTION.press,
            store.activeNav === item.id
              ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
              : 'text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-container)]',
          ]"
        >
          <component :is="item.icon" class="h-5 w-5" />
          <span
            v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
            class="absolute right-2.5 top-2 h-2 w-2 rounded-full bg-[var(--md-primary)] animate-pulse"
          ></span>
        </button>
      </div>

      <div class="hidden h-px w-8 bg-[var(--md-outline-variant)] opacity-50 lg:block"></div>

      <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
        <div
          title="Bateria Docka: 80%"
          class="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--md-surface-container)] text-[var(--md-primary)]"
        >
          <BatteryCharging class="h-4 w-4" />
        </div>

        <button
          @click="store.cycleProfile"
          :title="store.activeProfile.name"
          class="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--md-primary)] text-base font-semibold text-[var(--md-on-primary)] shadow-sm"
          :class="[MOTION.snappy, MOTION.press]"
        >
          {{ store.activeProfile.short }}
        </button>
      </div>
    </div>
  </aside>
</template>
