<script setup lang="ts" generic="T extends string | number = string">
import { computed, nextTick, onUnmounted, ref } from 'vue'
import { Check, ChevronDown } from 'lucide-vue-next'

export interface AppDropdownOption<V extends string | number = string> {
  value: V
  label: string
}

const props = withDefaults(
  defineProps<{
    modelValue: T
    options: AppDropdownOption<T>[]
    placeholder?: string
    displayLabel?: string
    active?: boolean
    disabled?: boolean
    variant?: 'default' | 'inline'
    align?: 'left' | 'right'
    id?: string
    ariaLabel?: string
  }>(),
  {
    placeholder: 'Selectează...',
    displayLabel: undefined,
    active: false,
    disabled: false,
    variant: 'default',
    align: 'left',
    id: undefined,
    ariaLabel: undefined,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: T]
  change: [value: T]
}>()

const isOpen = ref(false)
const triggerRef = ref<HTMLButtonElement | null>(null)
const menuRef = ref<HTMLDivElement | null>(null)
const menuStyle = ref<Record<string, string>>({})

const selectedOption = computed(() =>
  props.options.find((opt) => opt.value === props.modelValue) ?? null,
)

const resolvedLabel = computed(() => {
  if (props.displayLabel !== undefined) return props.displayLabel
  if (selectedOption.value) return selectedOption.value.label
  return props.placeholder
})

function updatePosition() {
  const trigger = triggerRef.value
  if (!trigger) return

  const rect = trigger.getBoundingClientRect()
  const vw = window.innerWidth
  const vh = window.innerHeight
  const margin = 12
  const gap = 6
  const maxMenuHeight = 260

  const spaceBelow = vh - rect.bottom - margin - gap
  const spaceAbove = rect.top - margin - gap
  const openUp = spaceBelow < 180 && spaceAbove > spaceBelow
  const availableHeight = Math.max(120, Math.min(maxMenuHeight, openUp ? spaceAbove : spaceBelow))

  const minWidth = Math.min(rect.width, vw - margin * 2)
  const maxWidth = vw - margin * 2

  const style: Record<string, string> = {
    position: 'fixed',
    zIndex: '1500',
    minWidth: `${minWidth}px`,
    maxWidth: `${maxWidth}px`,
    maxHeight: `${availableHeight}px`,
  }

  if (props.align === 'right') {
    const right = Math.max(margin, vw - rect.right)
    style.right = `${right}px`
  } else {
    const maxLeft = Math.max(margin, vw - margin - minWidth)
    const left = Math.min(Math.max(margin, rect.left), maxLeft)
    style.left = `${left}px`
  }

  if (openUp) {
    style.bottom = `${Math.max(margin, vh - rect.top + gap)}px`
  } else {
    style.top = `${Math.min(vh - margin, rect.bottom + gap)}px`
  }

  menuStyle.value = style
}

function handleDocumentPointerDown(event: PointerEvent) {
  const target = event.target as Node | null
  if (!target) return
  if (triggerRef.value?.contains(target) || menuRef.value?.contains(target)) return
  close()
}

function handleDocumentKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    close()
    triggerRef.value?.focus()
  }
}

function handleWindowScroll(event: Event) {
  const target = event.target as Node | null
  if (target && menuRef.value?.contains(target)) return
  close()
}

function handleWindowResize() {
  close()
}

function attachListeners() {
  document.addEventListener('pointerdown', handleDocumentPointerDown)
  document.addEventListener('keydown', handleDocumentKeyDown)
  window.addEventListener('scroll', handleWindowScroll, true)
  window.addEventListener('resize', handleWindowResize)
}

function detachListeners() {
  document.removeEventListener('pointerdown', handleDocumentPointerDown)
  document.removeEventListener('keydown', handleDocumentKeyDown)
  window.removeEventListener('scroll', handleWindowScroll, true)
  window.removeEventListener('resize', handleWindowResize)
}

