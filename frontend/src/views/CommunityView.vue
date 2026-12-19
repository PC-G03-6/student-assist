<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import {
  ArrowUpDown,
  Check,
  ChevronDown,
  MapPin,
  MessageCircle,
  Search,
  Send,
  SlidersHorizontal,
  UserCheck,
  UserPlus,
  Users,
  X,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppDropdown from '../components/ui/AppDropdown.vue'
import { INTEREST_CATALOG } from '../constants/uiOptions'
import { useCommunityStore } from '../stores/communityStore'
import type { FacultyId, StudentPeer } from '../types/community'

const communityStore = useCommunityStore()

const activeTab = ref<'discover' | 'connections'>('discover')

const incomingCount = computed(() => communityStore.incomingRequests.length)
const connectionsCount = computed(
  () => communityStore.incomingRequests.length + communityStore.connectedStudents.length,
)

// Filtre si sortare Descopera
type FacultyFilter = 'all' | 'mine' | FacultyId | 'other'
type StudentSortMode = 'match' | 'common' | 'name'

const searchQuery = ref('')
const selectedFacultyFilter = ref<FacultyFilter>('all')
const selectedInterestFilter = ref<string>('all')
const sortMode = ref<StudentSortMode>('match')

const facultyFilterOptions: { value: FacultyFilter; label: string }[] = [
  { value: 'all', label: 'Toate' },
  { value: 'mine', label: 'Facultatea mea' },
  { value: 'fmi', label: 'FMI' },
  { value: 'fsega', label: 'FSEGA' },
  { value: 'drept', label: 'Drept' },
  { value: 'other', label: 'Altele' },
]

const interestFilterOptions: { value: string; label: string }[] = [
  { value: 'all', label: 'Toate' },
  ...INTEREST_CATALOG.map((interest) => ({ value: interest, label: interest })),
]

const sortOptions: { value: StudentSortMode; label: string }[] = [
  { value: 'match', label: 'Compatibilitate' },
  { value: 'common', label: 'Interese comune' },
  { value: 'name', label: 'Nume A-Z' },
]

const activeFilterCount = computed(
  () =>
    (selectedFacultyFilter.value !== 'all' ? 1 : 0) +
    (selectedInterestFilter.value !== 'all' ? 1 : 0),
)

const filterTriggerLabel = computed(() => {
  if (activeFilterCount.value === 0) return 'Filtrează'
  if (activeFilterCount.value === 2) return 'Filtrează (2)'
  if (selectedFacultyFilter.value !== 'all') {
    return (
      facultyFilterOptions.find((opt) => opt.value === selectedFacultyFilter.value)?.label ??
      'Filtrează'
    )
  }
  return selectedInterestFilter.value
})

const hasActiveFilters = computed(
  () => activeFilterCount.value > 0 || searchQuery.value.trim().length > 0,
)

function resetDropdownFilters() {
  selectedFacultyFilter.value = 'all'
  selectedInterestFilter.value = 'all'
}

function resetFilters() {
  resetDropdownFilters()
  searchQuery.value = ''
}

function getMatchScore(student: StudentPeer, myFaculty: FacultyId): number {
  return (
    student.matchScore ??
    ((student.facultyId === myFaculty ? 10 : 0) + communityStore.getCommonInterests(student).length)
  )
}

const filteredStudents = computed(() => {
  const myFaculty = communityStore.myProfile?.facultyId ?? 'fmi'
  const q = searchQuery.value.trim().toLowerCase()

  const list = communityStore.students.filter((student) => {
    if (selectedFacultyFilter.value === 'mine' && student.facultyId !== myFaculty) {
      return false
    }
    if (
      selectedFacultyFilter.value !== 'all' &&
      selectedFacultyFilter.value !== 'mine' &&
      student.facultyId !== selectedFacultyFilter.value
    ) {
      return false
    }
    if (
      selectedInterestFilter.value !== 'all' &&
      !student.interests.includes(selectedInterestFilter.value)
    ) {
      return false
    }
    if (!q) return true
    return (
      student.name.toLowerCase().includes(q) ||
      student.facultyLabel.toLowerCase().includes(q) ||
      student.specialization.toLowerCase().includes(q) ||
      student.bio.toLowerCase().includes(q) ||
      student.favoriteSpot.toLowerCase().includes(q) ||
      student.lookingFor.toLowerCase().includes(q) ||
      student.interests.some((interest) => interest.toLowerCase().includes(q))
    )
  })

  return [...list].sort((a, b) => {
    if (sortMode.value === 'name') {
      return a.name.localeCompare(b.name, 'ro')
    }
    if (sortMode.value === 'common') {
      const commonDiff =
        communityStore.getCommonInterests(b).length - communityStore.getCommonInterests(a).length
      if (commonDiff !== 0) return commonDiff
      return getMatchScore(b, myFaculty) - getMatchScore(a, myFaculty)
    }
    return getMatchScore(b, myFaculty) - getMatchScore(a, myFaculty)
  })
})

const summaryText = computed(() => {
  const n = filteredStudents.value.length
  if (n === 0) return 'niciun student găsit'
  return n === 1 ? '1 student compatibil' : `${n} studenți compatibili`
})

// Popover teleportat pentru filtre (Facultate + Interes)
const isFilterOpen = ref(false)
const dropdownBarRef = ref<HTMLDivElement | null>(null)
const filterTriggerRef = ref<HTMLButtonElement | null>(null)
const filterPopoverRef = ref<HTMLDivElement | null>(null)
const filterPopoverStyle = ref<Record<string, string>>({})

function updateFilterPopoverPosition() {
  const trigger = filterTriggerRef.value
  if (!trigger) return

  const triggerRect = trigger.getBoundingClientRect()
  const barRect = dropdownBarRef.value?.getBoundingClientRect() ?? triggerRect
  const vw = window.innerWidth
  const vh = window.innerHeight
  const margin = 12
  const gap = 6

  const width = Math.min(barRect.width, vw - margin * 2)
  const maxLeft = Math.max(margin, vw - margin - width)
  const left = Math.min(Math.max(margin, barRect.left), maxLeft)

  const spaceBelow = vh - triggerRect.bottom - margin - gap
  const spaceAbove = triggerRect.top - margin - gap
  const openUp = spaceBelow < 200 && spaceAbove > spaceBelow
  const maxHeight = Math.max(180, Math.min(380, openUp ? spaceAbove : spaceBelow))

  const style: Record<string, string> = {
    position: 'fixed',
    zIndex: '1500',
    width: `${width}px`,
    left: `${left}px`,
    maxHeight: `${maxHeight}px`,
  }

  if (openUp) {
    style.bottom = `${Math.max(margin, vh - triggerRect.top + gap)}px`
  } else {
    style.top = `${Math.min(vh - margin, triggerRect.bottom + gap)}px`
  }

  filterPopoverStyle.value = style
}

function handleFilterPointerDown(event: PointerEvent) {
  const target = event.target as Node | null
  if (!target) return
  if (filterTriggerRef.value?.contains(target) || filterPopoverRef.value?.contains(target)) return
  closeFilterPopover()
}

function handleFilterKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    closeFilterPopover()
    filterTriggerRef.value?.focus()
  }
}

