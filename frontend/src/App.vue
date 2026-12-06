<script setup lang="ts">
import { RouterView } from "vue-router"
import LockScreen from "@/components/faceid/LockScreen.vue"
import DenialDialog from "@/components/faceid/DenialDialog.vue"
import AssistantPanel from "@/components/assistant/AssistantPanel.vue"
import { watch } from "vue"
import { useDevicesStore } from "@/stores/devicesStore"
import { useMusicStore } from "@/stores/musicStore"
import { useTvStore } from "@/stores/tvStore"
import { useTaskStore } from "@/stores/taskStore"
import { useHomeStore } from "@/stores/homeStore"

// Stan domu, radia, TV i zadan od startu (nie tylko w otwartej zakladce) - polecenia AI dzialaja na kazdym ekranie.
useDevicesStore().connect()
useMusicStore().connectWebSocket()
useTaskStore().connectWebSocket()
const tv = useTvStore()
tv.connectWebSocket()

// Telewizja wlaczona glosem gra w zakladce TV - pokazujemy ja.
const home = useHomeStore()
watch(() => tv.isPlaying, (playing, was) => {
  if (playing && !was) {
    home.isAmbient = false
    home.activeNav = "tv"
  }
})
</script>

<template>
  <div class="min-h-screen bg-background text-foreground select-none antialiased">
    <RouterView />
    <AssistantPanel />
    <LockScreen />
    <DenialDialog />
  </div>
</template>