function open() {
  if (props.disabled) return
  updatePosition()
  isOpen.value = true
  attachListeners()
  nextTick(() => {
    updatePosition()
    const selectedEl = menuRef.value?.querySelector('.dropdown-option.selected')
    if (selectedEl instanceof HTMLElement) {
      selectedEl.scrollIntoView({ block: 'nearest' })
    }
  })
}

function close() {
  if (!isOpen.value) return
  isOpen.value = false
  detachListeners()
}

function toggle() {
  if (isOpen.value) {
    close()
  } else {
    open()
  }
}

function selectOption(opt: AppDropdownOption<T>) {
  emit('update:modelValue', opt.value)
  emit('change', opt.value)
  close()
}

onUnmounted(() => {
  detachListeners()
})
</script>

<template>
  <button
    :id="id"
    ref="triggerRef"
    type="button"
    class="dropdown-trigger"
    :class="[`variant-${variant}`, { active: isOpen || active, 'is-disabled': disabled }]"
    :disabled="disabled"
    :aria-expanded="isOpen"
    aria-haspopup="listbox"
    :aria-label="ariaLabel"
    @click="toggle"
  >
    <slot name="icon" />
    <span class="trigger-label">{{ resolvedLabel }}</span>
    <ChevronDown
      :size="15"
      :stroke-width="2.2"
      class="trigger-chevron"
      :class="{ open: isOpen }"
    />
  </button>

  <Teleport to="body">
    <div
      v-if="isOpen"
      ref="menuRef"
      class="dropdown-menu"
      :style="menuStyle"
      role="listbox"
    >
      <button
        v-for="opt in options"
        :key="String(opt.value)"
        type="button"
        role="option"
        class="dropdown-option"
        :class="{ selected: opt.value === modelValue }"
        :aria-selected="opt.value === modelValue"
        @click="selectOption(opt)"
      >
        <span class="option-label">{{ opt.label }}</span>
        <Check v-if="opt.value === modelValue" :size="15" :stroke-width="2.4" class="option-check" />
      </button>
    </div>
  </Teleport>
</template>

<style scoped>
.dropdown-trigger {
  width: 100%;
  min-height: 40px;
  padding: 8px 12px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.84rem;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 7px;
  cursor: pointer;
  box-shadow: var(--shadow-subtle);
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.dropdown-trigger:active:not(:disabled) {
  transform: scale(0.98);
}

@media (hover: hover) {
  .dropdown-trigger.variant-default:hover:not(:disabled) {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.dropdown-trigger.variant-default.active {
  border-color: var(--color-border-dark);
  color: var(--color-text-main);
  background: var(--color-surface-hover);
}

/* Variant inline pentru randurile din carduri grupate (ex: wizard orar) */
.dropdown-trigger.variant-inline {
  min-height: 34px;
  padding: 4px 0;
  border: none;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
  color: var(--color-text-main);
  font-size: 0.94rem;
  font-weight: 600;
}

.dropdown-trigger.variant-inline:active:not(:disabled) {
  transform: none;
  opacity: 0.78;
}

.dropdown-trigger.is-disabled,
.dropdown-trigger:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.trigger-label {
  flex: 1;
  min-width: 0;
  text-align: left;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.trigger-chevron {
  color: var(--color-text-muted);
  flex-shrink: 0;
  transition: transform 0.18s ease;
}

.trigger-chevron.open {
  transform: rotate(180deg);
}

.dropdown-menu {
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-floating);
  padding: 5px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.dropdown-option {
  width: 100%;
  min-height: 38px;
  padding: 8px 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.84rem;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  cursor: pointer;
  text-align: left;
  flex-shrink: 0;
  transition: background-color 0.14s ease, color 0.14s ease;
}

.option-label {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.option-check {
  flex-shrink: 0;
}

@media (hover: hover) {
  .dropdown-option:hover:not(.selected) {
    background: var(--color-surface-hover);
    color: var(--color-text-main);
  }
}

.dropdown-option.selected {
  background: var(--color-selected-bg);
  color: var(--color-text-main);
  font-weight: 700;
}

@media (max-width: 600px) {
  .dropdown-trigger.variant-default,
  .dropdown-option {
    min-height: 42px;
  }
}
</style>
