<script setup lang="ts">
import { ref } from "vue"
import { MOTION } from "@/lib/motion"
import { TOUCH_TOKENS } from "@/design-system/tokens"
import { Loader2 } from "@lucide/vue"

const props = withDefaults(
  defineProps<{
    variant?: "filled" | "tonal" | "outlined" | "ghost" | "danger"
    size?: "md" | "lg" | "xl"
    selected?: boolean
    disabled?: boolean
    loading?: boolean
    error?: boolean
    forcePressed?: boolean
    forceFocused?: boolean
  }>(),
  {
    variant: "filled",
    size: "md",
    selected: false,
    disabled: false,
    loading: false,
    error: false,
    forcePressed: false,
    forceFocused: false,
  }
)

const emit = defineEmits<{
  (e: "click", ev: MouseEvent): void
}>()

const lastTap = ref(0)

function handleClick(ev: MouseEvent) {
  if (props.disabled || props.loading) return
  const now = Date.now()
  if (now - lastTap.value < TOUCH_TOKENS.doubleTapGuardMs) return
  lastTap.value = now
  emit("click", ev)
}
</script>

<template>
  <button
    type="button"
    :disabled="disabled || loading"
    @click="handleClick"
    class="inline-flex items-center justify-center gap-2.5 rounded-[20px] font-semibold focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)] focus-visible:ring-offset-2 focus-visible:ring-offset-[var(--md-surface)] disabled:pointer-events-none disabled:opacity-45"
    :class="[
      MOTION.button,
      size === 'xl' ? 'min-h-[72px] px-7 text-lg' : size === 'lg' ? 'min-h-[64px] px-6 text-base' : 'min-h-[56px] px-5 text-base',
      forcePressed ? 'scale-[0.97]' : '',
      forceFocused ? 'ring-3 ring-[var(--md-primary)] ring-offset-2 ring-offset-[var(--md-surface)]' : '',
      error
        ? 'bg-[var(--md-error)] text-white'
        : selected
        ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)] ring-2 ring-[var(--md-on-surface)]/40'
        : variant === 'filled'
        ? 'bg-[var(--md-primary)] text-[var(--md-on-primary)]'
        : variant === 'tonal'
        ? 'bg-[var(--md-secondary-container)] text-[var(--md-on-secondary-container)]'
        : variant === 'outlined'
        ? 'border border-[var(--md-outline)] bg-transparent text-[var(--md-on-surface)]'
        : variant === 'danger'
        ? 'bg-[var(--md-error)]/20 text-[var(--md-error)] border border-[var(--md-error)]/50'
        : 'bg-transparent text-[var(--md-on-surface)]',
    ]"
  >
    <Loader2 v-if="loading" class="h-5 w-5 animate-spin" />
    <slot />
  </button>
</template>
