<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div
    class="flex h-full w-full flex-col justify-between rounded-[30px] bg-[var(--md-surface-lowest)] p-5 shadow-[0_2px_10px_rgba(0,0,0,0.03)]"
    :class="MOTION.colorFlow"
  >
    <div class="flex items-center justify-between">
      <span class="rounded-full bg-[var(--md-surface-container)] px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
        Sterowanie
      </span>
      <span class="text-xs font-medium text-[var(--md-on-surface-variant)]">
        Aktywne: {{ store.activeControlsCount }}
      </span>
    </div>

    <div class="my-3 grid grid-cols-3 gap-2">
      <button
        v-for="ctrl in store.quickControls"
        :key="ctrl.id"
        @click="store.toggleQuickControl(ctrl.id)"
        class="h-10 truncate rounded-full px-3 text-xs font-medium"
        :class="[
          MOTION.snappy,
          MOTION.press,
          ctrl.isOn
            ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] shadow-sm'
            : 'bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)] hover:bg-[var(--md-secondary-container)]',
        ]"
      >
        {{ ctrl.label }}
      </button>
    </div>

    <div class="flex items-center gap-1.5">
      <div
        v-for="n in 6"
        :key="n"
        class="h-1.5 flex-1 rounded-full"
        :class="[MOTION.snappy, n <= store.activeControlsCount ? 'bg-[var(--md-primary)]' : 'bg-[var(--md-surface-container)]']"
      ></div>
    </div>
  </div>
</template>
