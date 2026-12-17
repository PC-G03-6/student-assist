<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bookmark,
  Compass,
  Lightbulb,
  MapPin,
  MessageSquare,
  Navigation,
  Plus,
  Search,
  Send,
  ThumbsUp,
  X,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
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
  { value: 'food', label: 'Mancare' },
  { value: 'study', label: 'Studiu' },
  { value: 'chill', label: 'Relaxare' },
]

const sortOptions = [
  { value: 'popular', label: 'Populare' },
  { value: 'new', label: 'Noi' },
  { value: 'saved', label: 'Salvate' },
]

const categoryAccent: Record<SpotCategory, 'spot' | 'seminar' | 'course' | 'bus' | 'social'> = {
  cafe: 'seminar',
  pub: 'spot',
  food: 'course',
  study: 'social',
  chill: 'bus',
}

const categoryBadgeVariant: Record<SpotCategory, 'spot' | 'seminar' | 'course' | 'bus' | 'social'> = {
  cafe: 'seminar',
  pub: 'spot',
  food: 'course',
  study: 'social',
  chill: 'bus',
}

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
  if (n === 0) return 'nicio locatie'
  return n === 1 ? '1 locatie recomandata' : `${n} locatii recomandate`
})

// Comentarii expandabile per card
const expandedComments = ref<Record<string, boolean>>({})
const commentDrafts = ref<Record<string, string>>({})

function toggleComments(spotId: string) {
  expandedComments.value[spotId] = !expandedComments.value[spotId]
}

async function submitComment(spotId: string) {
  if (!authStore.isAuthenticated) {
    actionError.value = 'Autentifica-te pentru a lasa un comentariu.'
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
    actionError.value = err instanceof Error ? err.message : 'Nu s-a putut adauga comentariul.'
  }
}

const actionError = ref('')
const isSubmittingSpot = ref(false)

