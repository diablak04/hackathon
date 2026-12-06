<script setup lang="ts">
import { onMounted } from "vue"
import { useFaceIdStore } from "@/stores/faceIdStore"

/**
 * Face ID w tle calej aplikacji: start kamery i rozpoznawania + powitanie "Hej, Wiktor!".
 * Sam ekran blokady (kamera w ksztalcie Expressive + PIN) to LockScreenView w HomeView.
 */
const face = useFaceIdStore()
onMounted(() => void face.start())
</script>

<template>
  <!-- "Hej, Wiktor!" gdy podejdzie ktos inny z domownikow (przy odblokowaniu wita ekran blokady) -->
  <Transition
    enter-active-class="transition duration-300 ease-out"
    enter-from-class="-translate-y-4 opacity-0"
    leave-active-class="transition duration-300 ease-in"
    leave-to-class="-translate-y-4 opacity-0"
  >
    <div
      v-if="face.greeting && !face.locked"
      class="fixed left-1/2 top-6 z-[90] -translate-x-1/2 rounded-[24px] bg-[var(--md-primary-container)] px-8 py-4 text-2xl font-bold text-[var(--md-on-primary-container)] shadow-xl"
    >
      {{ face.greeting }}
    </div>
  </Transition>
</template>
