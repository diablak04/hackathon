<script setup lang="ts">
import { useTaskStore } from "@/stores/taskStore"
import { MOTION } from "@/lib/motion"
import { Check, Lock } from "@lucide/vue"

const taskStore = useTaskStore()

function getStackOffset(index: number): number {
  const len = Math.min(taskStore.visibleTasks.length, 3)
  if (len === 0) return 0
  return (index - (taskStore.frontTaskIndex % len) + len) % len
}
</script>

<template>
  <div class="relative h-64 lg:flex-1 lg:min-h-[240px]">
    <div
      v-if="taskStore.isGuestMode"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-[var(--md-surface-container)] p-6 text-center shadow-xl"
    >
      <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]">
        <Lock class="h-5 w-5" />
      </div>
      <h3 class="mt-3 text-base font-bold text-[var(--md-on-surface)]">TODO tutaj trzeba dodać listę</h3>
      <p class="mt-1 text-xs text-[var(--md-on-surface-variant)]">
        tutaj taski które są na dzisiejszy dzień do zrobienia dla użytkownika
      </p>
    </div>

    <div
      v-else-if="taskStore.visibleTasks.length === 0"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-[var(--md-surface-container)] p-6 text-center shadow-xl"
    >
      <p class="text-base font-bold text-[var(--md-on-surface)]">Wszystko zrobione!</p>
      <p class="mt-1 text-xs text-[var(--md-on-surface-variant)]">Brak zadań na dziś</p>
    </div>

    <template v-else>
      <div
        v-for="(task, idx) in taskStore.visibleTasks.slice(0, 3)"
        :key="task.id"
        @click="taskStore.focusTask(idx)"
        class="absolute inset-x-0 bottom-0 flex h-[76%] cursor-pointer flex-col justify-between rounded-[28px] p-5"
        :class="[MOTION.cardSpatial, MOTION.stackCard(getStackOffset(idx))]"
      >
        <div class="flex items-start justify-between gap-3">
          <button
            @click.stop="taskStore.toggleTask(task.id)"
            class="flex h-10 w-8 shrink-0 items-center justify-center"
            :class="[
              MOTION.button,
              MOTION.morphShape(task.done),
              task.done
                ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'
                : 'bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)]',
            ]"
          >
            <Check class="h-4 w-4" />
          </button>
          <span class="rounded-[20px] bg-[var(--md-primary-container)] px-3 py-1 text-xs font-bold text-[var(--md-on-primary-container)]">
            {{ task.owner }}
          </span>
        </div>

        <div>
          <p class="text-xs font-semibold text-[var(--md-on-surface-variant)]">{{ task.time }}</p>
          <h3
            class="mt-1 text-lg font-bold leading-snug text-[var(--md-on-surface)]"
            :class="task.done ? 'line-through opacity-50' : ''"
          >
            {{ task.title }}
          </h3>
        </div>
      </div>
    </template>
  </div>
</template>
