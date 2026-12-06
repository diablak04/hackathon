<script setup lang="ts">
import { computed } from "vue"
import { useTaskStore } from "@/stores/taskStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { Check, ChevronRight } from "@lucide/vue"

/** "Na dziś" (w miejscu dawnych scen): lista kontrolna zalogowanej osoby z paskiem postepu. */
const taskStore = useTaskStore()
const home = useHomeStore()

const list = computed(() => taskStore.myToday)
const done = computed(() => list.value.filter((t) => t.done).length)
const progress = computed(() => (list.value.length ? done.value / list.value.length : 0))
</script>

<template>
  <div class="relative flex h-60 flex-col overflow-hidden rounded-[30px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/25">
    <div class="flex items-center justify-between">
      <span class="rounded-[20px] bg-[var(--md-surface-high)] px-3.5 py-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
        Na dziś
      </span>
      <button
        type="button"
        class="flex items-center gap-0.5 text-xs font-bold text-[var(--md-primary)]"
        :class="MOTION.button"
        @click="home.activeNav = 'tasks'"
      >
        {{ list.length ? `${done}/${list.length}` : "Zadania" }}
        <ChevronRight class="h-4 w-4" />
      </button>
    </div>

    <!-- pasek postepu (ksztalt pigulki, rosnie z kazdym zrobionym) -->
    <div class="mt-3 h-2 w-full overflow-hidden rounded-full bg-[var(--md-surface-high)]">
      <div class="h-full rounded-full bg-[var(--md-primary)] transition-[width] duration-500 ease-[cubic-bezier(0.2,0,0,1)]" :style="{ width: progress * 100 + '%' }"></div>
    </div>

    <p v-if="!taskStore.me || taskStore.isGuestMode" class="m-auto text-sm text-[var(--md-on-surface-variant)]">Zaloguj się, aby zobaczyć swój dzień</p>
    <p v-else-if="!list.length" class="m-auto text-sm text-[var(--md-on-surface-variant)]">Nic na dziś – wolne!</p>

    <TransitionGroup
      v-else
      tag="ul"
      class="mt-3 flex min-h-0 flex-1 flex-col gap-1.5 overflow-y-auto pr-1"
      move-class="transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
      enter-active-class="transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
      enter-from-class="opacity-0 translate-y-2"
      leave-active-class="transition-opacity duration-150 absolute"
      leave-to-class="opacity-0"
    >
      <li v-for="t in list" :key="t.id">
        <button
          type="button"
          class="flex w-full items-center gap-3 rounded-[18px] px-2 py-1.5 text-left hover:bg-[var(--md-surface-high)]"
          :class="MOTION.button"
          @click="taskStore.toggleTask(t.id)"
        >
          <span
            class="flex h-7 w-7 shrink-0 items-center justify-center transition-[border-radius,background-color] duration-300"
            :class="t.done ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[9px] bg-[var(--md-surface-high)] text-transparent'"
          >
            <Check class="h-4 w-4" />
          </span>
          <span class="min-w-0 flex-1">
            <span class="block truncate text-sm font-semibold text-[var(--md-on-surface)]" :class="t.done ? 'line-through opacity-50' : ''">{{ t.title }}</span>
            <span class="block truncate text-[11px] text-[var(--md-on-surface-variant)]" :class="taskStore.isOverdue(t) ? 'text-rose-300' : ''">
              {{ taskStore.isOverdue(t) ? "Zaległe · " : "" }}{{ t.time }}
            </span>
          </span>
        </button>
      </li>
    </TransitionGroup>
  </div>
</template>
