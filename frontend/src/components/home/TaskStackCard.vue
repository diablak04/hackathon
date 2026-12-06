<script setup lang="ts">
import { computed } from "vue"
import { useTaskStore } from "@/stores/taskStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { Check, Lock, PartyPopper } from "@lucide/vue"

/** Stos kart: najblizsze zadania zalogowanej osoby (swoje + wspolne). Dotknij karty = na wierzch, ptaszek = zrobione. */
const taskStore = useTaskStore()
const home = useHomeStore()
const stack = computed(() => taskStore.myPending.slice(0, 3))

function getStackOffset(index: number): number {
  const len = stack.value.length
  if (len === 0) return 0
  return (index - (taskStore.frontTaskIndex % len) + len) % len
}
</script>

<template>
  <div class="relative h-64 lg:min-h-[240px] lg:flex-1">
    <div
      v-if="taskStore.isGuestMode || !taskStore.me"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-[var(--md-surface-container)] p-6 text-center shadow-xl"
    >
      <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]">
        <Lock class="h-5 w-5" />
      </div>
      <h3 class="mt-3 text-base font-bold text-[var(--md-on-surface)]">Zadania są prywatne</h3>
      <p class="mt-1 text-xs text-[var(--md-on-surface-variant)]">
        {{ taskStore.isGuestMode ? "W Trybie Gościa nie pokazujemy zadań domowników" : "Zaloguj się twarzą albo PIN-em" }}
      </p>
    </div>

    <div
      v-else-if="stack.length === 0"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-[var(--md-surface-container)] p-6 text-center shadow-xl"
    >
      <div class="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
        <PartyPopper class="h-5 w-5" />
      </div>
      <p class="mt-3 text-base font-bold text-[var(--md-on-surface)]">Wszystko zrobione, {{ taskStore.me.name }}!</p>
      <button class="mt-1 text-xs font-semibold text-[var(--md-primary)]" @click="home.activeNav = 'tasks'">Dodaj zadanie</button>
    </div>

    <template v-else>
      <div
        v-for="(task, idx) in stack"
        :key="task.id"
        @click="taskStore.focusTask(idx)"
        class="absolute inset-x-0 bottom-0 flex h-[76%] cursor-pointer flex-col justify-between rounded-[28px] p-5"
        :class="[MOTION.cardSpatial, MOTION.stackCard(getStackOffset(idx))]"
      >
        <div class="flex items-start justify-between gap-3">
          <button
            @click.stop="taskStore.toggleTask(task.id)"
            :aria-label="'Zrobione: ' + task.title"
            class="flex h-10 w-10 shrink-0 items-center justify-center bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-primary)] hover:text-[var(--md-on-primary)]"
            :class="[MOTION.button, MOTION.morphShape(false)]"
          >
            <Check class="h-4 w-4" />
          </button>
          <span
            class="rounded-[20px] px-3 py-1 text-xs font-bold"
            :class="taskStore.isOverdue(task) ? 'bg-rose-500/20 text-rose-300' : 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'"
          >
            {{ taskStore.dueLabel(task) }}
          </span>
        </div>

        <div>
          <p class="text-xs font-semibold text-[var(--md-on-surface-variant)]">
            {{ task.time }} · {{ task.ownerId ? task.owner : "wspólne" }}
          </p>
          <h3 class="mt-1 line-clamp-2 text-lg font-bold leading-snug text-[var(--md-on-surface)]">{{ task.title }}</h3>
        </div>
      </div>
    </template>
  </div>
</template>
