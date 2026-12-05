<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MATERIAL_SEEDS } from "@/lib/materialYou"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div
    class="flex h-16 items-center justify-between rounded-[28px] bg-[var(--md-surface-container)] px-5 shadow-lg shadow-black/20"
    :class="MOTION.colorFlow"
  >
    <div class="flex items-center gap-2">
      <button
        v-for="seed in MATERIAL_SEEDS"
        :key="seed.id"
        @click="store.setThemeSeed(seed.hex)"
        :title="seed.label"
        class="h-6 w-6 ring-2 ring-offset-2 ring-offset-[var(--md-surface-container)]"
        :class="[
          MOTION.snappy,
          MOTION.press,
          MOTION.morphShape(store.activeSeedHex === seed.hex),
          store.activeSeedHex === seed.hex ? 'ring-[var(--md-primary)] scale-110' : 'ring-transparent opacity-65 hover:opacity-100',
        ]"
        :style="{ backgroundColor: seed.hex }"
      ></button>
    </div>

    <span class="rounded-full bg-[var(--md-primary-container)] px-3.5 py-1.5 text-xs font-bold text-[var(--md-on-primary-container)]">
      {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
    </span>
  </div>
</template>
