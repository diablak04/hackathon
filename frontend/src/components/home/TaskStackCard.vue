<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import { Check } from "@lucide/vue"

const store = useHomeStore()

function getStackOffset(index: number): number {
  const len = store.dailyTasks.length
  return (index - store.frontTaskIndex + len) % len
}
</script>

<template>
  <div class="relative h-64 pt-12 lg:flex-1 lg:min-h-[240px]">
    <div
      v-for="(task, idx) in store.dailyTasks"
      :key="task.id"
      @click="store.focusTask(idx)"
      class="absolute inset-x-0 bottom-0 flex h-[76%] cursor-pointer flex-col justify-between rounded-[28px] p-5"
      :class="[MOTION.spring, MOTION.stackCard(getStackOffset(idx))]"
    >
      <div class="flex items-start justify-between gap-3">
        <button
          @click.stop="store.toggleTaskDone(task.id)"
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
  </div>
</template>
