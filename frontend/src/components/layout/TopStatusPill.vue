<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MATERIAL_SEEDS } from "@/lib/materialYou"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div
    class="flex h-16 items-center justify-between rounded-full bg-[var(--md-surface-lowest)] px-5 shadow-sm"
    :class="MOTION.colorFlow"
  >
    <div class="flex items-center gap-1.5">
      <button
        v-for="seed in MATERIAL_SEEDS"
        :key="seed.id"
        @click="store.setThemeSeed(seed.hex)"
        :title="seed.label"
        class="h-5 w-5 rounded-full ring-2 ring-offset-2"
        :class="[
          MOTION.snappy,
          MOTION.press,
          store.activeSeedHex === seed.hex ? 'ring-[var(--md-primary)] scale-110' : 'ring-transparent opacity-60 hover:opacity-100',
        ]"
        :style="{ backgroundColor: seed.hex }"
      ></button>
    </div>

    <span class="rounded-full bg-[var(--md-secondary-container)] px-3.5 py-1 text-xs font-semibold text-[var(--md-on-secondary-container)]">
      {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
    </span>
  </div>
</template>
