<script setup lang="ts">
import { ref, computed, watch } from "vue"
import type { RadioStation } from "@/stores/musicStore"
import { getStationArtworkUrl, getFallbackGradient } from "@/lib/stationArt"
import { Disc3 } from "@lucide/vue"

const props = defineProps<{
  station: RadioStation
}>()

const imgFailed = ref(false)

watch(() => props.station.id, () => {
  imgFailed.value = false
})

const artUrl = computed(() => getStationArtworkUrl(props.station.id, props.station.name))
const gradient = computed(() => getFallbackGradient(props.station.id + props.station.name))
const initials = computed(() =>
  props.station.name
    .split(/\s+/)
    .slice(0, 2)
    .map((w) => w[0] ?? "")
    .join("")
    .toUpperCase()
)
</script>

<template>
  <div class="relative h-full w-full overflow-hidden bg-[var(--md-surface-high)]">
    <img
      v-if="artUrl && !imgFailed"
      :src="artUrl"
      :alt="station.name"
      @error="imgFailed = true"
      class="h-full w-full object-cover"
    />
    <div
      v-else
      class="relative flex h-full w-full items-center justify-center bg-gradient-to-br"
      :class="gradient"
    >
      <Disc3 class="absolute -bottom-3 -right-3 h-3/4 w-3/4 text-white/15" />
      <span class="relative text-xl font-black tracking-tight text-white drop-shadow-sm">
        {{ initials }}
      </span>
    </div>
  </div>
</template>