function handleFilterScroll(event: Event) {
  const target = event.target as Node | null
  if (target && filterPopoverRef.value?.contains(target)) return
  closeFilterPopover()
}

function handleFilterResize() {
  closeFilterPopover()
}

function attachFilterListeners() {
  document.addEventListener('pointerdown', handleFilterPointerDown)
  document.addEventListener('keydown', handleFilterKeyDown)
  window.addEventListener('scroll', handleFilterScroll, true)
  window.addEventListener('resize', handleFilterResize)
}

function detachFilterListeners() {
  document.removeEventListener('pointerdown', handleFilterPointerDown)
  document.removeEventListener('keydown', handleFilterKeyDown)
  window.removeEventListener('scroll', handleFilterScroll, true)
  window.removeEventListener('resize', handleFilterResize)
}

function openFilterPopover() {
  updateFilterPopoverPosition()
  isFilterOpen.value = true
  attachFilterListeners()
  nextTick(() => {
    updateFilterPopoverPosition()
  })
}

function closeFilterPopover() {
  if (!isFilterOpen.value) return
  isFilterOpen.value = false
  detachFilterListeners()
}

function toggleFilterPopover() {
  if (isFilterOpen.value) {
    closeFilterPopover()
  } else {
    openFilterPopover()
  }
}

watch(activeTab, () => {
  closeFilterPopover()
})

onUnmounted(() => {
  detachFilterListeners()
  document.removeEventListener('keydown', handleChatKeyDown)
})

