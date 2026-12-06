import { defineStore } from "pinia"
import { computed, ref } from "vue"
import { useNow } from "@vueuse/core"
import { getBackendWsUrl } from "@/lib/api"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { apiFetch, HubDeniedError, registerSocket, reportDenial } from "@/lib/hubSession"

/**
 * Zadania domownikow. Zrodlo prawdy: backend (/api/v1/tasks + WebSocket TASKS_SYNC/TASKS_UPDATED).
 * "Moje" = przypisane do osoby rozpoznanej przez Face ID/PIN albo wspolne ("Wszyscy").
 * Uprawnienia (swoje vs cudze zadania) sprawdza serwer - tutaj tylko pokazujemy i cofamy przy odmowie.
 */
export interface HouseholdTask {
  id: string
  title: string
  owner: string
  /** id domownika albo null = "Wszyscy" / imie spoza bazy */
  ownerId?: string | null
  time: string
  done: boolean
  /** yyyy-MM-dd */
  dueDate?: string
}

export type DueChoice = "today" | "tomorrow" | "week"

export const EVERYONE = "Wszyscy"

/** Data lokalna yyyy-MM-dd (nie UTC - o polnocy w Polsce toISOString pokazuje wczoraj). */
export function isoDay(d: Date): string {
  const p = (n: number) => String(n).padStart(2, "0")
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function addDays(d: Date, n: number) {
  const x = new Date(d)
  x.setDate(x.getDate() + n)
  return x
}

export const useTaskStore = defineStore("tasks", () => {
  const face = useFaceIdStore()
  const now = useNow({ interval: 60_000 })

  const tasks = ref<HouseholdTask[]>([])
  const frontTaskIndex = ref(0)
  const backendOnline = ref(false)
  const loading = ref(false)
  const error = ref<string | null>(null)
  let ws: WebSocket | null = null

  const today = computed(() => isoDay(now.value))
  const tomorrow = computed(() => isoDay(addDays(now.value, 1)))

  /** Gosc (Tryb Goscia) nie widzi prywatnych zadan domownikow. */
  const isGuestMode = computed(() => face.present.some((m) => m.role === "GUEST"))
  const me = computed(() => (face.locked ? null : face.current))

  function isMine(t: HouseholdTask): boolean {
    const m = me.value
    if (!m) return false
    if (t.ownerId) return t.ownerId === m.id
    return t.owner.toLowerCase() === EVERYONE.toLowerCase() || t.owner.toLowerCase() === m.name.toLowerCase()
  }

  const isOverdue = (t: HouseholdTask) => !t.done && !!t.dueDate && t.dueDate < today.value
  const isToday = (t: HouseholdTask) => !t.dueDate || t.dueDate <= today.value

  /** Kolejnosc: zalegle, potem wg terminu; zrobione na koncu. */
  function sorted(list: HouseholdTask[]) {
    return [...list].sort((a, b) => {
      if (a.done !== b.done) return a.done ? 1 : -1
      return (a.dueDate ?? "").localeCompare(b.dueDate ?? "")
    })
  }

  const visibleTasks = computed(() => (isGuestMode.value ? [] : sorted(tasks.value)))
  const myTasks = computed(() => (isGuestMode.value ? [] : sorted(tasks.value.filter(isMine))))
  /** Na dzis dla zalogowanej osoby: termin dzis lub zalegle (+ zrobione dzis, zeby bylo widac postep). */
  const myToday = computed(() => myTasks.value.filter(isToday))
  const myPending = computed(() => myTasks.value.filter((t) => !t.done))
  const pendingCount = computed(() => visibleTasks.value.filter((t) => !t.done).length)
  const completedCount = computed(() => visibleTasks.value.filter((t) => t.done).length)

  /** Osoby, ktorym mozna przypisac zadanie (lista domownikow + "Wszyscy"). */
  const owners = computed(() => [EVERYONE, ...face.members.filter((m) => m.role !== "GUEST").map((m) => m.name)])

  function setTasks(list: HouseholdTask[]) {
    tasks.value = list
    error.value = null
    if (frontTaskIndex.value >= myPending.value.length) frontTaskIndex.value = 0
  }

  function connectWebSocket() {
    if (typeof window === "undefined" || ws) return
    try {
      ws = new WebSocket(getBackendWsUrl())
      ws.onopen = () => {
        backendOnline.value = true
        registerSocket(ws!)
      }
      ws.onmessage = (msg) => {
        try {
          const parsed = JSON.parse(msg.data)
          if (parsed.type === "ERROR" && parsed.text) reportDenial(parsed.text)
          if ((parsed.type === "TASKS_SYNC" || parsed.type === "TASKS_UPDATED") && Array.isArray(parsed.payload)) {
            setTasks(parsed.payload)
          }
        } catch {
          // inne ramki
        }
      }
      ws.onclose = () => {
        ws = null
        backendOnline.value = false
        setTimeout(connectWebSocket, 3000)
      }
    } catch {
      backendOnline.value = false
    }
  }

  async function fetchTasks() {
    loading.value = true
    try {
      const res = await apiFetch(`/api/v1/tasks`)
      if (!res.ok) throw new Error("HTTP " + res.status)
      setTasks(await res.json())
      backendOnline.value = true
    } catch {
      backendOnline.value = false
      error.value = "Brak połączenia z serwerem zadań"
    } finally {
      loading.value = false
    }
  }

  function dueDateFor(choice: DueChoice) {
    return choice === "today" ? today.value : choice === "tomorrow" ? tomorrow.value : isoDay(addDays(now.value, 7))
  }

  /** Dodaje zadanie. owner: imie domownika albo "Wszyscy" (puste = ja). Zwraca blad albo null. */
  async function addTask(title: string, owner: string, time: string, due: DueChoice = "today"): Promise<string | null> {
    if (!title.trim()) return "Wpisz, co jest do zrobienia"
    try {
      const res = await apiFetch(`/api/v1/tasks`, {
        permission: owner && owner !== me.value?.name && owner !== EVERYONE ? "ASSIGN_TASKS" : "OWN_TASKS",
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ title: title.trim(), owner, time: time.trim() || undefined, dueDate: dueDateFor(due) }),
      })
      if (!res.ok) return "Nie udało się dodać zadania"
      const created: HouseholdTask = await res.json()
      if (!tasks.value.some((t) => t.id === created.id)) tasks.value = [created, ...tasks.value]
      return null
    } catch (e) {
      return e instanceof HubDeniedError ? e.message : "Brak połączenia z serwerem"
    }
  }

  async function toggleTask(id: string) {
    const target = tasks.value.find((t) => t.id === id)
    if (target) target.done = !target.done
    try {
      await apiFetch(`/api/v1/tasks/${id}/toggle`, { method: "PATCH" })
    } catch {
      await fetchTasks() // odmowa / offline - stan z serwera
    }
  }

  async function deleteTask(id: string) {
    tasks.value = tasks.value.filter((t) => t.id !== id)
    try {
      await apiFetch(`/api/v1/tasks/${id}`, { method: "DELETE" })
    } catch {
      await fetchTasks()
    }
  }

  async function clearCompleted() {
    try {
      await apiFetch(`/api/v1/tasks/completed`, { method: "DELETE", permission: "ASSIGN_TASKS" })
    } catch {
      // odmowa - pokazuje okno odmowy
    }
    await fetchTasks()
  }

  function focusTask(idx: number) {
    frontTaskIndex.value = idx
  }

  /** "Dziś", "Jutro", "pt 12.12", "Zaległe" */
  function dueLabel(t: HouseholdTask): string {
    if (!t.dueDate || t.dueDate === today.value) return "Dziś"
    if (isOverdue(t)) return "Zaległe"
    if (t.dueDate === tomorrow.value) return "Jutro"
    const d = new Date(t.dueDate + "T12:00:00")
    return d.toLocaleDateString("pl-PL", { weekday: "short", day: "numeric", month: "numeric" })
  }

  return {
    tasks,
    visibleTasks,
    myTasks,
    myToday,
    myPending,
    owners,
    me,
    today,
    isGuestMode,
    pendingCount,
    completedCount,
    frontTaskIndex,
    backendOnline,
    loading,
    error,
    connectWebSocket,
    fetchTasks,
    addTask,
    toggleTask,
    deleteTask,
    clearCompleted,
    focusTask,
    isMine,
    isOverdue,
    dueLabel,
  }
})
