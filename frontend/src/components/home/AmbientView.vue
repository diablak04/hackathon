<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { useClock } from "@/composables/useClock"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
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