function isCommonInterest(interest: string): boolean {
  return communityStore.myProfile?.interests.includes(interest) ?? false
}

function getLastMessagePreview(studentId: string): string {
  const msgs = communityStore.messagesByStudentId[studentId]
  if (!msgs || msgs.length === 0) {
    return 'Niciun mesaj încă. Salută-l!'
  }
  const last = msgs[msgs.length - 1]
  if (!last) return ''
  return last.sender === 'me' ? `Tu: ${last.text}` : last.text
}

const actionError = ref('')

async function handleSendRequest(peerId: string) {
  actionError.value = ''
  try {
    await communityStore.sendConnectionRequest(peerId)
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Nu s-a putut trimite cererea.'
  }
}

async function handleAcceptRequest(peerId: string) {
  actionError.value = ''
  try {
    await communityStore.acceptIncomingRequest(peerId)
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Nu s-a putut accepta cererea.'
  }
}

async function handleRemoveConnection(peerId: string) {
  actionError.value = ''
  try {
    await communityStore.declineOrRemoveConnection(peerId)
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Nu s-a putut actualiza conexiunea.'
  }
}

// Modala Chat
const activeChatPeerId = ref<string | null>(null)
const chatInput = ref('')
const chatScrollRef = ref<HTMLDivElement | null>(null)

function handleChatKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    activeChatPeerId.value = null
  }
}

watch(activeChatPeerId, (peerId) => {
  if (peerId) {
    document.addEventListener('keydown', handleChatKeyDown)
  } else {
    document.removeEventListener('keydown', handleChatKeyDown)
  }
})

const activeChatPeer = computed<StudentPeer | null>(() =>
  activeChatPeerId.value
    ? communityStore.students.find((s) => s.id === activeChatPeerId.value) ?? null
    : null,
)

const activeChatMessages = computed(() =>
  activeChatPeerId.value
    ? communityStore.messagesByStudentId[activeChatPeerId.value] ?? []
    : [],
)

async function openChat(peerId: string) {
  activeChatPeerId.value = peerId
  chatInput.value = ''
  try {
    await communityStore.fetchMessages(peerId)
  } catch {
    // Pastram mesajele curente daca incarcarea esueaza
  }
  nextTick(() => {
    scrollToBottom()
  })
}

async function sendChatMessage() {
  if (!activeChatPeerId.value) return
  const msg = chatInput.value.trim()
  if (!msg) return
  try {
    await communityStore.sendMessage(activeChatPeerId.value, msg)
    chatInput.value = ''
  } catch (err) {
    actionError.value = err instanceof Error ? err.message : 'Mesajul nu a putut fi trimis.'
  }
}

onMounted(() => {
  communityStore.fetchAll(true)
})

function scrollToBottom() {
  if (chatScrollRef.value) {
    chatScrollRef.value.scrollTop = chatScrollRef.value.scrollHeight
  }
}

watch(
  () => activeChatMessages.value.length,
  () => {
    nextTick(() => scrollToBottom())
  },
)
</script>

