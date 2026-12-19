<script setup lang="ts">
defineProps<{
  variant?: 'primary' | 'secondary' | 'outline'
  size?: 'sm' | 'md' | 'lg'
  block?: boolean
  active?: boolean
}>()
</script>

<template>
  <button
    type="button"
    class="app-btn"
    :class="[
      variant || 'primary',
      `size-${size || 'md'}`,
      { 'is-active': active, 'is-block': block },
    ]"
  >
    <slot />
  </button>
</template>

<style scoped>
.app-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-weight: 600;
  border-radius: var(--radius-full);
  border: 1px solid transparent;
  cursor: pointer;
  transition:
    transform 0.14s cubic-bezier(0.16, 1, 0.3, 1),
    background-color 0.2s ease,
    border-color 0.2s ease,
    color 0.2s ease,
    box-shadow 0.2s ease;
  letter-spacing: -0.01em;
  white-space: nowrap;
  user-select: none;
}

.app-btn:active:not(:disabled) {
  transform: scale(0.97);
}

.app-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  box-shadow: none;
}

/* Marimi */
.size-sm {
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.8rem;
}

.size-md {
  min-height: 42px;
  padding: 9px 18px;
  font-size: 0.86rem;
}

.size-lg {
  min-height: 48px;
  padding: 12px 22px;
  font-size: 0.92rem;
}

.is-block {
  width: 100%;
}

/* Primar: actiunea principala a unui ecran (ex: Salveaza grupa) */
.primary {
  background-color: var(--color-primary);
  color: var(--color-text-inverse);
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.12);
}

/* Secundar */
.secondary {
  background-color: var(--color-surface);
  color: var(--color-text-muted);
  border-color: var(--color-border);
  box-shadow: var(--shadow-subtle);
}
.secondary.is-active {
  background-color: var(--color-selected-bg);
  color: var(--color-text-main);
  border-color: var(--color-selected-border);
  font-weight: 700;
  box-shadow: none;
}

/* Contur */
.outline {
  background-color: transparent;
  color: var(--color-text-main);
  border-color: var(--color-border-dark);
}

@media (hover: hover) {
  .primary:hover:not(:disabled) {
    background-color: var(--color-primary-light);
  }
  .secondary:hover:not(:disabled):not(.is-active) {
    background-color: var(--color-bg);
    color: var(--color-text-main);
    border-color: var(--color-border-dark);
  }
  .outline:hover:not(:disabled) {
    background-color: var(--color-surface-hover);
  }
}

@media (max-width: 600px) {
  .size-sm {
    min-height: 38px;
    padding: 7px 14px;
  }

  .size-md {
    min-height: 44px;
    padding: 10px 18px;
  }
}
</style>
