// Composable asystenta: glos/tekst -> plan z serwera AI -> wykonanie teraz albo zapis automatyzacji.
// Dopoki backend Java nie przejmie harmonogramu, automatyzacje wykonuje sam frontend (zapis w localStorage).
import { onBeforeUnmount, ref, type Ref } from "vue"
import { aiClient, type AiAction, type AiDevice, type AiPlan, type AiUser } from "./aiClient"
import { createVoiceRecorder, speak } from "./voiceRecorder"

/** To, czego potrzebujemy ze store'a domu (pasuje do useHomeStore z homeStore.ts). */
export interface HomeStoreLike {
  devices: AiDevice[]
  toggleDevice: (id: string, nextState?: boolean) => void
  setDeviceValue: (id: string, val: number) => void
}

export interface Automation {
  id: string
  summary: string
  command: string
  ownerName: string | null
  repeat: "once" | "daily"
  nextFire: number // ms epoch
  actions: AiAction[]
}

export type AssistantPhase = "idle" | "listening" | "thinking"

const STORAGE_KEY = "hub.automations"

export function useAiAssistant(
  store: HomeStoreLike,
  user: Ref<AiUser | null>,
  options: {
    speakReplies?: boolean
    /** Wywolywane, gdy automatyzacja sie wykona (np. do pokazania dymka). */
    onFired?: (a: Automation) => void
    /** Zegar domu - podmien na demo, zeby "o 19" odpalilo sie od razu. */
    now?: () => Date
  } = {},
) {
  const now = options.now ?? (() => new Date())
  const phase = ref<AssistantPhase>("idle")
  const lastPlan = ref<AiPlan | null>(null)
  const automations = ref<Automation[]>(load())
  const recorder = createVoiceRecorder()

  function context() {
    return { user: user.value, devices: store.devices, now: isoLocal(now()) }
  }

  function apply(actions: AiAction[]) {
    for (const a of actions) {
      store.toggleDevice(a.deviceId, a.isOn)
      if (a.value != null) store.setDeviceValue(a.deviceId, a.value)
    }
  }

  function handlePlan(plan: AiPlan) {
    lastPlan.value = plan
    phase.value = "idle"
    if (options.speakReplies !== false) speak(plan.reply)
    if (!plan.ok || !plan.trigger || !plan.actions) return
    if (plan.trigger.type === "now") {
      apply(plan.actions)
      return
    }
    automations.value.push({
      id: crypto.randomUUID?.() ?? String(Date.now()),
      summary: plan.summary ?? plan.reply,
      command: plan.text,
      ownerName: user.value?.name ?? null,
      repeat: plan.trigger.repeat,
      nextFire: new Date(plan.trigger.fireAt).getTime(),
      actions: plan.actions,
    })
    save()
  }

  function fail(e: unknown) {
    handlePlan({ ok: false, text: "", reply: "Serwer AI nie odpowiada: " + (e as Error).message })
  }

  /** Przycisk mikrofonu: wcisniecie. */
  async function startListening() {
    try {
      await recorder.start()
      phase.value = "listening"
    } catch (e) {
      lastPlan.value = { ok: false, text: "", reply: "Brak dostępu do mikrofonu: " + (e as Error).message }
    }
  }

  /** Przycisk mikrofonu: puszczenie. */
  async function stopListening() {
    const audio = await recorder.stop()
    if (!audio) return void (phase.value = "idle")
    phase.value = "thinking"
    try {
      handlePlan(await aiClient.voice(audio.blob, audio.durationMs, context()))
    } catch (e) {
      fail(e)
    }
  }

  /** Polecenie wpisane albo rozpoznane gdzie indziej (np. natywnie na Androidzie). */
  async function sendText(text: string) {
    if (!text.trim()) return
    phase.value = "thinking"
    try {
      handlePlan(await aiClient.parse(text.trim(), context()))
    } catch (e) {
      fail(e)
    }
  }

  function cancelAutomation(id: string) {
    automations.value = automations.value.filter((a) => a.id !== id)
    save()
  }

  // Harmonogram: co sekunde sprawdz, czy cos jest do wykonania.
  const timer = setInterval(() => {
    const t = now().getTime()
    let changed = false
    for (const a of [...automations.value]) {
      if (a.nextFire > t) continue
      apply(a.actions)
      options.onFired?.(a)
      changed = true
      if (a.repeat === "daily") {
        while (a.nextFire <= t) a.nextFire += 24 * 3600 * 1000
      } else {
        automations.value = automations.value.filter((x) => x.id !== a.id)
      }
    }
    if (changed) save()
  }, 1000)
  onBeforeUnmount(() => clearInterval(timer))

  function save() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(automations.value))
  }

  return { phase, lastPlan, automations, startListening, stopListening, sendText, cancelAutomation }
}

function load(): Automation[] {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "[]") as Automation[]
  } catch {
    return []
  }
}

/** Data lokalna bez strefy, tak jak oczekuje serwer: 2026-12-04T18:59:00 */
function isoLocal(d: Date) {
  const p = (n: number) => String(n).padStart(2, "0")
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}