<template>
  <div class="page">
    <header class="page-header">
      <h1 class="main-title">Studenți</h1>

      <nav class="page-tabs" role="tablist" aria-label="Secțiuni studenți">
        <button
          type="button"
          role="tab"
          class="page-tab"
          :class="{ active: activeTab === 'discover' }"
          :aria-selected="activeTab === 'discover'"
          @click="activeTab = 'discover'"
        >
          <span>Descoperă</span>
        </button>

        <button
          type="button"
          role="tab"
          class="page-tab"
          :class="{ active: activeTab === 'connections' }"
          :aria-selected="activeTab === 'connections'"
          @click="activeTab = 'connections'"
        >
          <span>Conexiuni</span>
          <span
            v-if="connectionsCount > 0"
            class="tab-count"
            :class="{ highlight: incomingCount > 0 }"
          >
            {{ connectionsCount }}
          </span>
        </button>
      </nav>
    </header>

    <!-- Stare incarcare / eroare -->
    <div v-if="communityStore.isLoading && !communityStore.isLoaded" class="empty-plain">
      <Users :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Se încarcă comunitatea...</p>
      <p class="empty-text">Preluăm profilul și colegii disponibili.</p>
    </div>

    <div v-else-if="communityStore.error && !communityStore.isLoaded" class="empty-plain">
      <Users :size="28" :stroke-width="1.7" class="muted-icon" />
      <p class="empty-title">Nu am putut încărca comunitatea</p>
      <p class="empty-text">{{ communityStore.error }}</p>
      <AppButton variant="primary" size="sm" class="empty-action-btn" @click="communityStore.fetchAll(true)">
        Reîncearcă
      </AppButton>
    </div>

    <!-- TAB 1: DESCOPERA -->
    <template v-else-if="activeTab === 'discover'">
      <div class="controls-stack">
        <div class="search-shell">
          <Search :size="16" :stroke-width="2.2" class="muted-icon" />
          <input
            v-model="searchQuery"
            type="text"
            class="search-input"
            placeholder="Caută coleg, specializare, interes..."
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

        <div ref="dropdownBarRef" class="dropdown-bar">
          <button
            ref="filterTriggerRef"
            type="button"
            class="filter-trigger"
            :class="{ active: isFilterOpen || activeFilterCount > 0 }"
            :aria-expanded="isFilterOpen"
            aria-haspopup="dialog"
            aria-label="Filtrează studenții"
            @click="toggleFilterPopover"
          >
            <SlidersHorizontal :size="14" :stroke-width="2.2" />
            <span class="trigger-label">{{ filterTriggerLabel }}</span>
            <ChevronDown
              :size="15"
              :stroke-width="2.2"
              class="trigger-chevron"
              :class="{ open: isFilterOpen }"
            />
          </button>

          <AppDropdown
            v-model="sortMode"
            :options="sortOptions"
            :active="sortMode !== 'match'"
            align="right"
            aria-label="Sortează studenții"
          >
            <template #icon>
              <ArrowUpDown :size="14" :stroke-width="2.2" />
            </template>
          </AppDropdown>
        </div>
      </div>

      <Teleport to="body">
        <div
          v-if="isFilterOpen"
          ref="filterPopoverRef"
          class="filter-popover"
          :style="filterPopoverStyle"
          role="dialog"
          aria-label="Filtre studenți"
        >
          <div class="filter-group">
            <div class="filter-group-header">
              <span class="filter-group-title">Facultate</span>
              <button
                v-if="activeFilterCount > 0"
                type="button"
                class="filter-clear-link"
                @click="resetDropdownFilters"
              >
                Resetează
              </button>
            </div>
            <div class="filter-options-wrap">
              <button
                v-for="fac in facultyFilterOptions"
                :key="fac.value"
                type="button"
                class="filter-option-pill"
                :class="{ selected: selectedFacultyFilter === fac.value }"
                @click="selectedFacultyFilter = fac.value"
              >
                {{ fac.label }}
              </button>
            </div>
          </div>

          <div class="filter-divider" />

          <div class="filter-group">
            <div class="filter-group-header">
              <span class="filter-group-title">Interes</span>
            </div>
            <div class="filter-options-wrap">
              <button
                v-for="opt in interestFilterOptions"
                :key="opt.value"
                type="button"
                class="filter-option-pill"
                :class="{ selected: selectedInterestFilter === opt.value }"
                @click="selectedInterestFilter = opt.value"
              >
                {{ opt.label }}
              </button>
            </div>
          </div>
        </div>
      </Teleport>

      <div class="list-summary">
        <span>{{ summaryText }}</span>
        <button
          v-if="hasActiveFilters"
          type="button"
          class="reset-filters-btn"
          @click="resetFilters"
        >
          Resetează
        </button>
        <span v-else-if="actionError" class="inline-error">{{ actionError }}</span>
      </div>
      <p v-if="actionError && hasActiveFilters" class="inline-error summary-error-below">
        {{ actionError }}
      </p>

      <div v-if="filteredStudents.length" class="students-list">
        <AppCard
          v-for="student in filteredStudents"
          :key="student.id"
          hoverable
          accent="social"
          class="student-card"
        >
          <div class="student-header">
            <div
              class="avatar-circle"
              :style="{ backgroundColor: student.avatarBg, color: student.avatarColor }"
            >
              {{ student.initials }}
            </div>

            <div class="student-identity">
              <h2 class="student-name">{{ student.name }}</h2>
              <p class="student-faculty">
                {{ student.facultyLabel }} • {{ student.specialization }} • {{ student.year }}
              </p>
            </div>
          </div>

          <div class="student-badges">
            <AppBadge variant="social">{{ student.lookingFor }}</AppBadge>
            <AppBadge
              v-if="communityStore.getCommonInterests(student).length > 0"
              variant="course"
            >
              {{ communityStore.getCommonInterests(student).length }} interese comune
            </AppBadge>
          </div>

          <p v-if="student.bio" class="student-bio">{{ student.bio }}</p>

          <p v-if="student.favoriteSpot" class="favorite-spot">
            <MapPin :size="13" :stroke-width="2.2" class="muted-icon" />
            <span>Loc preferat: <strong>{{ student.favoriteSpot }}</strong></span>
          </p>

          <div class="interests-row">
            <span
              v-for="interest in student.interests"
              :key="interest"
              class="interest-pill"
              :class="{ match: isCommonInterest(interest) }"
            >
              {{ interest }}
            </span>
          </div>

          <div class="student-actions">
            <template v-if="student.status === 'connected'">
              <AppBadge variant="live">Conectat</AppBadge>
              <AppButton variant="secondary" class="compact-btn" @click="openChat(student.id)">
                <MessageCircle :size="14" :stroke-width="2.2" />
                <span>Mesaj</span>
              </AppButton>
            </template>

            <template v-else-if="student.status === 'incoming'">
              <AppButton
                variant="primary"
                class="compact-btn"
                @click="handleAcceptRequest(student.id)"
              >
                <Check :size="14" :stroke-width="2.5" />
                <span>Acceptă cererea</span>
              </AppButton>
            </template>

            <template v-else-if="student.status === 'pending'">
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(student.id)"
              >
                <span>Cerere trimisă · Anulează</span>
              </AppButton>
            </template>

            <template v-else>
              <AppButton
                variant="primary"
                class="compact-btn"
                @click="handleSendRequest(student.id)"
              >
                <UserPlus :size="14" :stroke-width="2.3" />
                <span>Conectează-te</span>
              </AppButton>
            </template>
          </div>
        </AppCard>
      </div>

      <div v-else class="empty-plain">
        <Users :size="28" :stroke-width="1.7" class="muted-icon" />
        <p class="empty-title">Niciun student pe aceste filtre</p>
        <p class="empty-text">Schimbă facultatea sau interesul pentru a vedea mai multi colegi.</p>
        <AppButton
          v-if="hasActiveFilters"
          variant="secondary"
          size="sm"
          class="empty-action-btn"
          @click="resetFilters"
        >
          Resetează filtrele
        </AppButton>
      </div>
    </template>

    <!-- TAB 2: CONEXIUNI -->
    <template v-else>
      <section v-if="communityStore.incomingRequests.length" class="conn-section">
        <div class="conn-section-header">
          <h2 class="section-label">Cereri primite</h2>
          <span class="section-count">{{ communityStore.incomingRequests.length }}</span>
        </div>
        <div class="students-list">
          <AppCard
            v-for="req in communityStore.incomingRequests"
            :key="req.id"
            accent="seminar"
            class="student-card"
          >
            <div class="student-header">
              <div
                class="avatar-circle"
                :style="{ backgroundColor: req.avatarBg, color: req.avatarColor }"
              >
                {{ req.initials }}
              </div>
              <div class="student-identity">
                <h3 class="student-name">{{ req.name }}</h3>
                <p class="student-faculty">{{ req.facultyLabel }} • {{ req.specialization }}</p>
              </div>
            </div>
            <p class="student-bio">{{ req.bio }}</p>
            <div class="student-actions">
              <AppButton
                variant="primary"
                class="compact-btn"
                @click="handleAcceptRequest(req.id)"
              >
                <Check :size="14" :stroke-width="2.5" />
                <span>Acceptă</span>
              </AppButton>
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(req.id)"
              >
                <span>Ignoră</span>
              </AppButton>
            </div>
          </AppCard>
        </div>
      </section>

      <section class="conn-section">
        <div class="conn-section-header">
          <h2 class="section-label">Colegi conectați</h2>
          <span class="section-count">{{ communityStore.connectedStudents.length }}</span>
        </div>
        <div v-if="communityStore.connectedStudents.length" class="students-list">
          <AppCard
            v-for="peer in communityStore.connectedStudents"
            :key="peer.id"
            hoverable
            accent="course"
            class="student-card"
          >
            <div class="conn-row">
              <div
                class="avatar-circle"
                :style="{ backgroundColor: peer.avatarBg, color: peer.avatarColor }"
              >
                {{ peer.initials }}
              </div>
              <div class="conn-info">
                <h3 class="student-name">{{ peer.name }}</h3>
                <p class="student-faculty">{{ peer.facultyLabel }} • {{ peer.year }}</p>
                <p class="last-msg">{{ getLastMessagePreview(peer.id) }}</p>
              </div>
              <AppButton variant="secondary" class="compact-btn" @click="openChat(peer.id)">
                <MessageCircle :size="14" :stroke-width="2.2" />
                <span>Chat</span>
              </AppButton>
            </div>
          </AppCard>
        </div>
        <div v-else class="empty-plain">
          <UserCheck :size="26" :stroke-width="1.7" class="muted-icon" />
          <p class="empty-title">Încă nu ai conexiuni</p>
          <p class="empty-text">Trimite o cerere din tab-ul Descoperă sau acceptă cererile primite.</p>
          <AppButton
            variant="secondary"
            size="sm"
            class="empty-action-btn"
            @click="activeTab = 'discover'"
          >
            Descoperă colegi
          </AppButton>
        </div>
      </section>

      <section v-if="communityStore.pendingRequests.length" class="conn-section">
        <div class="conn-section-header">
          <h2 class="section-label">Cereri trimise</h2>
          <span class="section-count">{{ communityStore.pendingRequests.length }}</span>
        </div>
        <div class="students-list">
          <AppCard
            v-for="pend in communityStore.pendingRequests"
            :key="pend.id"
            class="student-card"
          >
            <div class="conn-row">
              <div
                class="avatar-circle"
                :style="{ backgroundColor: pend.avatarBg, color: pend.avatarColor }"
              >
                {{ pend.initials }}
              </div>
              <div class="conn-info">
                <h3 class="student-name">{{ pend.name }}</h3>
                <p class="student-faculty">{{ pend.facultyLabel }} • În așteptare</p>
              </div>
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(pend.id)"
              >
                <span>Anulează</span>
              </AppButton>
            </div>
          </AppCard>
        </div>
      </section>
    </template>

    <!-- Modala Chat -->
    <Teleport to="body">
      <div
        v-if="activeChatPeer"
        class="modal-backdrop"
        role="dialog"
        aria-modal="true"
        aria-label="Conversație student"
        @click.self="activeChatPeerId = null"
      >
        <div class="chat-sheet">
          <div class="chat-header">
            <div class="chat-peer-info">
              <div
                class="avatar-circle small"
                :style="{ backgroundColor: activeChatPeer.avatarBg, color: activeChatPeer.avatarColor }"
              >
                {{ activeChatPeer.initials }}
              </div>
              <div>
                <h2 class="chat-peer-name">{{ activeChatPeer.name }}</h2>
                <p class="chat-peer-sub">
                  {{ activeChatPeer.facultyLabel }} • {{ activeChatPeer.specialization }}
                </p>
              </div>
            </div>
            <button
              type="button"
              class="modal-close-btn"
              aria-label="Închide chat"
              @click="activeChatPeerId = null"
            >
              <X :size="18" />
            </button>
          </div>

          <div ref="chatScrollRef" class="chat-messages">
            <div
              v-for="msg in activeChatMessages"
              :key="msg.id"
              class="chat-bubble-row"
              :class="msg.sender"
            >
              <div class="chat-bubble" :class="msg.sender">
                <p class="chat-text">{{ msg.text }}</p>
                <span class="chat-time">{{ msg.timestamp }}</span>
              </div>
            </div>
          </div>

          <form class="chat-input-form" @submit.prevent="sendChatMessage">
            <input
              v-model="chatInput"
              type="text"
              class="chat-input"
              placeholder="Scrie un mesaj..."
            />
            <button type="submit" class="chat-send-btn" aria-label="Trimite mesaj">
              <Send :size="15" :stroke-width="2.3" />
            </button>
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
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-bottom: 1px solid var(--color-border);
  margin-bottom: 14px;
}

