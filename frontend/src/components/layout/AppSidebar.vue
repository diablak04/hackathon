<script setup lang="ts">
import { ref } from "vue"
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { useMusicStore } from "@/stores/musicStore"
import { useTvStore } from "@/stores/tvStore"
import { androidBridge } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import HouseholdPanel from "@/components/faceid/HouseholdPanel.vue"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { EXPRESSIVE_SHAPES, CIRCLE_SHAPE } from "@/lib/expressiveShapes"
import { Home, Music, Tv, CheckSquare, Settings, Lock, User, Coffee } from "@lucide/vue"

const store = useHomeStore()
const musicStore = useMusicStore()
const tvStore = useTvStore()

/** Domownicy: Face ID, role, godziny dzieci, PIN rodzica, nasluch "Hey Jarvis". */
const showHousehold = ref(false)
const shapeStep = ref(0)
const assignedShape = ref<Record<string, number>>({ home: 0 })
const caffeineShapeIdx = ref(0)

const navItems: { id: NavSection; icon: unknown }[] = [
  { id: "home", icon: Home },
  { id: "music", icon: Music },
  { id: "tv", icon: Tv },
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

function toggleCaffeine() {
  if (!store.caffeineEnabled) {
    caffeineShapeIdx.value = Math.floor(Math.random() * EXPRESSIVE_SHAPES.length)
  }
  store.toggleCaffeine()
}

/** Klodka: koniec sesji (Face ID / PIN) i wygaszacz - dotkniecie pokaze ekran blokady. */
function lockScreen() {
  useFaceIdStore().lock("Zablokowano ręcznie")
  store.enterScreensaver()
}
</script>

<template>
  <aside class="flex h-full w-20 shrink-0 flex-col items-center justify-between rounded-[32px] bg-[var(--md-surface-container)] py-4">
    <!-- Gora: Avatar uzytkownika + separator -->
    <div class="flex flex-col items-center gap-3.5">
      <button
        type="button"
        @click="showHousehold = true"
        title="Domownicy"
        class="flex h-[52px] w-[52px] items-center justify-center rounded-full bg-[var(--md-primary-container)] text-lg font-bold text-[var(--md-on-primary-container)] ring-2 ring-[var(--md-primary)]/40 focus-visible:outline-none"
        :class="MOTION.button"
      >
        <span v-if="store.activeProfile.name !== 'Wszyscy'">{{ store.activeProfile.short }}</span>
        <User v-else class="h-6 w-6" />
      </button>

      <div class="h-px w-8 bg-[var(--md-outline-variant)]/60"></div>
    </div>

    <!-- Srodek: PRZYWROCONE GLOWNE PRZYCISKI (Home, Muzyka, TV, Klimat, Zadania) -->
    <div class="flex flex-col items-center gap-2.5">
      <button
        v-for="item in navItems"
        :key="item.id"
        type="button"
        @click="selectNav(item.id)"
        class="group relative flex h-[52px] w-[52px] items-center justify-center focus-visible:outline-none"
        :class="[
          MOTION.button,
          store.activeNav === item.id ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
        ]"
      >
        <svg
          viewBox="0 0 100 100"
          class="pointer-events-none absolute inset-0 h-full w-full transition-transform duration-500 ease-[cubic-bezier(0.2,0,0,1)]"
          :class="
            store.activeNav === item.id
              ? 'fill-[var(--md-primary)] scale-100 animate-[spin_16s_linear_infinite]'
              : 'fill-[var(--md-surface-high)] scale-90 opacity-70 group-hover:scale-95 group-hover:opacity-100'
          "
        >
          <path :d="getButtonPath(item.id)" />
        </svg>
        <component :is="item.icon" class="relative z-10 h-6 w-6" />
        <span
          v-if="(item.id === 'music' && musicStore.isPlaying) || (item.id === 'tv' && tvStore.isPlaying)"
          class="absolute right-0.5 top-0.5 z-20 h-2.5 w-2.5 rounded-full bg-emerald-400 animate-ping"
        ></span>
      </button>
    </div>

    <!-- Dol: Ustawienia, Kofeina, Blokada -->
    <div class="flex flex-col items-center gap-2.5">
      <button
        type="button"
        @click="selectNav('settings')"
        class="relative flex h-[52px] w-[52px] items-center justify-center focus-visible:outline-none"
        :class="[
          MOTION.button,
          store.activeNav === 'settings' ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
        ]"
      >
        <svg
          viewBox="0 0 100 100"
          class="pointer-events-none absolute inset-0 h-full w-full transition-transform duration-500 ease-[cubic-bezier(0.2,0,0,1)]"
          :class="
            store.activeNav === 'settings'
              ? 'fill-[var(--md-primary)] scale-100 animate-[spin_16s_linear_infinite]'
              : 'fill-[var(--md-surface-high)] scale-90 opacity-70 hover:opacity-100'
          "
        >
          <path :d="getButtonPath('settings')" />
        </svg>
        <Settings class="relative z-10 h-6 w-6" />
      </button>

      <button
        type="button"
        @click="toggleCaffeine"
        class="relative flex h-[52px] w-[52px] items-center justify-center focus-visible:outline-none"
        :class="[
          MOTION.button,
          store.caffeineEnabled ? 'text-[var(--md-on-primary)]' : 'text-[var(--md-on-surface-variant)]',
        ]"
      >
        <svg
          viewBox="0 0 100 100"
          class="pointer-events-none absolute inset-0 h-full w-full transition-transform duration-500 ease-[cubic-bezier(0.2,0,0,1)]"
          :class="
            store.caffeineEnabled
              ? 'fill-[var(--md-primary)] scale-100 animate-[spin_16s_linear_infinite]'
              : 'fill-[var(--md-surface-high)] scale-90 opacity-70 hover:opacity-100'
          "
        >
          <path :d="store.caffeineEnabled ? (EXPRESSIVE_SHAPES[caffeineShapeIdx] || EXPRESSIVE_SHAPES[0]) : CIRCLE_SHAPE" />
        </svg>
        <Coffee class="relative z-10 h-6 w-6" />
      </button>

      <button
        type="button"
        @click="lockScreen"
        class="relative flex h-[52px] w-[52px] items-center justify-center rounded-full bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-secondary-container)] hover:text-[var(--md-on-secondary-container)] focus-visible:outline-none"
        :class="MOTION.button"
      >
        <Lock class="h-6 w-6" />
      </button>
    </div>
    <HouseholdPanel v-if="showHousehold" @close="showHousehold = false" />
  </aside>
</template>
