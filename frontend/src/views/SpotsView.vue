<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowUpDown,
  Bookmark,
  Compass,
  MapPin,
  MessageSquare,
  Navigation,
  Plus,
  Search,
  Send,
  SlidersHorizontal,
  ThumbsUp,
  X,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppDropdown from '../components/ui/AppDropdown.vue'
import { CLUJ_ZONES, SPOT_TAG_OPTIONS } from '../constants/uiOptions'
import { useAuthStore } from '../stores/authStore'
import { useCommunityStore } from '../stores/communityStore'
import { useSpotsStore } from '../stores/spotsStore'
import type { SpotCategory, SpotPriceLevel } from '../types/community'

const router = useRouter()
const authStore = useAuthStore()
const spotsStore = useSpotsStore()
const communityStore = useCommunityStore()

const searchQuery = ref('')
const selectedCategory = ref<'all' | SpotCategory>('all')
const sortMode = ref<'popular' | 'new' | 'saved'>('popular')

const categoryFilters: { value: 'all' | SpotCategory; label: string }[] = [
  { value: 'all', label: 'Toate' },
  { value: 'cafe', label: 'Cafenele' },
  { value: 'pub', label: 'Pub & Bar' },
  { value: 'food', label: 'Mâncare' },
  { value: 'study', label: 'Studiu' },
  { value: 'chill', label: 'Relaxare' },
]

const addCategoryOptions: { value: SpotCategory; label: string }[] = [
  { value: 'cafe', label: 'Cafenea' },
  { value: 'pub', label: 'Pub & Bar' },
  { value: 'food', label: 'Mâncare' },
  { value: 'study', label: 'Studiu' },
  { value: 'chill', label: 'Relaxare' },
]

const priceLevelOptions: { value: SpotPriceLevel; label: string }[] = [
  { value: 'Gratis', label: 'Gratis' },
  { value: '$', label: '$ (Accesibil)' },
  { value: '$$', label: '$$ (Mediu)' },
  { value: '$$$', label: '$$$ (Premium)' },
]

const zoneOptions = CLUJ_ZONES.map((z) => ({ value: z.id, label: z.label }))

const sortOptions: { value: 'popular' | 'new' | 'saved'; label: string }[] = [
  { value: 'popular', label: 'Populare' },
  { value: 'new', label: 'Noi' },
  { value: 'saved', label: 'Salvate' },
]

const activeCategoryLabel = computed(
  () => categoryFilters.find((c) => c.value === selectedCategory.value)?.label ?? 'Toate',
)

const filteredSpots = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const list = spotsStore.spots.filter((spot) => {
    if (selectedCategory.value !== 'all' && spot.category !== selectedCategory.value) {
      return false
    }
    if (sortMode.value === 'saved' && !spot.saved) {
      return false
    }
    if (!q) return true
    return (
      spot.name.toLowerCase().includes(q) ||
      spot.neighborhood.toLowerCase().includes(q) ||
      spot.address.toLowerCase().includes(q) ||
      spot.description.toLowerCase().includes(q) ||
      spot.tags.some((t) => t.toLowerCase().includes(q))
    )
  })

  return [...list].sort((a, b) => {
    if (sortMode.value === 'new') {
      return b.createdAt.localeCompare(a.createdAt)
    }
    return b.upvotes - a.upvotes
  })
})

const summaryText = computed(() => {
  const n = filteredSpots.value.length
  if (n === 0) return 'nicio locație'
  return n === 1 ? '1 locație recomandată' : `${n} locații recomandate`
})

// Comentarii expandabile per card
const expandedComments = ref<Record<string, boolean>>({})
const commentDrafts = ref<Record<string, string>>({})

function toggleComments(spotId: string) {
  expandedComments.value[spotId] = !expandedComments.value[spotId]
}

