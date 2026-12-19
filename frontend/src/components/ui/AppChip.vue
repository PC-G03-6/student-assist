<script setup lang="ts">
// Pastila de filtru / selectie (zile, linii de autobuz etc.)
defineProps<{
  active?: boolean
  size?: 'sm' | 'md'
}>()
</script>

<template>
  <button
    type="button"
    class="app-chip"
    :class="[{ active }, `size-${size || 'md'}`]"
    :aria-pressed="active ? 'true' : 'false'"
  >
    <slot />
  </button>
</template>

<style scoped>
.app-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 36px;
  padding: 7px 15px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  font-size: 0.83rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  user-select: none;
  transition:
    transform 0.14s cubic-bezier(0.16, 1, 0.3, 1),
    background-color 0.18s ease,
    border-color 0.18s ease,
    color 0.18s ease,
    box-shadow 0.18s ease;
  box-shadow: var(--shadow-subtle);
}

.app-chip.size-sm {
  min-height: 34px;
  padding: 6px 13px;
  font-size: 0.78rem;
}

.app-chip:active {
  transform: scale(0.96);
}

@media (hover: hover) {
  .app-chip:hover:not(.active) {
    background: var(--color-bg);
    color: var(--color-text-main);
    border-color: var(--color-border-dark);
  }
}

.app-chip.active {
  background: var(--color-primary);
  color: var(--color-text-inverse);
  border-color: var(--color-primary);
  font-weight: 700;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.16);
}

@media (max-width: 600px) {
  .app-chip {
    min-height: 36px;
    padding: 7px 14px;
    font-size: 0.82rem;
  }

  .app-chip.size-sm {
    min-height: 34px;
    padding: 5px 12px;
    font-size: 0.77rem;
  }
}
</style>
