<script setup lang="ts">
import { ref, computed, onMounted } from "vue"
import { useTaskStore } from "@/stores/taskStore"
import { MOTION } from "@/lib/motion"
import TopStatusPill from "@/components/layout/TopStatusPill.vue"
import { Check, Plus, Trash2, Lock, Clock, Users } from "@lucide/vue"

const taskStore = useTaskStore()

const newTitle = ref("")
const newOwner = ref("Wszyscy")
const newTime = ref("Dziś")
const filterOwner = ref("Wszystkie")

const owners = ["Wszyscy", "Michał", "Ania"]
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

onMounted(() => {
  taskStore.connectWebSocket()
  taskStore.fetchTasks()
})
</script>

<template>
  <div class="flex flex-1 flex-col gap-4 lg:flex-row lg:gap-5 min-h-0">
    <!-- GLOWNA KARTA ZADAN -->
    <section class="flex flex-1 flex-col gap-4 min-h-0">
      <!-- Formularz szybkiego dodawania -->
      <div class="rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)] lg:p-7">
        <div class="flex items-center justify-between">
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-zinc-400">
              Wspólna lista domowników · H2 Lokalna Baza
            </p>
            <h2 class="mt-1 text-2xl font-semibold tracking-tight text-zinc-900">
              Taski na dziś
            </h2>
          </div>
          <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-medium text-zinc-600">
            {{ taskStore.backendOnline ? "Synchronizacja Live" : "Tryb Lokalny" }}
          </span>
        </div>

        <form @submit.prevent="handleCreate" class="mt-5 flex flex-col gap-3">
          <div class="flex gap-3">
            <input
              v-model="newTitle"
              type="text"
              placeholder="Wpisz nowe zadanie (np. Kupić chleb)..."
              class="h-14 flex-1 rounded-full bg-zinc-100 px-6 text-base text-zinc-900 placeholder:text-zinc-400 focus:outline-none focus:ring-2 focus:ring-zinc-900"
            />
            <button
              type="submit"
              class="flex h-14 items-center gap-2 rounded-full bg-zinc-900 px-7 text-base font-semibold text-white shadow-sm"
              :class="[MOTION.snappy, MOTION.press]"
            >
              <Plus class="h-5 w-5" />
              Dodaj
            </button>
          </div>

          <div class="flex flex-wrap items-center gap-4 pt-1">
            <div class="flex items-center gap-1.5">
              <Users class="mr-1 h-4 w-4 text-zinc-400" />
              <button
                v-for="o in owners"
                :key="o"
                type="button"
                @click="newOwner = o"
                class="rounded-full px-3.5 py-1.5 text-xs font-medium"
                :class="[MOTION.snappy, newOwner === o ? 'bg-zinc-900 text-white' : 'bg-zinc-100 text-zinc-600']"
              >
                {{ o }}
              </button>
            </div>

            <div class="flex items-center gap-1.5">
              <Clock class="mr-1 h-4 w-4 text-zinc-400" />
              <button
                v-for="tm in timeOptions"
                :key="tm"
                type="button"
                @click="newTime = tm"
                class="rounded-full px-3.5 py-1.5 text-xs font-medium"
                :class="[MOTION.snappy, newTime === tm ? 'bg-zinc-900 text-white' : 'bg-zinc-100 text-zinc-600']"
              >
                {{ tm }}
              </button>
            </div>
          </div>
        </form>
      </div>

      <!-- Lista zadan -->
      <div class="flex flex-1 flex-col overflow-hidden rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)] lg:p-7">
        <div
          v-if="taskStore.isGuestMode"
          class="flex flex-1 flex-col items-center justify-center text-center"
        >
          <div class="flex h-16 w-16 items-center justify-center rounded-full bg-zinc-100 text-zinc-700">
            <Lock class="h-7 w-7" />
          </div>
          <h3 class="mt-4 text-xl font-semibold text-zinc-900">Tryb Gościa aktywny</h3>
          <p class="mt-1 text-sm text-zinc-400">
            Przełącz profil w lewym dolnym rogu na domownika, aby zobaczyć zadania
          </p>
        </div>

        <template v-else>
          <div class="flex flex-wrap items-center justify-between gap-2 pb-4">
            <div class="flex flex-wrap gap-1.5">
              <button
                v-for="f in ['Wszystkie', ...owners]"
                :key="f"
                @click="filterOwner = f"
                class="rounded-full px-4 py-1.5 text-xs font-medium"
                :class="[MOTION.snappy, filterOwner === f ? 'bg-zinc-900 text-white' : 'bg-zinc-100 text-zinc-500']"
              >
                {{ f }}
              </button>
            </div>

            <button
              v-if="taskStore.completedCount > 0"
              @click="taskStore.clearCompleted()"
              class="rounded-full bg-zinc-100 px-4 py-1.5 text-xs font-medium text-zinc-600 hover:bg-zinc-200/70"
              :class="[MOTION.snappy, MOTION.press]"
            >
              Usuń ukończone ({{ taskStore.completedCount }})
            </button>
          </div>

          <div class="flex flex-1 flex-col gap-2.5 overflow-y-auto pr-1">
            <div
              v-for="task in displayedTasks"
              :key="task.id"
              @click="taskStore.toggleTask(task.id)"
              class="flex cursor-pointer items-center justify-between rounded-[22px] p-4"
              :class="[
                MOTION.snappy,
                MOTION.press,
                task.done ? 'bg-zinc-100/60 opacity-65' : 'bg-zinc-100 hover:bg-zinc-200/60',
              ]"
            >
              <div class="flex min-w-0 items-center gap-4">
                <div
                  class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full"
                  :class="task.done ? 'bg-zinc-900 text-white' : 'bg-white text-zinc-300 ring-1 ring-zinc-300'"
                >
                  <Check class="h-5 w-5" />
                </div>
                <div class="min-w-0">
                  <p
                    class="truncate text-base font-semibold text-zinc-900"
                    :class="task.done ? 'line-through text-zinc-400' : ''"
                  >
                    {{ task.title }}
                  </p>
                  <p class="text-xs text-zinc-400">{{ task.owner }} · {{ task.time }}</p>
                </div>
              </div>

              <button
                @click.stop="taskStore.deleteTask(task.id)"
                title="Usuń zadanie"
                class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-zinc-400 hover:bg-white hover:text-red-500"
                :class="[MOTION.snappy, MOTION.press]"
              >
                <Trash2 class="h-4 w-4" />
              </button>
            </div>
          </div>
        </template>
      </div>
    </section>

    <!-- PRAWA KOLUMNA: Podsumowanie -->
    <aside class="flex shrink-0 flex-col gap-4 lg:w-80 lg:gap-5">
      <TopStatusPill />

      <div class="flex flex-1 flex-col justify-between rounded-[32px] bg-white p-6 shadow-[0_2px_10px_rgba(0,0,0,0.035)]">
        <div>
          <span class="rounded-full bg-zinc-100 px-3.5 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-600">
            Postęp dnia
          </span>
          <div class="mt-6 flex items-baseline gap-2">
            <span class="text-6xl font-semibold tracking-tight text-zinc-900">
              {{ taskStore.completedCount }}
            </span>
            <span class="text-2xl text-zinc-400">
              / {{ taskStore.visibleTasks.length }}
            </span>
          </div>
          <p class="mt-2 text-sm text-zinc-400">
            {{ taskStore.pendingCount === 0 ? "Wszystkie zadania na dziś gotowe!" : "Pozostało do zrobienia: " + taskStore.pendingCount }}
          </p>
        </div>

        <div class="rounded-2xl bg-zinc-100 p-4 text-xs leading-relaxed text-zinc-500">
          Możesz też dodawać i odhaczać zadania głosem przez kapsułę AI na ekranie głównym.
        </div>
      </div>
    </aside>
  </div>
</template>
