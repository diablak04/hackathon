<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()
</script>

<template>
  <div class="flex h-full w-full flex-col justify-between rounded-[30px] bg-white p-5 shadow-[0_2px_10px_rgba(0,0,0,0.035)]">
    <div class="flex items-center justify-between">
      <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
        Sterowanie
      </span>
      <span class="text-xs font-medium text-zinc-400">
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
            ? 'bg-zinc-900 text-white shadow-sm'
            : 'bg-zinc-100 text-zinc-500 hover:bg-zinc-200/70',
        ]"
      >
        {{ ctrl.label }}
      </button>
    </div>

    <div class="flex items-center gap-1.5">
      <div
        v-for="n in 6"
        :key="n"
        class="h-1 flex-1 rounded-full"
        :class="[MOTION.snappy, n <= store.activeControlsCount ? 'bg-zinc-900' : 'bg-zinc-200']"
      ></div>
    </div>
  </div>
</template>
