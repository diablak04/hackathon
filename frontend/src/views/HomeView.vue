<script setup lang="ts">
import { onMounted } from "vue"
import { useHomeStore } from "@/stores/homeStore"
import { useTaskStore } from "@/stores/taskStore"
import { MOTION } from "@/lib/motion"
import AppSidebar from "@/components/layout/AppSidebar.vue"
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

onMounted(() => {
  store.refreshSystemState()
  taskStore.connectWebSocket()
  taskStore.fetchTasks()
})
</script>

<template>
  <div
    class="h-screen w-screen bg-[var(--md-surface)] p-3 lg:p-4 text-[var(--md-on-surface)] overflow-hidden"
    :class="MOTION.colorFlow"
  >
    <Transition
      mode="out-in"
      :enter-active-class="MOTION.viewSwap.enterActive"
      :enter-from-class="MOTION.viewSwap.enterFrom"
      :enter-to-class="MOTION.viewSwap.enterTo"
      :leave-active-class="MOTION.viewSwap.leaveActive"
      :leave-from-class="MOTION.viewSwap.leaveFrom"
      :leave-to-class="MOTION.viewSwap.leaveTo"
    >
      <!-- Wstepne ustawienia TYLKO przy pierwszym uruchomieniu -->
      <SetupWizard v-if="!store.systemState.onboardingDone" key="setup" />

      <AmbientView v-else-if="store.isAmbient" key="ambient" />

      <main
        v-else
        key="workspace"
        class="mx-auto flex h-full max-w-[1440px] flex-row gap-3 lg:gap-4 min-h-0 min-w-0 overflow-hidden"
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

          <div v-else-if="store.activeNav === 'settings'" key="settings" class="flex flex-1 min-h-0 min-w-0 overflow-hidden">
            <SettingsView />
          </div>

          <div v-else key="home" class="flex flex-1 flex-row gap-3 lg:gap-4 min-h-0 min-w-0 overflow-hidden">
            <section class="relative flex min-h-[500px] flex-1 flex-col gap-4 min-h-0 min-w-0">
              <HeroCanvas />
              <QuickControlsCard class="lg:absolute lg:bottom-0 lg:right-0 lg:z-20 lg:h-[calc(40%-16px)] lg:w-[calc(55%-16px)]" />
            </section>

            <aside class="flex shrink-0 flex-col gap-3 w-80 xl:w-[340px] min-h-0 overflow-hidden">
              <TopStatusPill />
              <TaskStackCard />
              <SceneFanCard />
            </aside>
          </div>
        </Transition>
      </main>
    </Transition>
  </div>
</template>
