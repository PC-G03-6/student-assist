<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CalendarDays, Bus, Compass, Users, User } from 'lucide-vue-next'
import { useAuthStore } from '../../stores/authStore'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const navItems = computed(() => [
  { label: 'Orar', path: '/schedule', icon: CalendarDays },
  { label: 'Transport', path: '/transit', icon: Bus },
  { label: 'Locații', path: '/spots', icon: Compass },
  ...(authStore.isAuthenticated
    ? [{ label: 'Studenți', path: '/connect', icon: Users }]
    : []),
  { label: 'Profil', path: '/profile', icon: User },
])
</script>

<template>
  <div class="bottom-nav-wrapper">
    <div class="sidebar-brand">
      <span class="brand-title">Student Assist</span>
      <span class="brand-subtitle">UBB Cluj-Napoca</span>
    </div>
    <nav class="bottom-dock" aria-label="Navigație principală">
      <button
        v-for="item in navItems"
        :key="item.path"
        type="button"
        class="dock-tab"
        :class="{ active: route.path === item.path }"
        :aria-current="route.path === item.path ? 'page' : undefined"
        @click="router.push(item.path)"
      >
        <component
          :is="item.icon"
          class="tab-icon"
          :size="20"
          :stroke-width="route.path === item.path ? 2.3 : 1.8"
        />
        <span class="tab-label">{{ item.label }}</span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.bottom-nav-wrapper {
  position: fixed;
  bottom: 0;
  left: 0;
  right: 0;
  background-color: var(--color-surface);
  border-top: 1px solid var(--color-border);
  padding-bottom: var(--safe-bottom);
  z-index: 100;
}

.sidebar-brand {
  display: none;
}

.bottom-dock {
  width: 100%;
  max-width: 580px;
  margin: 0 auto;
  height: 60px;
  display: flex;
  align-items: stretch;
  padding: 0 4px;
}

.dock-tab {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  background: none;
  border: none;
  cursor: pointer;
  color: var(--color-text-muted);
  font-size: 0.68rem;
  font-weight: 500;
  transition:
    opacity 0.14s ease,
    color 0.18s ease;
  padding: 6px 2px;
}

.dock-tab:active {
  opacity: 0.65;
}

.tab-icon {
  flex-shrink: 0;
}

.tab-label {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (hover: hover) {
  .dock-tab:hover {
    color: var(--color-text-main);
  }
}

.dock-tab.active {
  color: var(--color-text-main);
  font-weight: 700;
}

@media (max-width: 380px) {
  .bottom-dock {
    height: 56px;
  }

  .dock-tab {
    font-size: 0.64rem;
    gap: 2px;
  }
}

@media (min-width: 900px) {
  .bottom-nav-wrapper {
    top: 0;
    bottom: 0;
    left: 0;
    right: auto;
    width: var(--sidebar-width);
    border-top: none;
    border-right: 1px solid var(--color-border);
    padding: 22px 12px 20px;
    display: flex;
    flex-direction: column;
    gap: 20px;
  }

  .sidebar-brand {
    display: flex;
    flex-direction: column;
    gap: 2px;
    padding: 0 10px 14px;
    border-bottom: 1px solid var(--color-border-subtle);
  }

  .brand-title {
    font-size: 1rem;
    font-weight: 800;
    letter-spacing: -0.02em;
    color: var(--color-text-main);
    line-height: 1.2;
  }

  .brand-subtitle {
    font-size: 0.72rem;
    font-weight: 500;
    color: var(--color-text-muted);
  }

  .bottom-dock {
    max-width: none;
    height: auto;
    flex-direction: column;
    align-items: stretch;
    gap: 4px;
    padding: 0;
  }

  .dock-tab {
    flex: none;
    flex-direction: row;
    justify-content: flex-start;
    gap: 11px;
    padding: 10px 12px;
    border-radius: var(--radius-sm);
    font-size: 0.88rem;
    font-weight: 600;
  }

  .dock-tab.active {
    background-color: var(--color-selected-bg);
    color: var(--color-text-main);
    font-weight: 700;
  }

  @media (hover: hover) {
    .dock-tab:hover:not(.active) {
      background-color: var(--color-surface-hover);
      color: var(--color-text-main);
    }
  }
}
</style>
