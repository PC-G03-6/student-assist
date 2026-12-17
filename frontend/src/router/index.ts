import { createRouter, createWebHistory } from 'vue-router'
import ScheduleWireframeView from '../views/ScheduleWireframeView.vue'
import TransitWireframeView from '../views/TransitWireframeView.vue'
import SpotsView from '../views/SpotsView.vue'
import CommunityView from '../views/CommunityView.vue'
import ProfileView from '../views/ProfileView.vue'
import AuthView from '../views/AuthView.vue'
import { useAuthStore } from '../stores/authStore'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      redirect: '/schedule',
    },
    {
      path: '/schedule',
      name: 'schedule',
      component: ScheduleWireframeView,
    },
    {
      path: '/transit',
      name: 'transit',
      component: TransitWireframeView,
    },
    {
      path: '/spots',
      name: 'spots',
      component: SpotsView,
    },
    {
      path: '/connect',
      name: 'connect',
      component: CommunityView,
      meta: { requiresAuth: true },
    },
    {
      path: '/profile',
      name: 'profile',
      component: ProfileView,
    },
    {
      path: '/auth',
      name: 'auth',
      component: AuthView,
    },
    {
      path: '/login',
      redirect: '/auth?mode=login',
    },
    {
      path: '/register',
      redirect: '/auth?mode=register',
    },
  ],
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  if (!authStore.isInitialized) {
    await authStore.initialize()
  }

  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return {
      path: '/auth',
      query: { mode: 'login', redirect: to.fullPath },
    }
  }

  if (to.path === '/auth' && authStore.isAuthenticated) {
    return { path: '/profile' }
  }

  return true
})

export default router