async function submitComment(spotId: string) {
  if (!authStore.isAuthenticated) {
    actionError.value = 'Autentifică-te pentru a lăsa un comentariu.'
    return
  }
  const text = commentDrafts.value[spotId] ?? ''
  if (!text.trim()) return
  try {
    await spotsStore.addComment(
      spotId,
      text,
      authStore.user?.name || communityStore.myProfile?.name || 'Student UBB',
      authStore.user?.facultyLabel || communityStore.myProfile?.facultyLabel || 'UBB',
    )
    commentDrafts.value[spotId] = ''
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Nu s-a putut adăuga comentariul.'
  }
}

const actionError = ref('')
const isSubmittingSpot = ref(false)

async function handleToggleUpvote(id: string) {
  if (!authStore.isAuthenticated) {
    actionError.value = 'Autentifică-te pentru a vota sau salva locații.'
    return
  }
  actionError.value = ''
  try {
    await spotsStore.toggleUpvote(id)
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Eroare la vot.'
  }
}

async function handleToggleSave(id: string) {
  if (!authStore.isAuthenticated) {
    actionError.value = 'Autentifică-te pentru a vota sau salva locații.'
    return
  }
  actionError.value = ''
  try {
    await spotsStore.toggleSave(id)
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Eroare la salvare.'
  }
}

onMounted(() => {
  spotsStore.fetchSpots()
  if (authStore.isAuthenticated) {
    communityStore.ensureLoaded().catch(() => {})
  }
})

function routeToSpot(spotId: string) {
  router.push({
    path: '/transit',
    query: { spotId },
  })
}

// Modala Recomanda o locatie
const showAddModal = ref(false)
const formError = ref('')
const addForm = reactive({
  name: '',
  category: 'cafe' as SpotCategory,
  zoneId: CLUJ_ZONES[0]?.id ?? 'centru',
  address: '',
  priceLevel: '$$' as SpotPriceLevel,
  description: '',
  studentTip: '',
  tags: ['Wi-Fi bun'] as string[],
})

function toggleFormTag(tag: string) {
  if (addForm.tags.includes(tag)) {
    addForm.tags = addForm.tags.filter((t) => t !== tag)
  } else {
    addForm.tags = [...addForm.tags, tag]
  }
}

function handleAddModalKeyDown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  if (document.querySelector('.dropdown-menu')) return
  showAddModal.value = false
}

watch(showAddModal, (isOpen) => {
  if (isOpen) {
    document.addEventListener('keydown', handleAddModalKeyDown)
  } else {
    document.removeEventListener('keydown', handleAddModalKeyDown)
  }
})

onUnmounted(() => {
  document.removeEventListener('keydown', handleAddModalKeyDown)
})

function openAddModal() {
  formError.value = ''
  showAddModal.value = true
}

