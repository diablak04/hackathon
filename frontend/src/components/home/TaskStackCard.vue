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
  <div class="relative h-64 pt-12 lg:flex-1 lg:min-h-[240px]">
    <!-- Tryb Goscia: prywatne zadania ukryte -->
    <div
      v-if="taskStore.isGuestMode"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-white p-6 text-center shadow-[0_8px_24px_rgba(0,0,0,0.06)]"
    >
      <div class="flex h-12 w-12 items-center justify-center rounded-full bg-zinc-100 text-zinc-700">
        <Lock class="h-5 w-5" />
      </div>
      <h3 class="mt-3 text-base font-semibold text-zinc-900">Tryb Gościa aktywny</h3>
      <p class="mt-1 text-xs text-zinc-400">
        Zadania domowników są ukryte dla zachowania prywatności
      </p>
    </div>

    <!-- Pusta lista -->
    <div
      v-else-if="taskStore.visibleTasks.length === 0"
      class="flex h-full flex-col items-center justify-center rounded-[28px] bg-white p-6 text-center shadow-[0_8px_24px_rgba(0,0,0,0.06)]"
    >
      <p class="text-base font-semibold text-zinc-800">Wszystko zrobione!</p>
      <p class="mt-1 text-xs text-zinc-400">Brak zadań na dziś</p>
    </div>

    <!-- Stos maksymalnie 3 kart -->
    <template v-else>
      <div
        v-for="(task, idx) in taskStore.visibleTasks.slice(0, 3)"
        :key="task.id"
        @click="taskStore.focusTask(idx)"
        class="absolute inset-x-0 bottom-0 flex h-[76%] cursor-pointer flex-col justify-between rounded-[28px] p-5"
        :class="[MOTION.spring, MOTION.stackCard(getStackOffset(idx))]"
      >
        <div class="flex items-start justify-between gap-3">
          <button
            @click.stop="taskStore.toggleTask(task.id)"
            class="flex h-10 w-7 shrink-0 items-center justify-center rounded-full ring-1 ring-zinc-300/70"
            :class="[
              MOTION.snappy,
              MOTION.press,
              task.done ? 'bg-zinc-900 text-white' : 'bg-white/80 text-zinc-400 hover:bg-zinc-200',
            ]"
          >
            <Check class="h-4 w-4" />
          </button>
          <span class="rounded-full bg-zinc-100/90 px-3 py-1 text-xs font-medium text-zinc-500">
            {{ task.owner }}
          </span>
        </div>

        <div>
          <p class="text-xs font-medium text-zinc-400">{{ task.time }}</p>
          <h3
            class="mt-1 text-lg font-semibold leading-snug text-zinc-900"
            :class="task.done ? 'line-through text-zinc-400' : ''"
          >
            {{ task.title }}
          </h3>
        </div>
      </div>
    </template>
  </div>
</template>
