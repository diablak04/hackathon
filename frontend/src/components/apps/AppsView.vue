<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from "vue"
import { androidBridge, type LauncherApp } from "@/services/androidBridge"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES, CIRCLE_SHAPE } from "@/lib/expressiveShapes"
import { LayoutGrid, Search, Star, X, Film, MessageCircle, Wrench, Gamepad2, Shapes } from "@lucide/vue"

/**
 * Szuflada aplikacji (HomeDock jako launcher Androida). Kafel = ikona w ksztalcie M3 Expressive
 * (staly ksztalt na aplikacje), dotkniecie: ksztalt morfuje do kola i aplikacja startuje.
 * Przytrzymanie = przypnij do Ulubionych (pamietane na tablecie).
 */
const apps = ref<LauncherApp[]>([])
const query = ref("")
const category = ref<string>("all")
const launching = ref<string | null>(null)
const toast = ref<string | null>(null)
const searchOpen = ref(false)
const isPreview = !androidBridge.isNative()

const FAV_KEY = "homedock.favoriteApps"
const favorites = ref<string[]>(JSON.parse(localStorage.getItem(FAV_KEY) ?? "[]"))

const CATEGORIES = [
  { id: "all", label: "Wszystkie", icon: LayoutGrid },
  { id: "fav", label: "Ulubione", icon: Star },
  { id: "media", label: "Media", icon: Film },
  { id: "social", label: "Rozmowy", icon: MessageCircle },
  { id: "tools", label: "Narzędzia", icon: Wrench },
  { id: "games", label: "Gry", icon: Gamepad2 },
  { id: "other", label: "Inne", icon: Shapes },
]

function load() {
  apps.value = [...androidBridge.listApps()].sort((a, b) => a.label.localeCompare(b.label, "pl"))
}

const visible = computed(() => {
  const q = query.value.trim().toLowerCase()
  let list = apps.value
  if (q) list = list.filter((a) => a.label.toLowerCase().includes(q))
  else if (category.value === "fav") list = list.filter((a) => favorites.value.includes(a.packageName))
  else if (category.value !== "all") list = list.filter((a) => (a.category ?? "other") === category.value)
  return list
})
const favApps = computed(() => apps.value.filter((a) => favorites.value.includes(a.packageName)))
const usedCategories = computed(() =>
  CATEGORIES.filter((c) => c.id === "all" || (c.id === "fav" ? favApps.value.length > 0 : apps.value.some((a) => (a.category ?? "other") === c.id))),
)

/** Staly ksztalt i kolor dla aplikacji (hash nazwy pakietu) - ikona zawsze wyglada tak samo. */
function hash(s: string) {
  let h = 0
  for (const ch of s) h = (h * 31 + ch.charCodeAt(0)) | 0
  return Math.abs(h)
}
const TONES = [
  "fill-[var(--md-primary-container)] text-[var(--md-on-primary-container)]",
  "fill-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]",
  "fill-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]",
]
const shapeOf = (a: LauncherApp) => (launching.value === a.packageName ? CIRCLE_SHAPE : EXPRESSIVE_SHAPES[hash(a.packageName) % EXPRESSIVE_SHAPES.length]!)
const toneOf = (a: LauncherApp) => TONES[hash(a.label) % TONES.length]!

function launch(a: LauncherApp) {
  if (longPressed) return // to bylo przytrzymanie (ulubione)
  launching.value = a.packageName
  setTimeout(() => {
    const ok = androidBridge.launchApp(a.packageName)
    if (!ok) showToast(isPreview ? `Podgląd – na tablecie otworzy się „${a.label}”` : `Nie udało się otworzyć „${a.label}”`)
    setTimeout(() => (launching.value = null), 400)
  }, 220)
}

function toggleFavorite(a: LauncherApp) {
  const i = favorites.value.indexOf(a.packageName)
  if (i >= 0) favorites.value.splice(i, 1)
  else favorites.value.push(a.packageName)
  localStorage.setItem(FAV_KEY, JSON.stringify(favorites.value))
  showToast(i >= 0 ? `Odpięto „${a.label}”` : `„${a.label}” w Ulubionych`)
}

// przytrzymanie = ulubione
let pressTimer: ReturnType<typeof setTimeout> | null = null
let longPressed = false
function pressStart(a: LauncherApp) {
  longPressed = false
  pressTimer = setTimeout(() => {
    pressTimer = null
    longPressed = true
    toggleFavorite(a)
  }, 550)
}
function pressEnd() {
  if (pressTimer) clearTimeout(pressTimer)
  pressTimer = null
}

let toastTimer: ReturnType<typeof setTimeout> | undefined
function showToast(t: string) {
  toast.value = t
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => (toast.value = null), 2200)
}

function closeSearch() {
  query.value = ""
  searchOpen.value = false
}

let off: (() => void) | null = null
onMounted(() => {
  load()
  off = androidBridge.onPackagesChanged(load)
})
onUnmounted(() => off?.())
</script>