async function submitSpot() {
  if (!addForm.name.trim()) {
    formError.value = 'Introdu numele locației.'
    return
  }
  if (!addForm.address.trim()) {
    formError.value = 'Introdu adresa aproximativă.'
    return
  }
  if (!addForm.description.trim()) {
    formError.value = 'Scrie o scurtă descriere pentru colegi.'
    return
  }

  const zone = CLUJ_ZONES.find((z) => z.id === addForm.zoneId) ?? CLUJ_ZONES[0]!
  isSubmittingSpot.value = true
  formError.value = ''
  try {
    await spotsStore.addSpot({
      name: addForm.name,
      category: addForm.category,
      neighborhood: zone.label,
      address: addForm.address,
      latitude: zone.latitude,
      longitude: zone.longitude,
      priceLevel: addForm.priceLevel,
      description: addForm.description,
      studentTip: addForm.studentTip,
      tags: addForm.tags,
      recommendedBy: authStore.user?.name || communityStore.myProfile?.name || 'Student UBB',
      recommendedFaculty:
        authStore.user?.facultyLabel || communityStore.myProfile?.facultyLabel || 'UBB',
    })

    addForm.name = ''
    addForm.address = ''
    addForm.description = ''
    addForm.studentTip = ''
    addForm.tags = ['Wi-Fi bun']
    selectedCategory.value = 'all'
    sortMode.value = 'new'
    showAddModal.value = false
  } catch (err) {
    formError.value = err instanceof Error ? err.message : 'Nu s-a putut publica locatia.'
  } finally {
    isSubmittingSpot.value = false
  }
}
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div class="header-top">
        <div>
          <h1 class="main-title">Locații studenți</h1>
          <p class="subtitle">Recomandate de colegi din Cluj-Napoca</p>
        </div>
        <AppButton
          v-if="authStore.isAuthenticated"
          variant="primary"
          size="sm"
          @click="openAddModal"
        >
          <Plus :size="15" :stroke-width="2.5" />
          <span>Recomandă</span>
        </AppButton>
      </div>

      <div class="controls-stack">
        <div class="search-shell">
          <Search :size="16" :stroke-width="2.2" class="muted-icon" />
          <input
            v-model="searchQuery"
            type="text"
            class="search-input"
            placeholder="Caută cafenea, zonă, tag (ex: Wi-Fi, board games)..."
          />
          <button
            v-if="searchQuery"
            type="button"
            class="clear-btn"
            aria-label="Șterge căutarea"
            @click="searchQuery = ''"
          >
            <X :size="14" />
          </button>
        </div>

        <div class="dropdown-bar">
          <AppDropdown
            v-model="selectedCategory"
            :options="categoryFilters"
            :display-label="selectedCategory === 'all' ? 'Filtrează' : activeCategoryLabel"
            :active="selectedCategory !== 'all'"
            align="left"
            aria-label="Filtrează după categorie"
          >
            <template #icon>
              <SlidersHorizontal :size="14" :stroke-width="2.2" />
            </template>
          </AppDropdown>

          <AppDropdown
            v-model="sortMode"
            :options="sortOptions"
            :active="sortMode !== 'popular'"
            align="right"
            aria-label="Sortează locațiile"
          >
            <template #icon>
              <ArrowUpDown :size="14" :stroke-width="2.2" />
            </template>
          </AppDropdown>
        </div>
      </div>
    </header>

    <div class="list-summary">
      <span>{{ summaryText }}</span>
      <span v-if="actionError" class="inline-error">{{ actionError }}</span>
    </div>

    <div v-if="spotsStore.isLoading && spotsStore.spots.length === 0" class="empty-plain">
      <Compass :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Se încarcă locațiile...</p>
      <p class="empty-text">Preluăm recomandările studenților din backend.</p>
    </div>

    <div v-else-if="spotsStore.error && spotsStore.spots.length === 0" class="empty-plain">
      <Compass :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Nu am putut încărca locațiile</p>
      <p class="empty-text">{{ spotsStore.error }}</p>
      <AppButton variant="primary" size="sm" class="empty-action-btn" @click="spotsStore.fetchSpots(true)">
        Reîncearcă
      </AppButton>
    </div>

    <div v-else-if="filteredSpots.length" class="spots-list">
      <AppCard
        v-for="spot in filteredSpots"
        :key="spot.id"
        hoverable
        class="spot-card"
        :class="`spot-cat-${spot.category}`"
      >
        <div class="spot-top-row">
          <div class="badges-group">
            <span class="category-badge" :class="`cat-${spot.category}`">
              {{ spot.categoryLabel }}
            </span>
            <AppBadge variant="neutral">{{ spot.priceLevel }}</AppBadge>
          </div>

          <button
            type="button"
            class="bookmark-btn"
            :class="{ saved: spot.saved }"
            :title="spot.saved ? 'Elimină din salvate' : 'Salvează locația'"
            :aria-label="spot.saved ? 'Elimină din salvate' : 'Salvează locația'"
            @click="handleToggleSave(spot.id)"
          >
            <Bookmark :size="16" :stroke-width="2.2" :fill="spot.saved ? 'currentColor' : 'none'" />
          </button>
        </div>

        <h2 class="spot-title">{{ spot.name }}</h2>
        <p class="spot-location">
          <MapPin :size="13" :stroke-width="2.2" class="muted-icon" />
          <span>{{ spot.neighborhood }} • {{ spot.address }}</span>
        </p>

        <p class="spot-desc">{{ spot.description }}</p>

        <p v-if="spot.studentTip" class="spot-note">
          <strong>Notă:</strong> {{ spot.studentTip }}
        </p>

        <div v-if="spot.tags.length" class="tags-row">
          <span v-for="tag in spot.tags" :key="tag" class="tag-pill">{{ tag }}</span>
        </div>

        <div class="spot-footer">
          <span class="author-text">
            De <strong>{{ spot.recommendedBy }}</strong> ({{ spot.recommendedFaculty }})
          </span>

          <div class="footer-actions">
            <button
              type="button"
              class="action-pill"
              :class="{ active: spot.upvotedByMe }"
              @click="handleToggleUpvote(spot.id)"
            >
              <ThumbsUp :size="14" :stroke-width="2.2" />
              <span>{{ spot.upvotes }}</span>
            </button>

            <button
              type="button"
              class="action-pill"
              :class="{ active: expandedComments[spot.id] }"
              @click="toggleComments(spot.id)"
            >
              <MessageSquare :size="14" :stroke-width="2.2" />
              <span>{{ spot.comments.length }}</span>
            </button>

            <button
              type="button"
              class="route-pill-btn"
              @click="routeToSpot(spot.id)"
            >
              <Navigation :size="13" :stroke-width="2.3" />
              <span>Cum ajung</span>
            </button>
          </div>
        </div>

        <!-- Sectiune comentarii -->
        <div v-if="expandedComments[spot.id]" class="comments-panel">
          <div v-if="spot.comments.length" class="comments-list">
            <div v-for="comment in spot.comments" :key="comment.id" class="comment-item">
              <div class="comment-meta">
                <strong>{{ comment.author }}</strong>
                <span>{{ comment.faculty }} • {{ comment.createdAt }}</span>
              </div>
              <p class="comment-text">{{ comment.text }}</p>
            </div>
          </div>
          <p v-else class="no-comments">Fii primul care lasa o parere pentru colegi.</p>

          <form v-if="authStore.isAuthenticated" class="comment-form" @submit.prevent="submitComment(spot.id)">
            <input
              v-model="commentDrafts[spot.id]"
              type="text"
              class="comment-input"
              placeholder="Adauga un pont sau o parere..."
            />
            <button type="submit" class="comment-send-btn" aria-label="Trimite comentariu">
              <Send :size="14" :stroke-width="2.3" />
            </button>
          </form>
          <p v-else class="auth-comment-hint">
            <button
              type="button"
              class="inline-auth-link"
              @click="router.push({ path: '/auth', query: { mode: 'login', redirect: '/spots' } })"
            >
              Autentifica-te
            </button>
            pentru a lasa un comentariu.
          </p>
        </div>
      </AppCard>
    </div>

    <div v-else class="empty-plain">
      <Compass :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Nicio locație găsită</p>
      <p class="empty-text">
        Încearcă alt filtru sau recomandă chiar tu un loc fain pentru studenți.
      </p>
    </div>

    <!-- Modala Recomanda locatie -->
    <Teleport to="body">
      <div
        v-if="authStore.isAuthenticated && showAddModal"
        class="modal-backdrop"
        role="dialog"
        aria-modal="true"
        aria-label="Recomandă o locație"
        @click.self="showAddModal = false"
      >
        <div class="modal-sheet">
          <div class="sheet-handle" aria-hidden="true" />
          <div class="modal-header">
            <div>
              <h2 class="modal-title">Recomandă o locație</h2>
              <p class="modal-sub">Ajută alți studenți să descopere locuri bune în Cluj.</p>
            </div>
            <button
              type="button"
              class="modal-close-btn"
              aria-label="Închide"
              @click="showAddModal = false"
            >
              <X :size="18" />
            </button>
          </div>

          <form class="spot-form" @submit.prevent="submitSpot">
            <div class="form-field">
              <label class="field-label" for="spot-name">Nume locație *</label>
              <input
                id="spot-name"
                v-model="addForm.name"
                type="text"
                class="text-input"
                placeholder="ex: Tucano Coffee, Shadow Pub..."
              />
            </div>

            <div class="form-row-2">
              <div class="form-field">
                <label class="field-label" for="spot-cat">Categorie</label>
                <AppDropdown
                  id="spot-cat"
                  v-model="addForm.category"
                  :options="addCategoryOptions"
                />
              </div>
              <div class="form-field">
                <label class="field-label" for="spot-price">Buget</label>
                <AppDropdown
                  id="spot-price"
                  v-model="addForm.priceLevel"
                  :options="priceLevelOptions"
                />
              </div>
            </div>

            <div class="form-row-2">
              <div class="form-field">
                <label class="field-label" for="spot-zone">Zonă Cluj</label>
                <AppDropdown
                  id="spot-zone"
                  v-model="addForm.zoneId"
                  :options="zoneOptions"
                />
              </div>
              <div class="form-field">
                <label class="field-label" for="spot-addr">Adresă *</label>
                <input
                  id="spot-addr"
                  v-model="addForm.address"
                  type="text"
                  class="text-input"
                  placeholder="ex: Str. Eroilor 12"
                />
              </div>
            </div>

            <div class="form-field">
              <label class="field-label" for="spot-desc">De ce îl recomanzi? *</label>
              <textarea
                id="spot-desc"
                v-model="addForm.description"
                rows="2"
                class="text-input textarea-input"
                placeholder="Atmosferă, prețuri, cât de aglomerat este..."
              />
            </div>

            <div class="form-field">
              <label class="field-label" for="spot-tip">Pont student (opțional)</label>
              <input
                id="spot-tip"
                v-model="addForm.studentTip"
                type="text"
                class="text-input"
                placeholder="ex: Reducere 15% cu carnetul UBB"
              />
            </div>

            <div class="form-field">
              <span class="field-label">Tag-uri utile</span>
              <div class="modal-tags">
                <AppChip
                  v-for="tag in SPOT_TAG_OPTIONS"
                  :key="tag"
                  :active="addForm.tags.includes(tag)"
                  size="sm"
                  @click="toggleFormTag(tag)"
                >
                  {{ tag }}
                </AppChip>
              </div>
            </div>

            <p v-if="formError" class="form-error">{{ formError }}</p>

            <div class="modal-actions">
              <AppButton variant="secondary" @click="showAddModal = false">Anulează</AppButton>
              <AppButton variant="primary" type="submit">Publică recomandarea</AppButton>
            </div>
          </form>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 18px 16px;
  padding-bottom: calc(104px + var(--safe-bottom));
}

