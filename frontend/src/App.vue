<script setup lang="ts">
import { RouterView } from "vue-router"
import LockScreen from "@/components/faceid/LockScreen.vue"
import DenialDialog from "@/components/faceid/DenialDialog.vue"
</script>

<template>
  <div class="min-h-screen bg-background text-foreground select-none antialiased">
    <RouterView />
    <LockScreen />
    <DenialDialog />
  </div>
</template>
