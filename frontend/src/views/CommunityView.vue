<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import {
  Check,
  MapPin,
  MessageCircle,
  Send,
  UserCheck,
  UserPlus,
  Users,
  X,
} from 'lucide-vue-next'
import AppBadge from '../components/ui/AppBadge.vue'
import AppButton from '../components/ui/AppButton.vue'
import AppCard from '../components/ui/AppCard.vue'
import AppChip from '../components/ui/AppChip.vue'
import AppSegmented from '../components/ui/AppSegmented.vue'
import { INTEREST_CATALOG } from '../constants/uiOptions'
import { useCommunityStore } from '../stores/communityStore'
import type { FacultyId, StudentPeer } from '../types/community'

const communityStore = useCommunityStore()

const activeTab = ref<'discover' | 'connections'>('discover')

const tabOptions = computed(() => {
  const badgeCount =
    communityStore.incomingRequests.length + communityStore.connectedStudents.length
  return [
    { value: 'discover', label: 'Descopera' },
    { value: 'connections', label: `Conexiuni (${badgeCount})` },
  ]
})

// Filtre Descopera
type FacultyFilter = 'all' | 'mine' | FacultyId | 'other'
const selectedFacultyFilter = ref<FacultyFilter>('all')
const selectedInterestFilter = ref<string>('all')

const facultyFilterChips: { value: FacultyFilter; label: string }[] = [
  { value: 'all', label: 'Toate' },
  { value: 'mine', label: 'Facultatea mea' },
  { value: 'fmi', label: 'FMI' },
  { value: 'fsega', label: 'FSEGA' },
  { value: 'drept', label: 'Drept' },
  { value: 'other', label: 'Altele' },
]

const filteredStudents = computed(() => {
  const myFaculty = communityStore.myProfile?.facultyId ?? 'fmi'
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
    return true
  })

  return [...list].sort((a, b) => {
    const scoreA =
      a.matchScore ??
      ((a.facultyId === myFaculty ? 10 : 0) + communityStore.getCommonInterests(a).length)
    const scoreB =
      b.matchScore ??
      ((b.facultyId === myFaculty ? 10 : 0) + communityStore.getCommonInterests(b).length)
    return scoreB - scoreA
  })
})

function isCommonInterest(interest: string): boolean {
  return communityStore.myProfile?.interests.includes(interest) ?? false
}

