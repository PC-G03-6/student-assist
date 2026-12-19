<script setup lang="ts">
import { ArrowLeft, Bus, Clock, Footprints } from 'lucide-vue-next'

defineProps<{
  originLabel: string
  destinationTitle: string
  travelMode: 'transit' | 'walk'
  fastestTransitMinutes: number | null
  walkMinutes: number | null
  hasTransitOptions: boolean
  nextClassNote?: string | null
}>()

const emit = defineEmits<{
  back: []
  editDestination: []
  'update:travelMode': [mode: 'transit' | 'walk']
}>()
</script>

<template>
  <div class="directions-card">
    <div class="directions-top">
      <button
        type="button"
        class="back-btn"
        aria-label="Înapoi la căutare"
        @click="emit('back')"
      >
        <ArrowLeft :size="18" :stroke-width="2.2" />
      </button>

      <div class="endpoints-rail" aria-hidden="true">
        <span class="rail-dot origin" />
        <span class="rail-line" />
        <span class="rail-dot dest" />
      </div>

      <div class="endpoints-fields">
        <div class="endpoint-field origin-field">
          <span class="endpoint-text">{{ originLabel }}</span>
        </div>
        <button
          type="button"
          class="endpoint-field dest-field"
          @click="emit('editDestination')"
        >
          <span class="endpoint-text">{{ destinationTitle }}</span>
        </button>
      </div>
    </div>

    <div class="mode-tabs" role="tablist" aria-label="Mod de deplasare">
      <button
        type="button"
        role="tab"
        class="mode-tab"
        :class="{ active: travelMode === 'transit' }"
        :aria-selected="travelMode === 'transit'"
        :disabled="!hasTransitOptions && fastestTransitMinutes === null"
        @click="emit('update:travelMode', 'transit')"
      >
        <Bus :size="15" :stroke-width="2.2" />
        <span class="mode-label">Transport</span>
        <span class="mode-time">
          {{ fastestTransitMinutes !== null ? `${fastestTransitMinutes} min` : '—' }}
        </span>
      </button>

      <button
        type="button"
        role="tab"
        class="mode-tab"
        :class="{ active: travelMode === 'walk' }"
        :aria-selected="travelMode === 'walk'"
        @click="emit('update:travelMode', 'walk')"
      >
        <Footprints :size="15" :stroke-width="2.2" />
        <span class="mode-label">Pe jos</span>
        <span class="mode-time">
          {{ walkMinutes !== null ? `${walkMinutes} min` : '—' }}
        </span>
      </button>
    </div>

    <div v-if="nextClassNote" class="next-class-strip">
      <Clock :size="12" :stroke-width="2.2" class="shrink-0" />
      <span>{{ nextClassNote }}</span>
    </div>
  </div>
</template>

<style scoped>
.directions-card {
  background: var(--color-surface-glass-strong);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-floating);
  overflow: hidden;
}

.directions-top {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px 8px 8px;
}

.back-btn {
  width: 36px;
  height: 36px;
  border: none;
  border-radius: var(--radius-full);
  background: transparent;
  color: var(--color-text-main);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 0.15s ease, transform 0.12s ease;
}

.back-btn:active {
  transform: scale(0.92);
  background: var(--color-surface-hover);
}

@media (hover: hover) {
  .back-btn:hover {
    background: var(--color-surface-hover);
  }
}

.endpoints-rail {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  flex-shrink: 0;
  padding: 2px 0;
}

.rail-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.rail-dot.origin {
  background: #2563eb;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.2);
}

.rail-dot.dest {
  background: #ef4444;
  box-shadow: 0 0 0 2px rgba(239, 68, 68, 0.2);
}

.rail-line {
  width: 0;
  height: 20px;
  border-left: 2px dotted var(--color-border-dark);
}

.endpoints-fields {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.endpoint-field {
  width: 100%;
  min-height: 34px;
  padding: 6px 11px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-border);
  display: flex;
  align-items: center;
  text-align: left;
  font-family: inherit;
  font-size: 0.84rem;
}

.origin-field {
  background: var(--color-bg);
  color: var(--color-text-secondary);
  font-weight: 500;
}

.dest-field {
  background: var(--color-surface);
  color: var(--color-text-main);
  font-weight: 700;
  cursor: pointer;
  transition: border-color 0.15s ease, background-color 0.15s ease;
}

@media (hover: hover) {
  .dest-field:hover {
    border-color: var(--color-border-dark);
    background: var(--color-surface-hover);
  }
}

.endpoint-text {
  width: 100%;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* Mode tabs */
.mode-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  border-top: 1px solid var(--color-border-subtle);
}

.mode-tab {
  position: relative;
  min-height: 42px;
  padding: 8px 10px;
  border: none;
  background: transparent;
  color: var(--color-text-muted);
  font-family: inherit;
  font-size: 0.8rem;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition: color 0.15s ease, background-color 0.15s ease;
}

.mode-tab + .mode-tab {
  border-left: 1px solid var(--color-border-subtle);
}

.mode-tab:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.mode-tab:active:not(:disabled) {
  background: var(--color-surface-hover);
}

.mode-tab.active {
  color: var(--color-text-main);
  font-weight: 700;
}

.mode-tab.active::after {
  content: '';
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: 0;
  height: 2.5px;
  border-radius: var(--radius-full);
  background: #2563eb;
}

.mode-time {
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  opacity: 0.85;
}

.mode-tab.active .mode-time {
  color: #2563eb;
  opacity: 1;
}

:global(:root[data-theme='dark']) .mode-tab.active::after {
  background: #60a5fa;
}

:global(:root[data-theme='dark']) .mode-tab.active .mode-time {
  color: #60a5fa;
}

.next-class-strip {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  border-top: 1px solid var(--color-border-subtle);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  font-size: 0.72rem;
  font-weight: 600;
}

.shrink-0 {
  flex-shrink: 0;
}
</style>
