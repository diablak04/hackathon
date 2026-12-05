<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div
    class="flex h-12 shrink-0 items-center justify-between rounded-[20px] bg-[var(--md-surface-container)] px-4 shadow-md"
    :class="MOTION.colorFlow"
  >
    <span class="text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
      HomeDock
    </span>
    <span class="rounded-[14px] bg-[var(--md-primary-container)] px-3 py-1 text-xs font-bold text-[var(--md-on-primary-container)]">
      {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
    </span>
  </div>
</template>
