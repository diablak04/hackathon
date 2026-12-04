<script setup lang="ts">
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"

const store = useHomeStore()

function getFanSlot(index: number): number {
  const len = store.fanScenes.length
  return (index - store.activeFanIndex + len) % len
}
</script>

<template>
  <div
    @click="store.cycleFanScene"
    class="relative flex h-60 cursor-pointer flex-col justify-between overflow-hidden rounded-[30px] bg-white p-5 shadow-[0_2px_10px_rgba(0,0,0,0.035)]"
    :class="MOTION.press"
  >
    <div class="flex items-center justify-between">
      <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
        Sceny
      </span>
      <span class="h-7 w-7 rounded-full ring-1 ring-zinc-200"></span>
    </div>

    <div class="relative mt-4 h-36 w-full">
      <div
        v-for="(scene, idx) in store.fanScenes"
        :key="scene.id"
        class="absolute bottom-0 right-0 flex h-32 w-48 origin-bottom-left flex-col justify-between rounded-2xl p-4 ring-1 ring-black/5"
        :class="[MOTION.spring, MOTION.fanCard(getFanSlot(idx)), scene.tone]"
      >
        <span class="text-xs opacity-70">Atmosfera</span>
        <div>
          <p class="text-base font-semibold leading-tight">{{ scene.title }}</p>
          <p class="mt-0.5 text-xs opacity-75">{{ scene.subtitle }}</p>
        </div>
      </div>
    </div>
  </div>
</template>
