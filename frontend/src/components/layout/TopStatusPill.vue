<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"

const store = useHomeStore()
</script>

<template>
  <div class="flex h-16 items-center justify-between rounded-full bg-white px-6 shadow-[0_2px_10px_rgba(0,0,0,0.04)]">
    <span class="text-sm font-semibold text-zinc-800">Summary dnia</span>
    <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-medium text-zinc-600">
      {{ store.weather.indoorTemp }}°C · {{ store.weather.humidity }}%
    </span>
  </div>
</template>
