import { computed } from "vue"
import { useNow } from "@vueuse/core"

export function useClock() {
  const now = useNow()

  const formattedTime = computed(() =>
    now.value.toLocaleTimeString("pl-PL", { hour: "2-digit", minute: "2-digit" })
  )

  const formattedDate = computed(() =>
    now.value.toLocaleDateString("pl-PL", { weekday: "long", day: "numeric", month: "long" })
  )

  return {
    now,
    formattedTime,
    formattedDate,
  }
}
