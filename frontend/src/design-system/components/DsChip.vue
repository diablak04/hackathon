<script setup lang="ts">
import { MOTION } from "@/lib/motion"

withDefaults(
  defineProps<{
    selected?: boolean
    disabled?: boolean
    tone?: "neutral" | "success" | "warning" | "error"
  }>(),
  {
    selected: false,
    disabled: false,
    tone: "neutral",
  }
)
</script>

<template>
  <button
    type="button"
    :disabled="disabled"
    class="inline-flex min-h-[48px] items-center gap-2 rounded-full border px-4 text-sm font-semibold focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-[var(--md-primary)] disabled:pointer-events-none disabled:opacity-45"
    :class="[
      MOTION.button,
      selected
        ? 'border-transparent bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]'
        : tone === 'success'
        ? 'border-[var(--md-success)]/40 bg-[var(--md-surface-high)] text-[var(--md-on-surface)]'
        : tone === 'warning'
        ? 'border-[var(--md-warning)]/50 bg-[var(--md-surface-high)] text-[var(--md-on-surface)]'
        : tone === 'error'
        ? 'border-[var(--md-error)]/50 bg-[var(--md-surface-high)] text-[var(--md-on-surface)]'
        : 'border-[var(--md-outline-variant)] bg-[var(--md-surface-high)] text-[var(--md-on-surface)]',
    ]"
  >
    <slot />
  </button>
</template>
