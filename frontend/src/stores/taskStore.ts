import { defineStore } from "pinia"
import { ref, computed } from "vue"
import { apiClient } from "@/services/apiClient"
import { hubSocket } from "@/services/hubSocket"
import { useHomeStore } from "@/stores/homeStore"

export interface HouseholdTask {
  id: string
  title: string
  owner: string
  time: string
  done: boolean
  dueDate?: string
}

export const useTaskStore = defineStore("tasks", () => {
  const homeStore = useHomeStore()
  const tasks = ref<HouseholdTask[]>([])
  const frontTaskIndex = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)

  const backendOnline = computed(() => hubSocket.status.value === "connected")
  const isGuestMode = computed(() => homeStore.activeProfile.name === "Gość")
  const visibleTasks = computed(() => (isGuestMode.value ? [] : tasks.value))
  const pendingCount = computed(() => visibleTasks.value.filter((t) => !t.done).length)
  const completedCount = computed(() => visibleTasks.value.filter((t) => t.done).length)

  hubSocket.subscribe((msg) => {
    if ((msg.type === "TASKS_SYNC" || msg.type === "TASKS_UPDATED") && Array.isArray(msg.payload)) {
      tasks.value = msg.payload as HouseholdTask[]
      error.value = null
      if (frontTaskIndex.value >= tasks.value.length) frontTaskIndex.value = 0
    }
  })

  async function fetchTasks() {
    loading.value = true
    error.value = null
    try {
      const data = await apiClient.get<HouseholdTask[]>("/api/v1/tasks")
      tasks.value = Array.isArray(data) ? data : []
    } catch {
      error.value = "Brak połączenia z serwerem zadań"
    } finally {
      loading.value = false
    }
  }

  async function addTask(title: string, owner: string, time: string) {
    if (!title.trim()) return
    error.value = null
    try {
      const created = await apiClient.post<HouseholdTask>("/api/v1/tasks", {
        title: title.trim(),
        owner,
        time,
      })
      if (created && !tasks.value.some((t) => t.id === created.id)) {
        tasks.value = [created, ...tasks.value]
      }
    } catch {
      error.value = "Nie udało się zapisać zadania na serwerze"
    }
  }

  async function toggleTask(id: string) {
    const target = tasks.value.find((t) => t.id === id)
    if (!target) return

    const previousDone = target.done
    target.done = !target.done
    if (target.done && tasks.value.length > 0) {
      frontTaskIndex.value = (frontTaskIndex.value + 1) % tasks.value.length
    }

    try {
      await apiClient.patch(`/api/v1/tasks/${id}/toggle`)
      error.value = null
    } catch {
      target.done = previousDone
      error.value = "Brak połączenia z serwerem podczas aktualizacji"
    }
  }

  async function deleteTask(id: string) {
    const previous = tasks.value
    tasks.value = tasks.value.filter((t) => t.id !== id)
    if (frontTaskIndex.value >= tasks.value.length) frontTaskIndex.value = 0

    try {
      await apiClient.delete(`/api/v1/tasks/${id}`)
      error.value = null
    } catch {
      tasks.value = previous
      error.value = "Nie udało się usunąć zadania na serwerze"
    }
  }

  async function clearCompleted() {
    const previous = tasks.value
    tasks.value = tasks.value.filter((t) => !t.done)
    frontTaskIndex.value = 0

    try {
      await apiClient.delete("/api/v1/tasks/completed")
      error.value = null
    } catch {
      tasks.value = previous
      error.value = "Nie udało się wyczyścić ukończonych zadań"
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
    error,
    fetchTasks,
    addTask,
    toggleTask,
    deleteTask,
    clearCompleted,
    focusTask,
  }
})
