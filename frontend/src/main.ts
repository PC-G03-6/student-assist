import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { useThemeStore } from './stores/themeStore'
import '@fontsource-variable/manrope'
import './assets/styles/theme.css'

const app = createApp(App)

app.use(createPinia())
useThemeStore().init()
app.use(router)

app.mount('#app')
