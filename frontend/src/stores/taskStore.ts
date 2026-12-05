import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { getBackendWsUrl } from "@/lib/api"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { apiFetch, HubDeniedError, registerSocket, reportDenial } from "@/lib/hubSession"
import { useHomeStore } from "@/stores/homeStore"

export interface HouseholdTask {
  id: string
  title: string
  owner: string
  time: string
  done: boolean
  dueDate?: string
}

const FALLBACK_TASKS: HouseholdTask[] = [
  { id: "t1", title: "Odebrać paczkę z paczkomatu", time: "Do 18:00", owner: "Michał", done: false },
  { id: "t2", title: "Kupić mleko i kawę ziarnistą", time: "Popołudnie", owner: "Ania", done: false },
  { id: "t3", title: "Podlać rośliny w salonie", time: "Wieczór", owner: "Wszyscy", done: false },
]

export const useTaskStore = defineStore("tasks", () => {
  const homeStore = useHomeStore()
  const tasks = ref<HouseholdTask[]>(FALLBACK_TASKS)
  const frontTaskIndex = ref(0)
  const backendOnline = ref(false)
  const loading = ref(false)
  let ws: WebSocket | null = null

  // Tryb Goscia ukrywa prywatne zadania domownikow
  const isGuestMode = computed(() => homeStore.activeProfile.name === "Gość" || useFaceIdStore().present.some((m) => m.role === "GUEST"))
  const visibleTasks = computed(() => (isGuestMode.value ? [] : tasks.value))
  const pendingCount = computed(() => visibleTasks.value.filter((t) => !t.done).length)
  const completedCount = computed(() => visibleTasks.value.filter((t) => t.done).length)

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
            tasks.value = parsed.payload
            if (frontTaskIndex.value >= tasks.value.length) frontTaskIndex.value = 0
          }
        } catch {
          // ignoruj
        }
      }
      ws.onclose = () => {
        ws = null
        backendOnline.value = false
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
      const data: HouseholdTask[] = await res.json()
      tasks.value = data
      backendOnline.value = true
    } catch {
      backendOnline.value = false
    } finally {
      loading.value = false
    }
  }

  async function addTask(title: string, owner: string, time: string) {
    if (!title.trim()) return
    try {
      const res = await apiFetch(`/api/v1/tasks`, {
        permission: "OWN_TASKS",
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ title: title.trim(), owner, time }),
      })
      if (res.ok) {
        const created: HouseholdTask = await res.json()
        if (!tasks.value.some((t) => t.id === created.id)) {
          tasks.value = [created, ...tasks.value]
        }
        return
      }
    } catch (e) {
      if (e instanceof HubDeniedError) return // odmowa - nie dodawaj "offline"
    }
    tasks.value = [
      { id: "local-" + Date.now(), title: title.trim(), owner, time, done: false },
      ...tasks.value,
    ]
  }

  async function toggleTask(id: string) {
    const target = tasks.value.find((t) => t.id === id)
    if (target) {
      target.done = !target.done
      if (target.done && tasks.value.length > 0) {
        frontTaskIndex.value = (frontTaskIndex.value + 1) % tasks.value.length
      }
    }
    try {
      await apiFetch(`/api/v1/tasks/${id}/toggle`, { method: "PATCH" })
    } catch (e) {
      if (e instanceof HubDeniedError) await fetchTasks() // odmowa - przywroc stan z serwera
    }
  }

  async function deleteTask(id: string) {
    tasks.value = tasks.value.filter((t) => t.id !== id)
    if (frontTaskIndex.value >= tasks.value.length) frontTaskIndex.value = 0
    try {
      await apiFetch(`/api/v1/tasks/${id}`, { method: "DELETE" })
    } catch (e) {
      if (e instanceof HubDeniedError) await fetchTasks() // odmowa - przywroc stan z serwera
    }
  }

  async function clearCompleted() {
    tasks.value = tasks.value.filter((t) => !t.done)
    frontTaskIndex.value = 0
    try {
      await apiFetch(`/api/v1/tasks/completed`, { method: "DELETE" })
    } catch (e) {
      if (e instanceof HubDeniedError) await fetchTasks() // odmowa - przywroc stan z serwera
    }
  }

  function focusTask(idx: number) {
    frontTaskIndex.value = idx
  }

  return {
    tasks,
    visibleTasks,
    isGuestMode,
    pendingCount,
    completedCount,
    frontTaskIndex,
    backendOnline,
    loading,
    connectWebSocket,
    fetchTasks,
    addTask,
    toggleTask,
    deleteTask,
    clearCompleted,
    focusTask,
  }
})