.main-title {
  font-size: 1.4rem;
  font-weight: 800;
  letter-spacing: -0.025em;
  color: var(--color-text-main);
  line-height: 1.2;
}

.page-tabs {
  display: flex;
  align-items: center;
  gap: 22px;
}

.page-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 2px 2px 10px;
  border: none;
  background: transparent;
  color: var(--color-text-muted);
  font-family: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  transition: color 0.15s ease;
}

@media (hover: hover) {
  .page-tab:hover:not(.active) {
    color: var(--color-text-secondary);
  }
}

.page-tab.active {
  color: var(--color-text-main);
  font-weight: 700;
}

.page-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: var(--color-text-main);
}

.tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: var(--radius-full);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  color: var(--color-text-secondary);
  font-size: 0.7rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.tab-count.highlight {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-text-inverse);
}

.controls-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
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

.filter-trigger {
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

.filter-trigger:active {
  transform: scale(0.98);
}

@media (hover: hover) {
  .filter-trigger:hover {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.filter-trigger.active {
  border-color: var(--color-border-dark);
  color: var(--color-text-main);
  background: var(--color-surface-hover);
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

.filter-popover {
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-floating);
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.filter-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.filter-group-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.filter-group-title {
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--color-text-muted);
}

.filter-clear-link {
  border: none;
  background: none;
  padding: 0;
  font-family: inherit;
  font-size: 0.74rem;
  font-weight: 700;
  color: var(--color-text-secondary);
  cursor: pointer;
}

@media (hover: hover) {
  .filter-clear-link:hover {
    color: var(--color-text-main);
  }
}

.filter-options-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.filter-option-pill {
  min-height: 32px;
  padding: 5px 11px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  transition: transform 0.12s ease, background-color 0.14s ease, border-color 0.14s ease, color 0.14s ease;
}

.filter-option-pill:active {
  transform: scale(0.96);
}

@media (hover: hover) {
  .filter-option-pill:hover:not(.selected) {
    border-color: var(--color-border-dark);
    color: var(--color-text-main);
  }
}

.filter-option-pill.selected {
  background: var(--color-primary);
  color: var(--color-text-inverse);
  border-color: var(--color-primary);
}

.filter-divider {
  height: 1px;
  background: var(--color-border-subtle);
}

.reset-filters-btn {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--color-text-secondary);
  font-family: inherit;
  font-size: 0.76rem;
  font-weight: 600;
  text-decoration: underline;
  text-underline-offset: 2px;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
}

@media (hover: hover) {
  .reset-filters-btn:hover {
    color: var(--color-text-main);
  }
}

.summary-error-below {
  font-size: 0.76rem;
  margin: -4px 2px 10px;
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

.students-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.student-card {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 14px 16px;
}

.student-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}

.avatar-circle {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 0.9rem;
  font-weight: 800;
  flex-shrink: 0;
}

:global(:root[data-theme='dark']) .avatar-circle {
  background-color: #242424 !important;
  color: #f5f5f5 !important;
  border: 1px solid #383838;
}

.avatar-circle.small {
  width: 36px;
  height: 36px;
  font-size: 0.8rem;
}

.student-identity {
  min-width: 0;
}

.student-name {
  font-size: 1rem;
  font-weight: 800;
  color: var(--color-text-main);
  line-height: 1.2;
}

.student-faculty {
  font-size: 0.76rem;
  color: var(--color-text-muted);
  margin-top: 2px;
}

.student-badges {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.student-bio {
  font-size: 0.82rem;
  color: var(--color-text-secondary);
  line-height: 1.45;
  margin-bottom: 8px;
}

.favorite-spot {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 0.76rem;
  color: var(--color-text-muted);
  margin-bottom: 10px;
}

.favorite-spot strong {
  color: var(--color-text-main);
}

.interests-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 12px;
}

.interest-pill {
  font-size: 0.71rem;
  font-weight: 600;
  color: var(--color-text-secondary);
  background: var(--color-surface-hover);
  border: 1px solid var(--color-border);
  padding: 3px 9px;
  border-radius: var(--radius-full);
}

.interest-pill.match {
  background: var(--badge-curs-bg);
  color: var(--badge-curs-text);
  border-color: var(--badge-curs-border);
}

.student-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--color-border-subtle);
}

