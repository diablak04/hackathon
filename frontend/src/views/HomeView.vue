<script setup lang="ts">
import { computed, onMounted, watch } from "vue"
import { useIdle } from "@vueuse/core"
import { useHomeStore } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { useTvStore } from "@/stores/tvStore"
import { useAssistantStore } from "@/stores/assistantStore"
import { hubSocket } from "@/services/hubSocket"
import { MOTION } from "@/lib/motion"
import AppSidebar from "@/components/layout/AppSidebar.vue"
import AmbientView from "@/components/home/AmbientView.vue"
import LockScreenView from "@/components/lock/LockScreenView.vue"
import HeroCanvas from "@/components/home/HeroCanvas.vue"
import QuickControlsCard from "@/components/home/QuickControlsCard.vue"
import TaskStackCard from "@/components/home/TaskStackCard.vue"
import TodayTasksCard from "@/components/home/TodayTasksCard.vue"
import MusicView from "@/components/music/MusicView.vue"
import TvView from "@/components/tv/TvView.vue"
import TasksView from "@/components/tasks/TasksView.vue"
import SetupWizard from "@/components/setup/SetupWizard.vue"
import SettingsView from "@/components/settings/SettingsView.vue"
import AppsView from "@/components/apps/AppsView.vue"

const store = useHomeStore()
const taskStore = useTaskStore()
const face = useFaceIdStore()

// Wygaszacz po minucie bez dotyku - ale nie z kofeina, nie przy telewizji i nie w trakcie rozmowy z asystentem.
const { idle, reset: resetIdle } = useIdle(60_000, {
  events: ["pointerdown", "pointermove", "mousedown", "touchstart", "keydown", "wheel"],
})
const tv = useTvStore()
const ai = useAssistantStore()
const keepOn = computed(() => store.caffeineEnabled || tv.isPlaying || ai.recording || ai.busy)

watch([idle, keepOn], ([isIdle, keep]) => {
  if (keep) return resetIdle() // licznik od nowa, gdy kofeina / TV / asystent sie konczy
  if (isIdle && store.systemState.onboardingDone && store.screenMode !== "screensaver") {
    store.enterScreensaver()
  }
})

onMounted(() => {
  store.refreshSystemState()
  hubSocket.connect()
  taskStore.fetchTasks()
})
</script>

<template>
  <div :class="store.screenMode === 'screensaver' ? 'bg-black p-0' : 'bg-[var(--md-surface)] p-4'"
    class="h-screen w-screen overflow-hidden text-[var(--md-on-surface)] transition-colors duration-300">
    <Transition
      mode="out-in"
      :enter-active-class="MOTION.viewSwap.enterActive"
      :enter-from-class="MOTION.viewSwap.enterFrom"
      :enter-to-class="MOTION.viewSwap.enterTo"
      :leave-active-class="MOTION.viewSwap.leaveActive"
      :leave-from-class="MOTION.viewSwap.leaveFrom"
      :leave-to-class="MOTION.viewSwap.leaveTo"
    >
      <SetupWizard v-if="!store.systemState.onboardingDone" key="setup" />
      <AmbientView v-else-if="store.screenMode === 'screensaver'" key="ambient" />
      <!-- blokada: po dotknieciu wygaszacza albo gdy nikt nie jest zalogowany (Face ID / PIN) -->
      <LockScreenView v-else-if="store.screenMode === 'locked' || face.locked" key="lock" />

      <main
        v-else
        key="workspace"
        class="flex h-full w-full flex-row gap-4 min-h-0 min-w-0 overflow-hidden"
      >
        <AppSidebar />

        <Transition
          mode="out-in"
          :enter-active-class="MOTION.viewSwap.enterActive"
          :enter-from-class="MOTION.viewSwap.enterFrom"
          :enter-to-class="MOTION.viewSwap.enterTo"
          :leave-active-class="MOTION.viewSwap.leaveActive"
          :leave-from-class="MOTION.viewSwap.leaveFrom"
          :leave-to-class="MOTION.viewSwap.leaveTo"
        >
          <div v-if="store.activeNav === 'music'" key="music" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <MusicView />
          </div>

          <div v-else-if="store.activeNav === 'tv'" key="tv" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <TvView />
          </div>

          <div v-else-if="store.activeNav === 'tasks'" key="tasks" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <TasksView />
          </div>

          <div v-else-if="store.activeNav === 'apps'" key="apps" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <AppsView />
          </div>

          <div v-else-if="store.activeNav === 'settings'" key="settings" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <SettingsView />
          </div>

          <div v-else key="home" class="flex flex-1 flex-row gap-4 min-h-0 min-w-0 overflow-hidden">
            <section class="relative flex flex-1 flex-col gap-4 min-h-0 min-w-0">
              <HeroCanvas />
              <QuickControlsCard class="lg:absolute lg:bottom-0 lg:right-0 lg:z-20 lg:h-[calc(40%-16px)] lg:w-[calc(55%-16px)]" />
            </section>

            <aside class="flex shrink-0 flex-col gap-4 w-80 xl:w-[340px] min-h-0 overflow-hidden">
              <TaskStackCard />
              <TodayTasksCard />
            </aside>
          </div>
        </Transition>
      </main>
    </Transition>
  </div>
</template>
