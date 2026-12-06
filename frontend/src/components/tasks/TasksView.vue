<script setup lang="ts">
import { computed, ref, watch } from "vue"
import { EVERYONE, useTaskStore, type DueChoice, type HouseholdTask } from "@/stores/taskStore"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { MOTION } from "@/lib/motion"
import { EXPRESSIVE_SHAPES } from "@/lib/expressiveShapes"
import { Check, ChevronDown, ListTodo, Lock, Plus, Trash2, Users, User, WifiOff } from "@lucide/vue"

/**
 * Zadania domu. Lewa strona: lista pogrupowana wg terminu (Zalegle / Dzis / Jutro / Pozniej / Zrobione)
 * z filtrem osob. Prawa: nowe zadanie (dla kogo, kiedy, pora) i postep dnia.
 * Kto komu moze dodac zadanie, decyduje serwer (swoje = kazdy, cudze = rodzic) - tu tylko podpowiadamy.
 */
const tasks = useTaskStore()
const face = useFaceIdStore()

// ------------------------------------------------------------------ filtr i grupy

type Filter = "mine" | "all" | string // string = imie domownika
const filter = ref<Filter>("mine")
const showDone = ref(false)

const people = computed(() => face.members.filter((m) => m.role !== "GUEST"))
const canAssign = computed(() => face.can("ASSIGN_TASKS"))

const filtered = computed<HouseholdTask[]>(() => {
  if (filter.value === "mine") return tasks.myTasks
  if (filter.value === "all") return tasks.visibleTasks
  const name = filter.value.toLowerCase()
  return tasks.visibleTasks.filter((t) => t.owner.toLowerCase() === name)
})

interface Group {
  key: string
  title: string
  items: HouseholdTask[]
}
const groups = computed<Group[]>(() => {
  const pending = filtered.value.filter((t) => !t.done)
  const today = tasks.today
  const tomorrowList: HouseholdTask[] = []
  const later: HouseholdTask[] = []
  const overdue: HouseholdTask[] = []
  const todayList: HouseholdTask[] = []
  for (const t of pending) {
    if (tasks.isOverdue(t)) overdue.push(t)
    else if (!t.dueDate || t.dueDate === today) todayList.push(t)
    else if (tasks.dueLabel(t) === "Jutro") tomorrowList.push(t)
    else later.push(t)
  }
  return [
    { key: "overdue", title: "Zaległe", items: overdue },
    { key: "today", title: "Dziś", items: todayList },
    { key: "tomorrow", title: "Jutro", items: tomorrowList },
    { key: "later", title: "Później", items: later },
  ].filter((g) => g.items.length)
})
const doneList = computed(() => filtered.value.filter((t) => t.done))

// ------------------------------------------------------------------ postep dnia (moje zadania na dzis)

const todayTotal = computed(() => tasks.myToday.length)
const todayDone = computed(() => tasks.myToday.filter((t) => t.done).length)
const RING = 2 * Math.PI * 42
const ringOffset = computed(() => RING * (1 - (todayTotal.value ? todayDone.value / todayTotal.value : 0)))

// ------------------------------------------------------------------ nowe zadanie

const title = ref("")
const owner = ref<string>("")
const due = ref<DueChoice>("today")
const part = ref("Dowolnie")
const adding = ref(false)
const formMsg = ref<string | null>(null)
const shape = ref(EXPRESSIVE_SHAPES[2] ?? EXPRESSIVE_SHAPES[0]!)

/** Dla kogo: rodzic - kazdy; reszta - ja albo wszyscy. */
const ownerOptions = computed(() => {
  const meName = tasks.me?.name
  const list = canAssign.value ? people.value.map((m) => m.name) : meName ? [meName] : []
  return [...list, EVERYONE]
})
watch(
  () => tasks.me?.name,
  (n) => (owner.value = n ?? EVERYONE),
  { immediate: true },
)

const DUE: { id: DueChoice; label: string }[] = [
  { id: "today", label: "Dziś" },
  { id: "tomorrow", label: "Jutro" },
  { id: "week", label: "W tym tygodniu" },
]
const PARTS = ["Rano", "Popołudnie", "Wieczór", "Dowolnie"]

