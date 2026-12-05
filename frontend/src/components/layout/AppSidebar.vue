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
  { id: "music", icon: Music, label: "Muzyka i Radio" },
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
    <button
      @click="toggleAmbient"
      title="Przełącz tryb pasywny"
      class="flex h-16 w-16 items-center justify-center rounded-full bg-white text-zinc-900 shadow-[0_2px_10px_rgba(0,0,0,0.04)]"
      :class="[MOTION.snappy, MOTION.press]"
    >
      <Sparkles class="h-6 w-6" />
    </button>

    <div class="flex items-center gap-2 rounded-full bg-white p-2 shadow-[0_2px_10px_rgba(0,0,0,0.04)] lg:flex-1 lg:flex-col lg:justify-between lg:py-5">
      <div class="flex items-center gap-2 lg:flex-col lg:gap-2.5">
        <button
          v-for="item in navItems"
          :key="item.id"
          @click="store.activeNav = item.id"
          :title="item.label"
          class="relative flex h-12 w-12 items-center justify-center rounded-full"
          :class="[
            MOTION.snappy,
            MOTION.press,
            store.activeNav === item.id
              ? 'bg-zinc-900 text-white shadow-sm'
              : 'text-zinc-400 hover:bg-zinc-100 hover:text-zinc-800',
          ]"
        >
          <component :is="item.icon" class="h-5 w-5" />
          <span
            v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
            class="absolute right-2.5 top-2.5 h-2 w-2 rounded-full bg-emerald-500 animate-pulse"
          ></span>
        </button>
      </div>

      <div class="hidden h-px w-6 bg-zinc-200 lg:block"></div>

      <div class="flex items-center gap-2 lg:flex-col lg:gap-3">
        <div
          title="Bateria Docka: 80%"
          class="flex h-10 w-10 items-center justify-center rounded-full bg-zinc-100 text-emerald-600"
        >
          <BatteryCharging class="h-4 w-4" />
        </div>

        <button
          @click="store.cycleProfile"
          :title="store.activeProfile.name"
          class="flex h-12 w-12 items-center justify-center rounded-full bg-zinc-900 text-base font-semibold text-white shadow-sm"
          :class="[MOTION.snappy, MOTION.press]"
        >
          {{ store.activeProfile.short }}
        </button>
      </div>
    </div>
  </aside>
</template>