.compact-btn {
  min-height: 36px;
  padding: 6px 14px;
  font-size: 0.78rem;
}

/* Conexiuni */
.conn-section {
  margin-bottom: 18px;
}

.conn-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  padding: 0 2px;
}

.section-label {
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  color: var(--color-text-muted);
}

.section-count {
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--color-text-tertiary);
  font-variant-numeric: tabular-nums;
}

.conn-row {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 12px;
}

.conn-info {
  flex: 1;
  min-width: 0;
}

.last-msg {
  font-size: 0.76rem;
  color: var(--color-text-secondary);
  margin-top: 3px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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
  max-width: 280px;
}

/* Chat Modal */
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: var(--backdrop-bg);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 12px;
  z-index: 1200;
}

@media (min-width: 600px) {
  .modal-backdrop {
    align-items: center;
  }
}

.chat-sheet {
  width: 100%;
  max-width: 460px;
  height: 75vh;
  max-height: 580px;
  display: flex;
  flex-direction: column;
  background: var(--color-surface);
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-border);
  box-shadow: var(--shadow-floating);
  overflow: hidden;
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-bottom: 1px solid var(--color-border);
  background: var(--color-bg);
}

.chat-peer-info {
  display: flex;
  align-items: center;
  gap: 10px;
}

.chat-peer-name {
  font-size: 0.94rem;
  font-weight: 800;
  color: var(--color-text-main);
}

