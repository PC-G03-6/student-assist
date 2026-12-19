<script setup lang="ts">
// Comutator compact intre 2-4 optiuni (ex: Toate / S1 / S2)
defineProps<{
  options: { value: string; label: string }[]
  fullWidth?: boolean
  mobileFullWidth?: boolean
}>()

const model = defineModel<string>({ required: true })
</script>

<template>
  <div
    class="segmented"
    :class="{
      'is-full-width': fullWidth,
      'is-mobile-full-width': mobileFullWidth,
    }"
    role="radiogroup"
  >
    <button
      v-for="opt in options"
      :key="opt.value"
      type="button"
      role="radio"
      class="seg-btn"
      :class="{ active: model === opt.value }"
      :aria-checked="model === opt.value ? 'true' : 'false'"
      @click="model = opt.value"
    >
      {{ opt.label }}
    </button>
  </div>
</template>

<style scoped>
.segmented {
  display: inline-flex;
  background-color: var(--color-track-bg);
  padding: 3px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  gap: 3px;
  flex-shrink: 0;
}

.segmented.is-full-width {
  display: flex;
  width: 100%;
}

.segmented.is-full-width .seg-btn {
  flex: 1;
  text-align: center;
}

.seg-btn {
  background: none;
  border: none;
  min-height: 34px;
  padding: 6px 12px;
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  cursor: pointer;
  border-radius: calc(var(--radius-md) - 3px);
  white-space: nowrap;
  transition:
    transform 0.14s cubic-bezier(0.16, 1, 0.3, 1),
    background-color 0.2s ease,
    color 0.2s ease,
    box-shadow 0.2s ease;
}

.seg-btn:active {
  transform: scale(0.97);
}

@media (hover: hover) {
  .seg-btn:hover:not(.active) {
    color: var(--color-text-main);
  }
}

.seg-btn.active {
  background: var(--color-surface);
  color: var(--color-text-main);
  font-weight: 700;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.1);
}

@media (max-width: 600px) {
  .segmented.is-mobile-full-width {
    display: flex;
    width: 100%;
  }

  .segmented.is-mobile-full-width .seg-btn {
    flex: 1;
    text-align: center;
  }

  .seg-btn {
    min-height: 36px;
    font-size: 0.82rem;
  }
}
</style>
