<script setup lang="ts">
withDefaults(
  defineProps<{
    tone?: "low" | "base" | "high"
    compact?: boolean
  }>(),
  {
    tone: "base",
    compact: false,
  }
)
</script>

<template>
  <div
    class="rounded-[32px] [contain:layout_paint]"
    :class="[
      compact ? 'p-4' : 'p-6',
      tone === 'low'
        ? 'bg-[var(--md-surface-low)]'
        : tone === 'high'
        ? 'bg-[var(--md-surface-high)]'
        : 'bg-[var(--md-surface-container)]',
    ]"
  >
    <slot />
  </div>
</template>