async function handleToggleUpvote(id: string) {
  if (!authStore.isAuthenticated) {
    actionError.value = 'Autentifica-te pentru a vota sau salva locatii.'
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
    actionError.value = 'Autentifica-te pentru a vota sau salva locatii.'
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

function openAddModal() {
  formError.value = ''
  showAddModal.value = true
}

async function submitSpot() {
  if (!addForm.name.trim()) {
    formError.value = 'Introdu numele locatiei.'
    return
  }
  if (!addForm.address.trim()) {
    formError.value = 'Introdu adresa aproximativa.'
    return
  }
  if (!addForm.description.trim()) {
    formError.value = 'Scrie o scurta descriere pentru colegi.'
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
          <h1 class="main-title">Locatii studenti</h1>
          <p class="subtitle">Recomandate de colegi din Cluj-Napoca</p>
        </div>
        <AppButton
          v-if="authStore.isAuthenticated"
          variant="primary"
          class="compact-btn"
          @click="openAddModal"
        >
          <Plus :size="15" :stroke-width="2.5" />
          <span>Recomanda</span>
        </AppButton>
      </div>

      <div class="controls-row">
        <div class="search-shell">
          <Search :size="16" :stroke-width="2.2" class="muted-icon" />
          <input
            v-model="searchQuery"
            type="text"
            class="search-input"
            placeholder="Cauta cafenea, zona, tag (ex: Wi-Fi, board games)..."
          />
          <button
            v-if="searchQuery"
            type="button"
            class="clear-btn"
            aria-label="Sterge cautarea"
            @click="searchQuery = ''"
          >
            <X :size="14" />
          </button>
        </div>
        <AppSegmented v-model="sortMode" :options="sortOptions" />
      </div>
    </header>

    <div class="chip-row">
      <AppChip
        v-for="cat in categoryFilters"
        :key="cat.value"
        :active="selectedCategory === cat.value"
        @click="selectedCategory = cat.value"
      >
        {{ cat.label }}
      </AppChip>
    </div>

    <div class="list-summary">
      <span>{{ summaryText }}</span>
      <span v-if="actionError" class="inline-error">{{ actionError }}</span>
    </div>

    <AppCard v-if="spotsStore.isLoading && spotsStore.spots.length === 0" class="empty-state">
      <Compass :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Se incarca locatiile...</p>
      <p class="empty-text">Preluam recomandarile studentilor din backend.</p>
    </AppCard>

    <AppCard v-else-if="spotsStore.error && spotsStore.spots.length === 0" class="empty-state">
      <Compass :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nu am putut incarca locatiile</p>
      <p class="empty-text">{{ spotsStore.error }}</p>
      <AppButton variant="primary" class="compact-btn" @click="spotsStore.fetchSpots(true)">
        Reincearca
      </AppButton>
    </AppCard>

    <div v-else-if="filteredSpots.length" class="spots-list">
      <AppCard
        v-for="spot in filteredSpots"
        :key="spot.id"
        hoverable
        :accent="categoryAccent[spot.category]"
        class="spot-card"
      >
        <div class="spot-top-row">
          <div class="badges-group">
            <AppBadge :variant="categoryBadgeVariant[spot.category]" dot>
              {{ spot.categoryLabel }}
            </AppBadge>
            <AppBadge variant="neutral">{{ spot.priceLevel }}</AppBadge>
          </div>

          <button
            type="button"
            class="bookmark-btn"
            :class="{ saved: spot.saved }"
            :title="spot.saved ? 'Elimina din salvate' : 'Salveaza locatia'"
            :aria-label="spot.saved ? 'Elimina din salvate' : 'Salveaza locatia'"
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

        <div class="tip-box">
          <Lightbulb :size="14" :stroke-width="2.2" class="tip-icon" />
          <span><strong>Pont student:</strong> {{ spot.studentTip }}</span>
        </div>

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

    <AppCard v-else class="empty-state">
      <Compass :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nicio locatie gasita</p>
      <p class="empty-text">
        Incearca alt filtru sau recomanda chiar tu un loc fain pentru studenti.
      </p>
    </AppCard>

    <!-- Modala Recomanda locatie -->
    <div
      v-if="authStore.isAuthenticated && showAddModal"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Recomanda o locatie"
      @click.self="showAddModal = false"
    >
      <div class="modal-sheet">
        <div class="modal-header">
          <div>
            <h2 class="modal-title">Recomanda o locatie</h2>
            <p class="modal-sub">Ajuta alti studenti sa descopere locuri bune in Cluj.</p>
          </div>
          <button
            type="button"
            class="modal-close-btn"
            aria-label="Inchide"
            @click="showAddModal = false"
          >
            <X :size="18" />
          </button>
        </div>

        <form class="spot-form" @submit.prevent="submitSpot">
          <div class="form-field">
            <label class="field-label" for="spot-name">Nume locatie *</label>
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
              <select id="spot-cat" v-model="addForm.category" class="text-input">
                <option value="cafe">Cafenea</option>
                <option value="pub">Pub & Bar</option>
                <option value="food">Mancare</option>
                <option value="study">Studiu</option>
                <option value="chill">Relaxare</option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="spot-price">Buget</label>
              <select id="spot-price" v-model="addForm.priceLevel" class="text-input">
                <option value="Gratis">Gratis</option>
                <option value="$">$ (Accesibil)</option>
                <option value="$$">$$ (Mediu)</option>
                <option value="$$$">$$$ (Premium)</option>
              </select>
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-field">
              <label class="field-label" for="spot-zone">Zona Cluj</label>
              <select id="spot-zone" v-model="addForm.zoneId" class="text-input">
                <option v-for="z in CLUJ_ZONES" :key="z.id" :value="z.id">
                  {{ z.label }}
                </option>
              </select>
            </div>
            <div class="form-field">
              <label class="field-label" for="spot-addr">Adresa *</label>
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
            <label class="field-label" for="spot-desc">De ce il recomanzi? *</label>
            <textarea
              id="spot-desc"
              v-model="addForm.description"
              rows="2"
              class="text-input textarea-input"
              placeholder="Atmosfera, preturi, cat de aglomerat este..."
            />
          </div>

          <div class="form-field">
            <label class="field-label" for="spot-tip">Pont student (optional)</label>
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
                class="mini-chip"
                @click="toggleFormTag(tag)"
              >
                {{ tag }}
              </AppChip>
            </div>
          </div>

          <p v-if="formError" class="form-error">{{ formError }}</p>

          <div class="modal-actions">
            <AppButton variant="secondary" @click="showAddModal = false">Anuleaza</AppButton>
            <AppButton variant="primary" type="submit">Publica recomandarea</AppButton>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page {
  max-width: 580px;
  margin: 0 auto;
  padding: 18px 16px;
  padding-bottom: 104px;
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

.controls-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
}

.search-shell {
  flex: 1;
  min-width: 190px;
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-full);
  padding: 7px 12px;
  box-shadow: var(--shadow-subtle);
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
  border: none;
  background: none;
  color: var(--color-text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
}

.chip-row {
  display: flex;
  gap: 8px;
  margin: 0 -16px 14px;
  padding: 2px 16px;
  overflow-x: auto;
  scrollbar-width: none;
}

.chip-row::-webkit-scrollbar {
  display: none;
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
  padding: 14px 16px;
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
  width: 32px;
  height: 32px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.bookmark-btn.saved {
  background: var(--badge-spot-bg);
  border-color: var(--badge-spot-border);
  color: var(--badge-spot-text);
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

.tip-box {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background: var(--badge-seminar-bg);
  border: 1px solid var(--badge-seminar-border);
  font-size: 0.76rem;
  color: var(--badge-seminar-text);
}

.tip-icon {
  flex-shrink: 0;
  margin-top: 1px;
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
  margin-top: 12px;
  padding-top: 10px;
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
  min-height: 30px;
  padding: 4px 10px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  font-size: 0.75rem;
  font-weight: 700;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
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
  min-height: 30px;
  padding: 4px 11px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  font-size: 0.74rem;
  font-weight: 700;
  cursor: pointer;
}

.route-pill-btn:hover {
  background: var(--color-primary-light);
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

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 6px;
  padding: 28px 20px;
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
  background: rgba(15, 23, 42, 0.45);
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
  width: 32px;
  height: 32px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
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
</style>