function getLastMessagePreview(studentId: string): string {
  const msgs = communityStore.messagesByStudentId[studentId]
  if (!msgs || msgs.length === 0) {
    return 'Niciun mesaj inca. Saluta-l!'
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

const quickReplies = [
  'Mergem la o cafea intre cursuri?',
  'Esti pe la facultate azi?',
  'Ne vedem la o sesiune de invatat?',
]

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

async function sendChatMessage(textOverride?: string) {
  if (!activeChatPeerId.value) return
  const msg = (textOverride ?? chatInput.value).trim()
  if (!msg) return
  try {
    await communityStore.sendMessage(activeChatPeerId.value, msg)
    if (!textOverride) {
      chatInput.value = ''
    }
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
      <div class="header-top">
        <div>
          <h1 class="main-title">Studenti UBB</h1>
          <p class="subtitle">Cunoaste colegi dupa facultate si interese</p>
        </div>
      </div>

      <div class="tabs-wrapper">
        <AppSegmented v-model="activeTab" :options="tabOptions" />
      </div>
    </header>

    <!-- Stare incarcare / eroare -->
    <AppCard v-if="communityStore.isLoading && !communityStore.isLoaded" class="empty-state">
      <Users :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Se incarca comunitatea...</p>
      <p class="empty-text">Preluam profilul si colegii din backend.</p>
    </AppCard>

    <AppCard v-else-if="communityStore.error && !communityStore.isLoaded" class="empty-state">
      <Users :size="28" :stroke-width="1.75" class="muted-icon" />
      <p class="empty-title">Nu am putut incarca comunitatea</p>
      <p class="empty-text">{{ communityStore.error }}</p>
      <AppButton variant="primary" class="compact-btn" @click="communityStore.fetchAll(true)">
        Reincearca
      </AppButton>
    </AppCard>

    <!-- TAB 1: DESCOPERA -->
    <template v-else-if="activeTab === 'discover'">
      <div class="filters-section">
        <div class="chip-row">
          <AppChip
            v-for="fac in facultyFilterChips"
            :key="fac.value"
            :active="selectedFacultyFilter === fac.value"
            @click="selectedFacultyFilter = fac.value"
          >
            {{ fac.label }}
          </AppChip>
        </div>

        <div class="chip-row secondary-chips">
          <AppChip
            :active="selectedInterestFilter === 'all'"
            class="mini-chip"
            @click="selectedInterestFilter = 'all'"
          >
            Toate interesele
          </AppChip>
          <AppChip
            v-for="interest in INTEREST_CATALOG"
            :key="interest"
            :active="selectedInterestFilter === interest"
            class="mini-chip"
            @click="selectedInterestFilter = interest"
          >
            {{ interest }}
          </AppChip>
        </div>
      </div>

      <div class="list-summary">
        <span>{{ filteredStudents.length }} studenti compatibili</span>
        <span v-if="actionError" class="inline-error">{{ actionError }}</span>
      </div>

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
              dot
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
              <AppBadge variant="live" dot>Conectat</AppBadge>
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
                <span>Accepta cererea</span>
              </AppButton>
            </template>

            <template v-else-if="student.status === 'pending'">
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(student.id)"
              >
                <span>Cerere trimisa • Anuleaza</span>
              </AppButton>
            </template>

            <template v-else>
              <AppButton
                variant="primary"
                class="compact-btn"
                @click="handleSendRequest(student.id)"
              >
                <UserPlus :size="14" :stroke-width="2.3" />
                <span>Conecteaza-te</span>
              </AppButton>
            </template>
          </div>
        </AppCard>
      </div>

      <AppCard v-else class="empty-state">
        <Users :size="28" :stroke-width="1.75" class="muted-icon" />
        <p class="empty-title">Niciun student pe aceste filtre</p>
        <p class="empty-text">Schimba facultatea sau interesul pentru a vedea mai multi colegi.</p>
      </AppCard>
    </template>

    <!-- TAB 2: CONEXIUNI -->
    <template v-else>
      <section v-if="communityStore.incomingRequests.length" class="conn-section">
        <h2 class="section-heading">Cereri primite ({{ communityStore.incomingRequests.length }})</h2>
        <div class="students-list">
          <AppCard
            v-for="req in communityStore.incomingRequests"
            :key="req.id"
            accent="bus"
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
                <span>Accepta</span>
              </AppButton>
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(req.id)"
              >
                <span>Ignora</span>
              </AppButton>
            </div>
          </AppCard>
        </div>
      </section>

      <section class="conn-section">
        <h2 class="section-heading">Colegi conectati ({{ communityStore.connectedStudents.length }})</h2>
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
        <AppCard v-else class="empty-state">
          <UserCheck :size="26" :stroke-width="1.75" class="muted-icon" />
          <p class="empty-title">Inca nu ai conexiuni</p>
          <p class="empty-text">Trimite o cerere din tab-ul Descopera sau accepta cererile primite.</p>
        </AppCard>
      </section>

      <section v-if="communityStore.pendingRequests.length" class="conn-section">
        <h2 class="section-heading">Cereri trimise ({{ communityStore.pendingRequests.length }})</h2>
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
                <p class="student-faculty">{{ pend.facultyLabel }} • In asteptare</p>
              </div>
              <AppButton
                variant="outline"
                class="compact-btn"
                @click="handleRemoveConnection(pend.id)"
              >
                <span>Anuleaza</span>
              </AppButton>
            </div>
          </AppCard>
        </div>
      </section>
    </template>

    <!-- Modala Chat -->
    <div
      v-if="activeChatPeer"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Conversatie student"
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
            aria-label="Inchide chat"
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

        <div class="quick-replies">
          <button
            v-for="qr in quickReplies"
            :key="qr"
            type="button"
            class="quick-reply-chip"
            @click="sendChatMessage(qr)"
          >
            {{ qr }}
          </button>
        </div>

        <form class="chat-input-form" @submit.prevent="sendChatMessage()">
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

.tabs-wrapper {
  margin-top: 12px;
}

.filters-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.chip-row {
  display: flex;
  gap: 8px;
  margin: 0 -16px;
  padding: 2px 16px;
  overflow-x: auto;
  scrollbar-width: none;
}

.chip-row::-webkit-scrollbar {
  display: none;
}

.mini-chip {
  min-height: 32px;
  padding: 5px 12px;
  font-size: 0.76rem;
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

.section-heading {
  font-size: 0.92rem;
  font-weight: 800;
  color: var(--color-text-main);
  margin-bottom: 10px;
  padding: 0 2px;
}

.conn-row {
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
  max-width: 260px;
}

/* Chat Modal */
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.45);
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
  width: 32px;
  height: 32px;
  border-radius: var(--radius-full);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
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

.quick-replies {
  display: flex;
  gap: 6px;
  padding: 6px 12px;
  overflow-x: auto;
  scrollbar-width: none;
  border-top: 1px solid var(--color-border-subtle);
}

.quick-replies::-webkit-scrollbar {
  display: none;
}

.quick-reply-chip {
  border: 1px solid var(--color-border);
  background: var(--color-bg);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  padding: 5px 10px;
  font-size: 0.72rem;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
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
}
</style>
