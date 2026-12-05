<script setup lang="ts">
import { ref, computed } from "vue"
import { useTaskStore } from "@/stores/taskStore"
import { useHomeStore } from "@/stores/homeStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import { Check, Plus, Trash2, Lock, Clock, Users, WifiOff, RefreshCw } from "@lucide/vue"

const taskStore = useTaskStore()
const homeStore = useHomeStore()

const newTitle = ref("")
const newOwner = ref(homeStore.taskOwners[0] ?? "Wszyscy")
const newTime = ref("Dziś")
const filterOwner = ref("Wszystkie")

const owners = computed(() => homeStore.taskOwners)
const timeOptions = ["Rano", "Popołudnie", "Do 18:00", "Wieczór"]

const displayedTasks = computed(() => {
  if (filterOwner.value === "Wszystkie") return taskStore.visibleTasks
  return taskStore.visibleTasks.filter((t) => t.owner === filterOwner.value)
})

async function handleCreate() {
  if (!newTitle.value.trim()) return
  const title = newTitle.value
  newTitle.value = ""
  await taskStore.addTask(title, newOwner.value, newTime.value)
}
</script>

<template>
  <div class="flex flex-1 flex-row gap-3 lg:gap-4 h-full min-h-0 min-w-0 overflow-hidden w-full">
    <section class="flex flex-1 flex-col gap-4 min-h-0 min-w-0">
      <div class="rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 lg:p-7" :class="MOTION.colorFlow">
        <div class="flex items-center justify-between">
          <div>
            <p class="text-xs font-bold uppercase tracking-wider text-[var(--md-primary)]">
              Wspólna lista domowników
            </p>
            <h2 class="mt-1 text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">
              Taski na dziś
            </h2>
          </div>
          <span
            class="rounded-[20px] px-3.5 py-1 text-xs font-bold"
            :class="taskStore.backendOnline ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'bg-amber-500/20 text-amber-300'"
          >
            {{ taskStore.backendOnline ? "Synchronizacja Live" : "Brak serwera" }}
          </span>
        </div>

        <form @submit.prevent="handleCreate" class="mt-5 flex flex-col gap-3">
          <div class="flex gap-3">
            <input
              v-model="newTitle"
              type="text"
              placeholder="Wpisz nowe zadanie (np. Kupić chleb)..."
              class="h-14 flex-1 rounded-[20px] bg-[var(--md-surface-high)] px-6 text-base text-[var(--md-on-surface)] placeholder:text-[var(--md-on-surface-variant)] focus:outline-none focus:ring-2 focus:ring-[var(--md-primary)]"
            />
            <button
              type="submit"
              class="flex h-14 items-center gap-2 rounded-[28px] bg-[var(--md-primary)] px-7 text-base font-bold text-[var(--md-on-primary)] shadow-md"
              :class="MOTION.button"
            >
              <Plus class="h-5 w-5" />
              Dodaj
            </button>
          </div>

          <div class="flex flex-wrap items-center gap-4 pt-1">
            <div class="flex items-center gap-1.5">
              <Users class="mr-1 h-4 w-4 text-[var(--md-on-surface-variant)]" />
              <button
                v-for="o in owners"
                :key="o"
                type="button"
                @click="newOwner = o"
                class="px-3.5 py-1.5 text-xs font-bold"
                :class="[MOTION.button, MOTION.morphShape(newOwner === o), newOwner === o ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              >
                {{ o }}
              </button>
            </div>

            <div class="flex items-center gap-1.5">
              <Clock class="mr-1 h-4 w-4 text-[var(--md-on-surface-variant)]" />
              <button
                v-for="tm in timeOptions"
                :key="tm"
                type="button"
                @click="newTime = tm"
                class="px-3.5 py-1.5 text-xs font-bold"
                :class="[MOTION.button, MOTION.morphShape(newTime === tm), newTime === tm ? 'bg-[var(--md-tertiary-container)] text-[var(--md-on-tertiary-container)]' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              >
                {{ tm }}
              </button>
            </div>
          </div>
        </form>
      </div>

      <div class="flex flex-1 flex-col overflow-hidden rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20 lg:p-7 min-h-0" :class="MOTION.colorFlow">
        <div
          v-if="taskStore.isGuestMode"
          class="flex flex-1 flex-col items-center justify-center text-center"
        >
          <div class="flex h-16 w-16 items-center justify-center rounded-2xl bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]">
            <Lock class="h-7 w-7" />
          </div>
          <h3 class="mt-4 text-xl font-bold text-[var(--md-on-surface)]">Tryb Gościa aktywny</h3>
          <p class="mt-1 text-sm text-[var(--md-on-surface-variant)]">
            Przełącz profil w prawym górnym pasku lub w ustawieniach, aby zobaczyć zadania
          </p>
        </div>

        <div
          v-else-if="taskStore.error && taskStore.visibleTasks.length === 0"
          class="flex flex-1 flex-col items-center justify-center text-center gap-3"
        >
          <div class="flex h-14 w-14 items-center justify-center rounded-2xl bg-[var(--md-surface-high)] text-amber-300">
            <WifiOff class="h-6 w-6" />
          </div>
          <p class="text-base font-bold text-[var(--md-on-surface)]">{{ taskStore.error }}</p>
          <button
            type="button"
            @click="taskStore.fetchTasks()"
            class="flex items-center gap-2 rounded-[20px] bg-[var(--md-primary)] px-5 py-2.5 text-xs font-bold text-[var(--md-on-primary)]"
            :class="MOTION.button"
          >
            <RefreshCw class="h-4 w-4" />
            Ponów połączenie
          </button>
        </div>

        <template v-else>
          <div class="flex flex-wrap items-center justify-between gap-2 pb-4">
            <div class="flex flex-wrap gap-1.5">
              <button
                v-for="f in ['Wszystkie', ...owners]"
                :key="f"
                @click="filterOwner = f"
                class="px-4 py-1.5 text-xs font-bold"
                :class="[MOTION.button, MOTION.morphShape(filterOwner === f), filterOwner === f ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              >
                {{ f }}
              </button>
            </div>

            <button
              v-if="taskStore.completedCount > 0"
              @click="taskStore.clearCompleted()"
              class="rounded-[20px] bg-[var(--md-tertiary-container)] px-4 py-1.5 text-xs font-bold text-[var(--md-on-tertiary-container)]"
              :class="MOTION.button"
            >
              Usuń ukończone ({{ taskStore.completedCount }})
            </button>
          </div>

          <div
            v-if="displayedTasks.length === 0"
            class="flex flex-1 flex-col items-center justify-center text-center"
          >
            <p class="text-base font-bold text-[var(--md-on-surface)]">Brak zadań</p>
            <p class="mt-1 text-xs text-[var(--md-on-surface-variant)]">
              Dodaj pierwsze zadanie powyżej lub poczekaj na synchronizację z serwerem
            </p>
          </div>

          <div v-else class="flex flex-1 flex-col gap-2.5 overflow-y-auto pr-1">
            <div
              v-for="task in displayedTasks"
              :key="task.id"
              @click="taskStore.toggleTask(task.id)"
              class="flex cursor-pointer items-center justify-between p-4"
              :class="[
                MOTION.button,
                MOTION.morphShape(task.done),
                task.done ? 'bg-[var(--md-surface-high)]/50 opacity-60' : 'bg-[var(--md-surface-high)] hover:bg-[var(--md-surface-highest)]',
              ]"
            >
              <div class="flex min-w-0 items-center gap-4">
                <div
                  class="flex h-10 w-10 shrink-0 items-center justify-center"
                  :class="[MOTION.button, MOTION.morphShape(task.done), task.done ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'bg-[var(--md-surface-container)] text-[var(--md-on-surface-variant)] ring-1 ring-[var(--md-outline-variant)]']"
                >
                  <Check class="h-5 w-5" />
                </div>
                <div class="min-w-0">
                  <p
                    class="truncate text-base font-bold text-[var(--md-on-surface)]"
                    :class="task.done ? 'line-through opacity-50' : ''"
                  >
                    {{ task.title }}
                  </p>
                  <p class="text-xs text-[var(--md-on-surface-variant)]">{{ task.owner }} · {{ task.time }}</p>
                </div>
              </div>

              <button
                @click.stop="taskStore.deleteTask(task.id)"
                title="Usuń zadanie"
                class="flex h-10 w-10 shrink-0 items-center justify-center rounded-2xl text-[var(--md-on-surface-variant)] hover:bg-[var(--md-surface-container)] hover:text-red-400"
                :class="MOTION.button"
              >
                <Trash2 class="h-4 w-4" />
              </button>
            </div>
          </div>
        </template>
      </div>
    </section>

    <aside class="flex shrink-0 flex-col gap-3 w-80 xl:w-[340px] min-h-0 overflow-hidden">
      <TopStatusPill />

      <div class="flex flex-1 flex-col justify-between rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/25" :class="MOTION.colorFlow">
        <div>
          <span class="rounded-[20px] bg-[var(--md-surface-high)] px-3.5 py-1 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">
            Postęp dnia
          </span>
          <div class="mt-6 flex items-baseline gap-2">
            <span class="text-7xl font-black tracking-tighter text-[var(--md-primary)]">
              {{ taskStore.completedCount }}
            </span>
            <span class="text-2xl font-bold text-[var(--md-on-surface-variant)]">
              / {{ taskStore.visibleTasks.length }}
            </span>
          </div>
          <p class="mt-2 text-sm text-[var(--md-on-surface-variant)]">
            {{ taskStore.pendingCount === 0 ? "Wszystkie zadania na dziś gotowe!" : "Pozostało do zrobienia: " + taskStore.pendingCount }}
          </p>
        </div>

        <div class="rounded-[22px] bg-[var(--md-secondary-container)] p-4 text-xs font-medium leading-relaxed text-[var(--md-on-secondary-container)]">
          Możesz też dodawać i odhaczać zadania głosem przez kapsułę AI na ekranie głównym.
        </div>
      </div>
    </aside>
  </div>
</template>
