<script setup lang="ts">
import { onMounted } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { useSimulatorStore } from "@/store/simulatorStore"
import { MOTION } from "@/lib/motion"
import AppRail from "@/features/shell/AppRail.vue"
import TopBar from "@/features/shell/TopBar.vue"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import AmbientView from "@/components/home/AmbientView.vue"
import HeroCanvas from "@/components/home/HeroCanvas.vue"
import QuickControlsCard from "@/components/home/QuickControlsCard.vue"
import TaskStackCard from "@/components/home/TaskStackCard.vue"
import SceneFanCard from "@/components/home/SceneFanCard.vue"
import MusicView from "@/components/music/MusicView.vue"
import TvView from "@/components/tv/TvView.vue"
import TasksView from "@/components/tasks/TasksView.vue"
import SetupWizard from "@/components/setup/SetupWizard.vue"
import SettingsView from "@/components/settings/SettingsView.vue"

const store = useHomeStore()
const taskStore = useTaskStore()
useSimulatorStore()

onMounted(() => {
  store.refreshSystemState()
  taskStore.connectWebSocket()
  taskStore.fetchTasks()
})
</script>

<template>
  <div class="h-[100dvh] w-screen overflow-hidden bg-[var(--md-surface)] text-[var(--md-on-surface)]">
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
      <AmbientView v-else-if="store.isAmbient" key="ambient" />

      <!-- Nowa powloka 100dvh z rownym marginesem i pelnym wypelnieniem ekranu -->
      <div
        v-else
        key="workspace"
        class="flex h-full w-full flex-col gap-4 p-4 md:flex-row md:p-6 min-h-0 min-w-0"
      >
        <AppRail />

        <div class="order-1 flex flex-1 flex-col gap-4 md:order-2 min-h-0 min-w-0">
          <TopBar />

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

            <div v-else-if="store.activeNav === 'settings'" key="settings" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
              <SettingsView />
            </div>

            <div v-else key="home" class="flex flex-1 flex-row gap-4 min-h-0 min-w-0 overflow-hidden">
              <section class="relative flex flex-1 flex-col gap-4 min-h-0 min-w-0">
                <HeroCanvas />
                <QuickControlsCard class="lg:absolute lg:bottom-0 lg:right-0 lg:z-20 lg:h-[calc(40%-16px)] lg:w-[calc(55%-16px)]" />
              </section>

              <aside class="flex shrink-0 flex-col gap-4 w-80 xl:w-[340px] min-h-0 overflow-hidden">
                <TopStatusPill />
                <TaskStackCard />
                <SceneFanCard />
              </aside>
            </div>
          </Transition>
        </div>
      </div>
    </Transition>
  </div>
</template>