.page-header {
  margin-bottom: 12px;
}

.header-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.main-title {
  font-size: 1.35rem;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--color-text-main);
  line-height: 1.2;
}

.subtitle {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  margin-top: 2px;
  font-weight: 500;
}

.compact-btn {
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.8rem;
}

.controls-stack {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}

.search-shell {
  width: 100%;
  min-height: 40px;
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  padding: 6px 10px 6px 12px;
  box-shadow: var(--shadow-subtle);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.search-shell:focus-within {
  border-color: var(--color-border-dark);
  box-shadow: 0 0 0 2px var(--color-selected-bg);
}

.search-input {
  flex: 1;
  border: none;
  background: none;
  outline: none;
  font-size: 0.82rem;
  color: var(--color-text-main);
  min-width: 0;
}

.clear-btn {
  width: 30px;
  height: 30px;
  border: none;
  background: none;
  color: var(--color-text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-full);
  flex-shrink: 0;
}

.dropdown-bar {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.list-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: 0.78rem;
  color: var(--color-text-muted);
  font-weight: 600;
  margin-bottom: 10px;
  padding: 0 2px;
}

.inline-error {
  color: var(--badge-lab-text);
  font-weight: 700;
}

.auth-comment-hint {
  font-size: 0.75rem;
  color: var(--color-text-muted);
}

.inline-auth-link {
  border: none;
  background: none;
  padding: 0;
  font-family: inherit;
  font-size: inherit;
  font-weight: 700;
  color: var(--badge-social-text);
  cursor: pointer;
  text-decoration: underline;
}

.spots-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.spot-card {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 14px 16px;
}

.spot-card.spot-cat-cafe {
  border-left: 3px solid var(--spot-cafe-accent);
}

.spot-card.spot-cat-pub {
  border-left: 3px solid var(--spot-pub-accent);
}

.spot-card.spot-cat-food {
  border-left: 3px solid var(--spot-food-accent);
}

.spot-card.spot-cat-study {
  border-left: 3px solid var(--spot-study-accent);
}

.spot-card.spot-cat-chill {
  border-left: 3px solid var(--spot-chill-accent);
}

.category-badge {
  display: inline-flex;
  align-items: center;
  padding: 4px 10px;
  border-radius: var(--radius-full);
  font-size: 0.75rem;
  font-weight: 600;
  line-height: 1;
  letter-spacing: -0.01em;
  border: 1px solid transparent;
  white-space: nowrap;
}

.category-badge.cat-cafe {
  background-color: var(--spot-cafe-bg);
  color: var(--spot-cafe-text);
  border-color: var(--spot-cafe-border);
}

.category-badge.cat-pub {
  background-color: var(--spot-pub-bg);
  color: var(--spot-pub-text);
  border-color: var(--spot-pub-border);
}

.category-badge.cat-food {
  background-color: var(--spot-food-bg);
  color: var(--spot-food-text);
  border-color: var(--spot-food-border);
}

.category-badge.cat-study {
  background-color: var(--spot-study-bg);
  color: var(--spot-study-text);
  border-color: var(--spot-study-border);
}

.category-badge.cat-chill {
  background-color: var(--spot-chill-bg);
  color: var(--spot-chill-text);
  border-color: var(--spot-chill-border);
}

.spot-top-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.badges-group {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.bookmark-btn {
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-muted);
  width: 38px;
  height: 38px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.bookmark-btn:active {
  transform: scale(0.92);
}

.bookmark-btn.saved {
  color: var(--color-text-main);
}

.spot-title {
  font-size: 1.04rem;
  font-weight: 800;
  color: var(--color-text-main);
  letter-spacing: -0.01em;
}

.spot-location {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 0.77rem;
  color: var(--color-text-muted);
  margin-top: 2px;
}

.spot-desc {
  font-size: 0.83rem;
  color: var(--color-text-secondary);
  margin-top: 8px;
  line-height: 1.45;
}

.spot-note {
  font-size: 0.76rem;
  color: var(--color-text-muted);
  margin-top: 6px;
  line-height: 1.45;
}

.spot-note strong {
  color: var(--color-text-secondary);
  font-weight: 700;
}

.tags-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.tag-pill {
  font-size: 0.7rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  padding: 3px 8px;
  border-radius: var(--radius-full);
}

.spot-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px solid var(--color-border-subtle);
}

.author-text {
  font-size: 0.74rem;
  color: var(--color-text-muted);
}

.author-text strong {
  color: var(--color-text-main);
}

.footer-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.action-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-height: 36px;
  padding: 6px 12px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
  transition: transform 0.12s ease, background-color 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.action-pill:active {
  transform: scale(0.96);
}

.action-pill.active {
  background: var(--color-selected-bg);
  border-color: var(--color-selected-border);
  color: var(--color-text-main);
}

.route-pill-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-height: 36px;
  padding: 6px 12px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.12s ease, background-color 0.15s ease;
}

