<script setup lang="ts">
import { useAppStore } from "@/stores/appStore"
import { useHomeStore } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { useClock } from "@/composables/useClock"
import { MOTION } from "@/lib/motion"
import { BatteryCharging, CloudSun, Droplets, CheckSquare } from "@lucide/vue"

const appStore = useAppStore()
const store = useHomeStore()
const taskStore = useTaskStore()
const { formattedTime, formattedDate } = useClock()

function wakeFromAmbient() {
  store.openLockScreen()
}
</script>

<template>
  <main
    @click="wakeFromAmbient"
    class="flex h-full w-full cursor-pointer flex-col items-center justify-center bg-black text-center select-none"
    :class="MOTION.cardPress"
  >
    <p class="text-xl font-medium capitalize text-zinc-500">{{ formattedDate }}</p>
    <h1 class="mt-2 text-[6rem] font-black leading-none tracking-tighter text-white tabular-nums sm:text-[8rem] lg:text-[9.5rem]">
      {{ formattedTime }}
    </h1>
    <p class="mt-8 text-sm font-medium text-zinc-600">
      Dotknij ekran, aby odblokować
    </p>
  </main>
</template>