<template>
  <div class="flex min-h-0 min-w-0 flex-1 flex-col gap-4 overflow-hidden rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20">
    <header class="flex flex-wrap items-center gap-3">
      <div class="flex items-center gap-3">
        <div class="flex h-11 w-11 items-center justify-center rounded-2xl bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
          <LayoutGrid class="h-5 w-5" />
        </div>
        <div>
          <h2 class="text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">Aplikacje</h2>
          <p class="text-xs text-[var(--md-on-surface-variant)]">
            {{ apps.length }} zainstalowanych<span v-if="isPreview"> · podgląd w przeglądarce</span> · przytrzymaj, aby przypiąć
          </p>
        </div>
      </div>
      <span class="flex-1"></span>

      <!-- wyszukiwarka: kolko z lupa rozwija sie w pigulke -->
      <div
        class="flex h-12 items-center overflow-hidden rounded-full bg-[var(--md-surface-high)] transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
        :class="searchOpen ? 'w-72' : 'w-12'"
      >
        <button type="button" class="flex h-12 w-12 shrink-0 items-center justify-center text-[var(--md-on-surface-variant)]" aria-label="Szukaj" @click="searchOpen = true">
          <Search class="h-5 w-5" />
        </button>
        <input
          v-if="searchOpen"
          v-model="query"
          autofocus
          placeholder="Szukaj aplikacji"
          class="min-w-0 flex-1 bg-transparent text-[var(--md-on-surface)] outline-none placeholder:text-[var(--md-on-surface-variant)]"
          @keydown.esc="closeSearch"
        />
        <button v-if="searchOpen" type="button" class="flex h-12 w-10 shrink-0 items-center justify-center text-[var(--md-on-surface-variant)]" aria-label="Zamknij" @click="closeSearch">
          <X class="h-4 w-4" />
        </button>
      </div>
    </header>

    <!-- kategorie -->
    <div v-if="!query" class="flex flex-wrap gap-2">
      <button
        v-for="c in usedCategories"
        :key="c.id"
        type="button"
        class="flex h-10 items-center gap-2 px-4 text-sm font-bold"
        :class="[MOTION.button, category === c.id ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[14px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
        style="transition-property: border-radius, background-color, color, transform"
        @click="category = c.id"
      >
        <component :is="c.icon" class="h-4 w-4" />
        {{ c.label }}
      </button>
    </div>

    <!-- siatka aplikacji -->
    <div class="min-h-0 flex-1 overflow-y-auto pr-1">
      <p v-if="!visible.length" class="mt-16 text-center text-[var(--md-on-surface-variant)]">
        {{ query ? `Brak aplikacji „${query}”` : category === "fav" ? "Przytrzymaj aplikację, aby przypiąć ją tutaj" : "Brak aplikacji" }}
      </p>
      <TransitionGroup
        v-else
        tag="div"
        class="grid grid-cols-[repeat(auto-fill,minmax(112px,1fr))] gap-x-3 gap-y-5"
        move-class="transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
        enter-active-class="transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
        enter-from-class="opacity-0 scale-90"
      >
        <button
          v-for="a in visible"
          :key="a.packageName"
          type="button"
          class="group flex flex-col items-center gap-2 rounded-[24px] p-2 focus-visible:outline-none"
          :class="MOTION.button"
          @pointerdown="pressStart(a)"
          @pointerup="pressEnd"
          @pointerleave="pressEnd"
          @pointercancel="pressEnd"
          @click="launch(a)"
          @contextmenu.prevent
        >
          <div
            class="relative flex h-20 w-20 items-center justify-center transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] group-hover:scale-105"
            :class="launching === a.packageName ? 'scale-110' : ''"
          >
            <svg viewBox="0 0 100 100" class="absolute inset-0 h-full w-full transition-transform duration-500 group-hover:rotate-12" :class="toneOf(a)">
              <path :d="shapeOf(a)" />
            </svg>
            <img v-if="a.icon" :src="a.icon" :alt="a.label" class="relative h-11 w-11 object-contain" draggable="false" />
            <span v-else class="relative text-2xl font-black" :class="toneOf(a)">{{ a.label.charAt(0) }}</span>
            <span
              v-if="favorites.includes(a.packageName)"
              class="absolute -right-0.5 -top-0.5 flex h-6 w-6 items-center justify-center rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow"
            >
              <Star class="h-3.5 w-3.5 fill-current" />
            </span>
          </div>
          <span class="line-clamp-2 w-full text-center text-sm font-semibold leading-tight text-[var(--md-on-surface)]">{{ a.label }}</span>
        </button>
      </TransitionGroup>
    </div>

    <Transition
      enter-active-class="transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
      enter-from-class="translate-y-4 opacity-0"
      leave-active-class="transition-opacity duration-200"
      leave-to-class="opacity-0"
    >
      <div v-if="toast" class="fixed bottom-6 left-1/2 z-[70] -translate-x-1/2 rounded-[16px] bg-[var(--md-on-surface)] px-5 py-3 text-sm font-bold text-[var(--md-surface)] shadow-2xl">
        {{ toast }}
      </div>
    </Transition>
  </div>
</template>
