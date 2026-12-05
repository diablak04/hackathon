<script setup lang="ts">
import { computed } from "vue"
import { useHomeStore, type NavSection } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { useSimulatorStore } from "@/store/simulatorStore"
import { MOTION } from "@/lib/motion"
import { t } from "@/i18n"
import {
  Home,
  Music,
  Tv,
  Thermometer,
  CheckSquare,
  LayoutGrid,
  Settings,
} from "@lucide/vue"

const store = useHomeStore()
const taskStore = useTaskStore()
const sim = useSimulatorStore()

const navItems = computed<{ id: NavSection; icon: unknown; label: string; badge?: number }[]>(() => [
  { id: "home", icon: Home, label: t("shell.rail.home") },
  { id: "music", icon: Music, label: t("shell.rail.music") },
  { id: "tv", icon: Tv, label: t("shell.rail.tv") },
  { id: "climate", icon: Thermometer, label: t("shell.rail.climate") },
  {
    id: "tasks",
    icon: CheckSquare,
    label: t("shell.rail.tasks"),
    badge: taskStore.pendingCount > 0 ? taskStore.pendingCount : undefined,
  },
  { id: "apps", icon: LayoutGrid, label: t("shell.rail.apps") },
])
</script>

<template>
  <nav
    aria-label="Główna nawigacja"
    class="order-2 flex h-[72px] w-full shrink-0 items-center justify-around rounded-[28px] bg-[var(--md-surface-container)] px-2 md:order-1 md:h-full md:w-[80px] md:flex-col md:justify-between md:py-4 xl:w-[96px]"
  >
    <div class="flex flex-1 items-center justify-around gap-1 md:w-full md:flex-none md:flex-col md:gap-2">
      <button
        v-for="item in navItems"
        :key="item.id"
        type="button"
        @click="store.activeNav = item.id"
        :aria-label="item.label"
        :aria-current="store.activeNav === item.id ? 'page' : undefined"
        class="relative flex min-h-[56px] min-w-[56px] flex-col items-center justify-center gap-1 rounded-[20px] px-2 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)] md:w-[68px]"
        :class="[
          MOTION.button,
          store.activeNav === item.id
            ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
            : 'text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-high)]',
        ]"
      >
        <component :is="item.icon" class="h-7 w-7" />
        <span
          v-if="sim.railLabelsEnabled"
          class="hidden max-w-full truncate text-[14px] font-medium leading-none md:block"
        >
          {{ item.label }}
        </span>
        <span
          v-if="item.badge"
          class="absolute right-1.5 top-1 flex h-5 min-w-5 items-center justify-center rounded-full bg-[var(--md-primary)] px-1 text-[12px] font-bold text-[var(--md-on-primary)] tabular-nums"
        >
          {{ item.badge }}
        </span>
      </button>
    </div>

    <button
      type="button"
      @click="store.activeNav = 'settings'"
      :aria-label="t('shell.rail.settings')"
      :aria-current="store.activeNav === 'settings' ? 'page' : undefined"
      class="flex min-h-[56px] min-w-[56px] flex-col items-center justify-center gap-1 rounded-[20px] px-2 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)] md:w-[68px]"
      :class="[
        MOTION.button,
        store.activeNav === 'settings'
          ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
          : 'text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-high)]',
      ]"
    >
      <Settings class="h-7 w-7" />
      <span v-if="sim.railLabelsEnabled" class="hidden text-[14px] font-medium leading-none md:block">
        {{ t("shell.rail.settings") }}
      </span>
    </button>
  </nav>
</template>