.route-pill-btn:active {
  transform: scale(0.96);
}

@media (hover: hover) {
  .route-pill-btn:hover {
    background: var(--color-primary-light);
  }
}

/* Comentarii */
.comments-panel {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--color-border-dark);
}

.comments-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 10px;
}

.comment-item {
  background: var(--color-bg);
  border: 1px solid var(--color-border-subtle);
  border-radius: var(--radius-sm);
  padding: 8px 10px;
}

.comment-meta {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 0.71rem;
  color: var(--color-text-muted);
  margin-bottom: 2px;
}

.comment-meta strong {
  color: var(--color-text-main);
}

.comment-text {
  font-size: 0.78rem;
  color: var(--color-text-secondary);
}

.no-comments {
  font-size: 0.75rem;
  color: var(--color-text-muted);
  margin-bottom: 8px;
}

.comment-form {
  display: flex;
  gap: 6px;
}

.comment-input {
  flex: 1;
  min-height: 34px;
  padding: 6px 10px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border-dark);
  font-family: inherit;
  font-size: 0.78rem;
  color: var(--color-text-main);
  background: var(--color-surface);
}

.comment-send-btn {
  width: 34px;
  height: 34px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.muted-icon {
  color: var(--color-text-tertiary);
  flex-shrink: 0;
}

.empty-plain {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 6px;
  padding: 36px 20px;
}

.empty-action-btn {
  margin-top: 8px;
}

.empty-title {
  font-size: 0.95rem;
  font-weight: 700;
  color: var(--color-text-main);
}

.empty-text {
  font-size: 0.8rem;
  color: var(--color-text-muted);
  max-width: 270px;
}

/* Modala */
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: var(--backdrop-bg);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 16px;
  z-index: 1200;
}

