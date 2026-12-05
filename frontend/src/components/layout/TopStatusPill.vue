<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div
    class="flex h-14 items-center justify-between rounded-[24px] bg-[var(--md-surface-container)] px-5 shadow-lg shadow-black/20"
    :class="MOTION.colorFlow"
  >
    <span class="text-sm font-bold text-[var(--md-on-surface)]">
      Summary dnia
    </span>
    <span class="rounded-[16px] bg-[var(--md-primary-container)] px-3.5 py-1 text-xs font-bold text-[var(--md-on-primary-container)]">
      {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
    </span>
  </div>
</template>
