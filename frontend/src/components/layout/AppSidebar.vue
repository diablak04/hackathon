<script setup lang="ts">
import { ref } from "vue"
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { useMusicStore } from "@/stores/musicStore"
import { useTvStore } from "@/stores/tvStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES, CIRCLE_SHAPE } from "@/lib/expressiveShapes"
import { Home, Music, Tv, Thermometer, CheckSquare, Settings, Lock, User } from "@lucide/vue"

const store = useHomeStore()
const musicStore = useMusicStore()
const tvStore = useTvStore()

const shapeStep = ref(0)
const assignedShape = ref<Record<string, number>>({ home: 0 })

const navItems: { id: NavSection; icon: unknown }[] = [
  { id: "home", icon: Home },
  { id: "music", icon: Music },
  { id: "tv", icon: Tv },
  { id: "climate", icon: Thermometer },
  { id: "tasks", icon: CheckSquare },
]

function selectNav(id: NavSection) {
  if (store.activeNav !== id) {
    shapeStep.value = (shapeStep.value + 1) % EXPRESSIVE_SHAPES.length
    assignedShape.value[id] = shapeStep.value
  }
  store.activeNav = id
}

function getButtonPath(id: NavSection): string {
  if (store.activeNav !== id) return CIRCLE_SHAPE
  const idx = assignedShape.value[id] ?? 0
  return EXPRESSIVE_SHAPES[idx] ?? EXPRESSIVE_SHAPES[0]!
}

function lockScreen() {
  store.isAmbient = true
  androidBridge.setBrightness(15)
}
</script>

<template>
  <aside class="flex h-full w-20 shrink-0 flex-col items-center justify-between rounded-[32px] bg-[var(--md-surface-container)] py-4">
    <div class="flex flex-col items-center gap-4">
      <div class="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] ring-2 ring-[var(--md-primary)]/40">
        <User class="h-6 w-6" />
      </div>

      <div class="h-px w-8 bg-[var(--md-outline-variant)]/60"></div>
    </div>

    <div class="flex flex-col items-center gap-3">
      <button
        v-for="item in navItems"
        :key="item.id"
        type="button"
        @click="selectNav(item.id)"
        class="group relative flex h-12 w-12 items-center justify-center focus-visible:outline-none"
        :class="[
          MOTION.button,
          store.activeNav === item.id ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
        ]"
      >
        <svg
          viewBox="0 0 100 100"
          class="pointer-events-none absolute inset-0 h-full w-full transition-transform duration-350 ease-[cubic-bezier(0.2,0,0,1)]"
          :class="
            store.activeNav === item.id
              ? 'scale-110 fill-[var(--md-primary)]'
              : 'scale-90 fill-[var(--md-surface-high)] opacity-60 group-hover:scale-100 group-hover:opacity-100'
          "
        >
          <path :d="getButtonPath(item.id)" />
        </svg>
        <component :is="item.icon" class="relative z-10 h-5 w-5" />
        <span
          v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
          class="absolute right-0.5 top-0.5 z-20 h-2.5 w-2.5 rounded-full bg-emerald-400"
        ></span>
      </button>
    </div>

    <div class="flex flex-col items-center gap-3">
      <button
        type="button"
        @click="selectNav('settings')"
        class="relative flex h-12 w-12 items-center justify-center focus-visible:outline-none"
        :class="[
          MOTION.button,
          store.activeNav === 'settings' ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
        ]"
      >
        <svg
          viewBox="0 0 100 100"
          class="pointer-events-none absolute inset-0 h-full w-full transition-transform duration-350 ease-[cubic-bezier(0.2,0,0,1)]"
          :class="
            store.activeNav === 'settings'
              ? 'scale-110 fill-[var(--md-primary)]'
              : 'scale-90 fill-[var(--md-surface-high)] opacity-70 hover:scale-100'
          "
        >
          <path :d="getButtonPath('settings')" />
        </svg>
        <Settings class="relative z-10 h-5 w-5" />
      </button>

      <button
        type="button"
        @click="lockScreen"
        class="relative flex h-12 w-12 items-center justify-center rounded-full bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-secondary-container)] hover:text-[var(--md-on-secondary-container)] focus-visible:outline-none"
        :class="MOTION.button"
      >
        <Lock class="h-5 w-5" />
      </button>
    </div>
  </aside>
</template>