@media (min-width: 600px) {
  .modal-backdrop {
    align-items: center;
  }
}

.modal-sheet {
  width: 100%;
  max-width: 480px;
  max-height: 86vh;
  overflow-y: auto;
  background: var(--color-surface);
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-floating);
  padding: 18px;
}

.sheet-handle {
  display: none;
  width: 36px;
  height: 4px;
  border-radius: var(--radius-full);
  background: var(--color-border-dark);
  margin: 0 auto 10px;
  flex-shrink: 0;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.modal-title {
  font-size: 1.08rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.modal-sub {
  font-size: 0.78rem;
  color: var(--color-text-muted);
  margin-top: 2px;
}

.modal-close-btn {
  border: none;
  background: var(--color-surface-hover);
  color: var(--color-text-secondary);
  width: 36px;
  height: 36px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

.spot-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.form-field {
  display: flex;
  flex-direction: column;
}

.field-label {
  display: block;
  font-size: 0.76rem;
  font-weight: 700;
  color: var(--color-text-secondary);
  margin-bottom: 5px;
}

.text-input {
  width: 100%;
  min-height: 38px;
  padding: 8px 10px;
  border: 1px solid var(--color-border-dark);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.84rem;
  color: var(--color-text-main);
  background: var(--color-surface);
}

.textarea-input {
  resize: vertical;
}

.modal-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.mini-chip {
  min-height: 32px;
  padding: 5px 11px;
  font-size: 0.75rem;
}

.form-error {
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--badge-lab-text);
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 4px;
}

@media (max-width: 600px) {
  .search-shell {
    min-height: 42px;
    padding: 6px 10px 6px 12px;
  }

  .search-input {
    font-size: 16px;
  }

  .comment-input {
    min-height: 40px;
    font-size: 16px;
  }

  .comment-send-btn {
    width: 40px;
    height: 40px;
  }

  .modal-backdrop {
    padding: 0;
  }

  .sheet-handle {
    display: block;
  }

  .modal-sheet {
    max-width: 100%;
    border-radius: 22px 22px 0 0;
    max-height: 90dvh;
    padding: 12px 16px calc(18px + var(--safe-bottom));
  }

  .text-input {
    min-height: 42px;
    font-size: 16px;
  }

  .modal-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
  }

  .modal-actions :deep(.app-btn) {
    width: 100%;
  }
}

@media (max-width: 520px) {
  .spot-footer {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .footer-actions {
    width: 100%;
  }

  .route-pill-btn {
    margin-left: auto;
    padding: 6px 14px;
  }
}

@media (max-width: 440px) {
  .form-row-2 {
    grid-template-columns: 1fr;
  }
}

@media (min-width: 900px) {
  .page {
    max-width: 1080px;
    padding: 28px 32px 48px;
  }

  .main-title {
    font-size: 1.6rem;
  }

  .controls-stack {
    flex-direction: row;
    align-items: center;
    gap: 10px;
  }

  .search-shell {
    flex: 1;
    min-width: 240px;
  }

  .dropdown-bar {
    flex: 0 0 320px;
  }

  .spots-list {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px;
    align-items: stretch;
  }
}
</style>
