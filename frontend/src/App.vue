<script setup lang="ts">
import { RouterView } from "vue-router"
import LockScreen from "@/components/faceid/LockScreen.vue"
import DenialDialog from "@/components/faceid/DenialDialog.vue"
import AssistantPanel from "@/components/assistant/AssistantPanel.vue"
import { useDevicesStore } from "@/stores/devicesStore"

useDevicesStore().connect()
</script>

<template>
  <div class="min-h-screen bg-background text-foreground select-none antialiased">
    <RouterView />
    <AssistantPanel />
    <LockScreen />
    <DenialDialog />
  </div>
</template>