async function add() {
  if (adding.value) return
  adding.value = true
  formMsg.value = null
  const timeLabel = part.value === "Dowolnie" ? DUE.find((d) => d.id === due.value)!.label : part.value
  const err = await tasks.addTask(title.value, owner.value, timeLabel, due.value)
  adding.value = false
  if (err) {
    formMsg.value = err
    return
  }
  title.value = ""
  formMsg.value = "Dodano ✓"
  shape.value = EXPRESSIVE_SHAPES[Math.floor(Math.random() * EXPRESSIVE_SHAPES.length)] ?? shape.value
  setTimeout(() => (formMsg.value = null), 1800)
}

function ownerChip(t: HouseholdTask) {
  return t.owner.toLowerCase() === EVERYONE.toLowerCase() ? "Wszyscy" : t.owner
}
</script>

<template>
  <div class="flex h-full min-h-0 w-full min-w-0 flex-1 flex-row gap-4 overflow-hidden">
    <!-- ============================ LISTA ============================ -->
    <section class="flex min-h-0 min-w-0 flex-1 flex-col rounded-[32px] bg-[var(--md-surface-container)] p-6 shadow-xl shadow-black/20">
      <header class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3">
          <div class="flex h-11 w-11 items-center justify-center rounded-2xl bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
            <ListTodo class="h-5 w-5" />
          </div>
          <div>
            <h2 class="text-2xl font-bold tracking-tight text-[var(--md-on-surface)]">Zadania</h2>
            <p class="text-xs text-[var(--md-on-surface-variant)]">
              {{ tasks.pendingCount }} do zrobienia w domu
              <span v-if="!tasks.backendOnline" class="ml-1 inline-flex items-center gap-1 text-amber-300"><WifiOff class="h-3 w-3" /> offline</span>
            </p>
          </div>
        </div>
      </header>

      <!-- filtr: Moje / Wszystkie / osoby (chipy morfujace do pigulki) -->
      <div v-if="!tasks.isGuestMode && tasks.me" class="mt-4 flex flex-wrap gap-2">
        <button
          v-for="f in [{ id: 'mine', label: 'Moje', icon: User }, { id: 'all', label: 'Cały dom', icon: Users }]"
          :key="f.id"
          type="button"
          class="flex h-10 items-center gap-2 px-4 text-sm font-bold"
          :class="[
            MOTION.button,
            filter === f.id ? 'rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]' : 'rounded-[14px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]',
          ]"
          style="transition-property: border-radius, background-color, transform"
          @click="filter = f.id"
        >
          <component :is="f.icon" class="h-4 w-4" />
          {{ f.label }}
        </button>
        <button
          v-for="p in people"
          :key="p.id"
          type="button"
          class="h-10 px-4 text-sm font-semibold"
          :class="[
            MOTION.button,
            filter === p.name ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[14px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]',
          ]"
          style="transition-property: border-radius, background-color, transform"
          @click="filter = p.name"
        >
          {{ p.name }}
        </button>
      </div>

      <!-- stany puste / prywatnosc -->
      <div v-if="tasks.isGuestMode || !tasks.me" class="m-auto flex flex-col items-center text-center">
        <div class="flex h-14 w-14 items-center justify-center rounded-2xl bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]"><Lock class="h-6 w-6" /></div>
        <p class="mt-3 text-lg font-bold text-[var(--md-on-surface)]">Zadania są prywatne</p>
        <p class="text-sm text-[var(--md-on-surface-variant)]">Zaloguj się twarzą albo PIN-em</p>
      </div>
      <div v-else-if="!groups.length && !doneList.length" class="m-auto flex flex-col items-center text-center">
        <div class="relative h-20 w-20">
          <svg viewBox="0 0 100 100" class="absolute inset-0 h-full w-full animate-[spin_20s_linear_infinite] fill-[var(--md-primary-container)]"><path :d="shape" /></svg>
          <Check class="absolute inset-0 m-auto h-9 w-9 text-[var(--md-on-primary-container)]" />
        </div>
        <p class="mt-4 text-lg font-bold text-[var(--md-on-surface)]">Pusto!</p>
        <p class="text-sm text-[var(--md-on-surface-variant)]">Dodaj zadanie obok albo powiedz „dodaj zadanie: wynieść śmieci”</p>
      </div>

      <div v-else class="mt-4 flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto pr-1">
        <section v-for="g in groups" :key="g.key">
          <h3 class="mb-2 flex items-center gap-2 text-sm font-bold uppercase tracking-wider" :class="g.key === 'overdue' ? 'text-rose-300' : 'text-[var(--md-on-surface-variant)]'">
            {{ g.title }}
            <span class="rounded-full bg-[var(--md-surface-high)] px-2 py-0.5 text-[11px]">{{ g.items.length }}</span>
          </h3>
          <TransitionGroup
            tag="ul"
            class="flex flex-col gap-2"
            move-class="transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
            enter-active-class="transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
            enter-from-class="opacity-0 -translate-y-2 scale-[0.98]"
            leave-active-class="transition-[transform,opacity] duration-200 ease-[cubic-bezier(0.2,0,0,1)]"
            leave-to-class="opacity-0 translate-x-6"
          >
            <li
              v-for="t in g.items"
              :key="t.id"
              class="group flex items-center gap-3 rounded-[22px] bg-[var(--md-surface-high)] p-3 pr-2"
            >
              <button
                type="button"
                :aria-label="'Zrobione: ' + t.title"
                class="flex h-11 w-11 shrink-0 items-center justify-center rounded-[14px] bg-[var(--md-surface-container)] text-transparent hover:rounded-full hover:bg-[var(--md-primary)] hover:text-[var(--md-on-primary)]"
                :class="MOTION.button"
                style="transition-property: border-radius, background-color, color, transform"
                @click="tasks.toggleTask(t.id)"
              >
                <Check class="h-5 w-5" />
              </button>
              <div class="min-w-0 flex-1">
                <p class="truncate text-base font-semibold text-[var(--md-on-surface)]">{{ t.title }}</p>
                <p class="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-[var(--md-on-surface-variant)]">
                  <span class="rounded-full px-2 py-0.5 font-bold" :class="tasks.isOverdue(t) ? 'bg-rose-500/20 text-rose-300' : 'bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'">
                    {{ tasks.dueLabel(t) }}
                  </span>
                  <span>{{ t.time }}</span>
                  <span v-if="filter !== 'mine' || ownerChip(t) === 'Wszyscy'">· {{ ownerChip(t) }}</span>
                </p>
              </div>
              <button
                type="button"
                aria-label="Usuń"
                class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-[var(--md-on-surface-variant)] opacity-60 hover:bg-rose-500/15 hover:text-rose-300 hover:opacity-100"
                :class="MOTION.button"
                @click="tasks.deleteTask(t.id)"
              >
                <Trash2 class="h-4 w-4" />
              </button>
            </li>
          </TransitionGroup>
        </section>

        <!-- zrobione (zwijane) -->
        <section v-if="doneList.length">
          <button
            type="button"
            class="mb-2 flex w-full items-center gap-2 text-sm font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]"
            @click="showDone = !showDone"
          >
            Zrobione
            <span class="rounded-full bg-[var(--md-surface-high)] px-2 py-0.5 text-[11px]">{{ doneList.length }}</span>
            <ChevronDown class="h-4 w-4 transition-transform duration-300" :class="showDone ? 'rotate-180' : ''" />
            <span class="flex-1"></span>
            <span
              v-if="canAssign && showDone"
              class="rounded-[12px] px-3 py-1 text-xs normal-case tracking-normal text-rose-300 hover:bg-rose-500/15"
              @click.stop="tasks.clearCompleted()"
            >
              Wyczyść zrobione
            </span>
          </button>
          <ul v-if="showDone" class="flex flex-col gap-1.5">
            <li v-for="t in doneList" :key="t.id" class="flex items-center gap-3 rounded-[20px] px-3 py-2 opacity-60">
              <button
                type="button"
                aria-label="Przywróć"
                class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[var(--md-primary)] text-[var(--md-on-primary)]"
                :class="MOTION.button"
                @click="tasks.toggleTask(t.id)"
              >
                <Check class="h-4 w-4" />
              </button>
              <span class="min-w-0 flex-1 truncate text-sm text-[var(--md-on-surface)] line-through">{{ t.title }}</span>
              <span class="text-xs text-[var(--md-on-surface-variant)]">{{ ownerChip(t) }}</span>
            </li>
          </ul>
        </section>
      </div>
    </section>

    <!-- ============================ PRAWA KOLUMNA ============================ -->
    <aside class="flex w-80 shrink-0 flex-col gap-4 overflow-y-auto xl:w-[360px]">
      <!-- postep dnia -->
      <div class="flex items-center gap-5 rounded-[32px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/20">
        <svg viewBox="0 0 100 100" class="h-24 w-24 shrink-0 -rotate-90">
          <circle cx="50" cy="50" r="42" fill="none" stroke="var(--md-surface-high)" stroke-width="10" />
          <circle
            cx="50"
            cy="50"
            r="42"
            fill="none"
            stroke="var(--md-primary)"
            stroke-width="10"
            stroke-linecap="round"
            :stroke-dasharray="RING"
            :stroke-dashoffset="ringOffset"
            class="transition-[stroke-dashoffset] duration-700 ease-[cubic-bezier(0.2,0,0,1)]"
          />
        </svg>
        <div>
          <p class="text-3xl font-black tabular-nums text-[var(--md-on-surface)]">{{ todayDone }}<span class="text-lg text-[var(--md-on-surface-variant)]">/{{ todayTotal }}</span></p>
          <p class="text-sm font-semibold text-[var(--md-on-surface-variant)]">
            {{ !todayTotal ? "Nic na dziś" : todayDone === todayTotal ? "Dzień zaliczony!" : "Twoje zadania na dziś" }}
          </p>
        </div>
      </div>

      <!-- nowe zadanie -->
      <form
        v-if="tasks.me && !tasks.isGuestMode"
        class="flex flex-col gap-4 rounded-[32px] bg-[var(--md-surface-container)] p-5 shadow-xl shadow-black/20"
        @submit.prevent="add"
      >
        <h3 class="text-lg font-bold text-[var(--md-on-surface)]">Nowe zadanie</h3>
        <input
          v-model="title"
          maxlength="120"
          placeholder="Co jest do zrobienia?"
          class="h-12 rounded-[18px] bg-[var(--md-surface-high)] px-4 text-base text-[var(--md-on-surface)] outline-none ring-2 ring-transparent transition-[box-shadow,border-radius] duration-200 placeholder:text-[var(--md-on-surface-variant)] focus:rounded-[24px] focus:ring-[var(--md-primary)]"
        />

        <div>
          <p class="mb-1.5 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">Dla kogo</p>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="o in ownerOptions"
              :key="o"
              type="button"
              class="h-9 px-3.5 text-sm font-semibold"
              :class="[MOTION.button, owner === o ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[12px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              style="transition-property: border-radius, background-color, transform"
              @click="owner = o"
            >
              {{ o === tasks.me?.name ? "Ja" : o }}
            </button>
          </div>
        </div>

        <div>
          <p class="mb-1.5 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">Kiedy</p>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="d in DUE"
              :key="d.id"
              type="button"
              class="h-9 px-3.5 text-sm font-semibold"
              :class="[MOTION.button, due === d.id ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[12px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              style="transition-property: border-radius, background-color, transform"
              @click="due = d.id"
            >
              {{ d.label }}
            </button>
          </div>
        </div>

        <div>
          <p class="mb-1.5 text-xs font-bold uppercase tracking-wider text-[var(--md-on-surface-variant)]">Pora dnia</p>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="p in PARTS"
              :key="p"
              type="button"
              class="h-9 px-3.5 text-sm font-semibold"
              :class="[MOTION.button, part === p ? 'rounded-full bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]' : 'rounded-[12px] bg-[var(--md-surface-high)] text-[var(--md-on-surface-variant)]']"
              style="transition-property: border-radius, background-color, transform"
              @click="part = p"
            >
              {{ p }}
            </button>
          </div>
        </div>

        <button
          type="submit"
          :disabled="!title.trim() || adding"
          class="flex h-14 items-center justify-center gap-2 rounded-[22px] bg-[var(--md-primary)] text-base font-bold text-[var(--md-on-primary)] hover:rounded-[28px] disabled:opacity-50"
          :class="MOTION.button"
          style="transition-property: border-radius, transform, opacity"
        >
          <Plus class="h-5 w-5" />
          {{ adding ? "Dodaję…" : "Dodaj zadanie" }}
        </button>
        <p v-if="formMsg" class="text-center text-sm font-semibold" :class="formMsg.startsWith('Dodano') ? 'text-[var(--md-primary)]' : 'text-rose-300'">{{ formMsg }}</p>
        <p class="text-center text-xs text-[var(--md-on-surface-variant)]">
          Możesz też powiedzieć: „dodaj zadanie dla {{ people.find((p) => p.name !== tasks.me?.name)?.name ?? "Ani" }}: odkurzyć pokój”
        </p>
      </form>
    </aside>
  </div>
</template>