.chat-peer-sub {
  font-size: 0.72rem;
  color: var(--color-text-muted);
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

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chat-bubble-row {
  display: flex;
}

.chat-bubble-row.me {
  justify-content: flex-end;
}

.chat-bubble-row.peer {
  justify-content: flex-start;
}

.chat-bubble {
  max-width: 82%;
  padding: 8px 12px;
  border-radius: var(--radius-md);
  font-size: 0.82rem;
  line-height: 1.4;
}

.chat-bubble.me {
  background: var(--color-primary);
  color: var(--color-text-inverse);
  border-bottom-right-radius: 4px;
}

.chat-bubble.peer {
  background: var(--color-surface-hover);
  color: var(--color-text-main);
  border: 1px solid var(--color-border);
  border-bottom-left-radius: 4px;
}

.chat-time {
  display: block;
  font-size: 0.66rem;
  opacity: 0.72;
  margin-top: 3px;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.chat-input-form {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
}

.chat-input {
  flex: 1;
  min-height: 38px;
  padding: 8px 12px;
  border-radius: var(--radius-full);
  border: 1px solid var(--color-border-dark);
  font-family: inherit;
  font-size: 0.83rem;
  color: var(--color-text-main);
}

.chat-send-btn {
  width: 38px;
  height: 38px;
  border-radius: var(--radius-full);
  border: none;
  background: var(--color-primary);
  color: var(--color-text-inverse);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

@media (max-width: 600px) {
  .search-shell {
    min-height: 42px;
    padding: 6px 10px 6px 12px;
  }

  .search-input {
    font-size: 16px;
  }

  .filter-trigger {
    min-height: 42px;
  }

  .modal-backdrop {
    padding: 0;
  }

  .chat-sheet {
    max-width: 100%;
    height: 86dvh;
    max-height: none;
    border-radius: 22px 22px 0 0;
  }

  .chat-input-form {
    padding: 10px 12px calc(12px + var(--safe-bottom));
  }

  .chat-input {
    min-height: 42px;
    font-size: 16px;
  }

  .chat-send-btn {
    width: 42px;
    height: 42px;
  }
}

@media (max-width: 520px) {
  .student-actions :deep(.app-btn) {
    flex: 1;
  }

  .student-actions:has(.app-badge) :deep(.app-btn) {
    flex: 0 0 auto;
  }
}

@media (min-width: 900px) {
  .page {
    max-width: 1080px;
    padding: 28px 32px 48px;
  }

  .page-header {
    flex-direction: row;
    align-items: flex-end;
    justify-content: space-between;
    gap: 16px;
    margin-bottom: 18px;
  }

  .main-title {
    font-size: 1.6rem;
    padding-bottom: 12px;
  }

  .page-tab {
    padding: 4px 2px 13px;
    font-size: 0.9rem;
  }

  .controls-stack {
    flex-direction: row;
    align-items: center;
    gap: 10px;
    margin-bottom: 14px;
  }

  .search-shell {
    flex: 1;
    min-width: 240px;
  }

  .dropdown-bar {
    flex: 0 0 320px;
  }

  .students-list {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-auto-rows: 1fr;
    gap: 14px;
    align-items: stretch;
  }

  .student-bio {
    display: -webkit-box;
    -webkit-line-clamp: 3;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
}
</style>
