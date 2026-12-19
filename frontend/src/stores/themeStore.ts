import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'

export type ThemePreference = 'system' | 'light' | 'dark'
export type ResolvedTheme = 'light' | 'dark'

const STORAGE_KEY = 'student-assist-theme'
const DARK_QUERY = '(prefers-color-scheme: dark)'

function readStoredPreference(): ThemePreference {
  if (typeof window === 'undefined') return 'system'
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (raw === 'light' || raw === 'dark' || raw === 'system') return raw
  } catch {
    // Ignore storage access errors
  }
  return 'system'
}

function readSystemTheme(): ResolvedTheme {
  if (typeof window === 'undefined' || !window.matchMedia) return 'light'
  return window.matchMedia(DARK_QUERY).matches ? 'dark' : 'light'
}

export const useThemeStore = defineStore('theme', () => {
  const preference = ref<ThemePreference>(readStoredPreference())
  const systemTheme = ref<ResolvedTheme>(readSystemTheme())
  let initialized = false

  const resolvedTheme = computed<ResolvedTheme>(() =>
    preference.value === 'system' ? systemTheme.value : preference.value,
  )

  const isDark = computed(() => resolvedTheme.value === 'dark')

  function applyTheme(theme: ResolvedTheme) {
    if (typeof document === 'undefined') return
    document.documentElement.dataset.theme = theme
    document.documentElement.style.colorScheme = theme
    const meta = document.querySelector('meta[name="theme-color"]')
    if (meta) {
      meta.setAttribute('content', theme === 'dark' ? '#000000' : '#f8fafc')
    }
  }

  function init() {
    if (initialized || typeof window === 'undefined') return
    initialized = true

    if (window.matchMedia) {
      const mql = window.matchMedia(DARK_QUERY)
      systemTheme.value = mql.matches ? 'dark' : 'light'
      const onChange = (event: MediaQueryListEvent) => {
        systemTheme.value = event.matches ? 'dark' : 'light'
      }
      if (typeof mql.addEventListener === 'function') {
        mql.addEventListener('change', onChange)
      } else if (typeof mql.addListener === 'function') {
        mql.addListener(onChange)
      }
    }

    watch(
      resolvedTheme,
      (theme) => {
        applyTheme(theme)
      },
      { immediate: true },
    )
  }

  function setPreference(next: ThemePreference) {
    preference.value = next
    try {
      window.localStorage.setItem(STORAGE_KEY, next)
    } catch {
      // Ignore storage access errors
    }
    applyTheme(resolvedTheme.value)
  }

  return {
    preference,
    systemTheme,
    resolvedTheme,
    isDark,
    init,
    setPreference,
  }
})
