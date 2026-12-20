<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import Icon from '@/shared/Icon.vue'
import { useIdentityStore } from '@/features/account/identity'
import { newRequestId } from '@/shared/api/requestId'
import {
  createPersonalizedSession,
  examTracks,
  fetchPreferences,
  updatePreferences,
  type LearningPreferences,
  type PersonalizedBatch,
} from './api'

const identity = useIdentityStore()
const router = useRouter()
const preferences = ref<LearningPreferences | null>(null)
const batch = ref<PersonalizedBatch | null>(null)
const selectedTrack = ref('GENERAL')
const difficultyMode = ref<'AUTO' | 'MANUAL'>('AUTO')
const manualDifficulty = ref('D1')
const loading = ref(true)
const busy = ref(false)
const message = ref<string | null>(null)
const error = ref<string | null>(null)

const modes = [
  { code: 'AUTO', label: '自动调整' },
  { code: 'MANUAL', label: '手动指定' },
]
const difficulties = ['D1', 'D2', 'D3', 'D4']

onMounted(async () => {
  try {
    await identity.ensureGuest()
    await loadPreferences()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法读取学习偏好'
  } finally {
    loading.value = false
  }
})

async function loadPreferences() {
  preferences.value = await fetchPreferences()
  selectedTrack.value = preferences.value.examTrack
  difficultyMode.value = preferences.value.manualDifficulty ? 'MANUAL' : 'AUTO'
  manualDifficulty.value = preferences.value.manualDifficulty ?? preferences.value.effectiveDifficulty
}

async function save() {
  if (!preferences.value) return
  busy.value = true
  message.value = null
  error.value = null
  try {
    preferences.value = await updatePreferences({
      requestId: newRequestId(),
      revision: preferences.value.revision,
      examTrack: selectedTrack.value,
      difficultyMode: difficultyMode.value,
      manualDifficulty: difficultyMode.value === 'MANUAL' ? manualDifficulty.value : undefined,
    })
    message.value = '偏好已保存，将用于下一批练习。'
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败，请重试'
  } finally {
    busy.value = false
  }
}

async function start() {
  busy.value = true
  message.value = null
  error.value = null
  try {
    batch.value = await createPersonalizedSession({
      requestId: newRequestId(),
      examTrack: selectedTrack.value,
    })
    await router.push({ name: 'practice', params: { sessionId: batch.value.session.id } })
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法创建定制练习'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="page personalized-page">
    <header class="page-heading">
      <p class="eyebrow">定制练习</p>
      <h1>想练哪类英语？</h1>
      <p class="lede">选择备考目标和难度，每次练习 10 句，随时可以回来继续。</p>
    </header>

    <p v-if="error" class="notice notice-error" role="alert">{{ error }}</p>
    <p v-if="loading" class="notice">正在读取学习偏好…</p>
    <template v-else-if="preferences">
      <p v-if="message" class="notice">{{ message }}</p>

      <dl class="stat-grid">
        <div class="stat-card">
          <dt>当前目标</dt>
          <dd class="stat-card-text">{{ examTracks.find((item) => item.code === preferences?.examTrack)?.label ?? preferences?.examTrack }}</dd>
        </div>
        <div class="stat-card">
          <dt>词汇档</dt>
          <dd>{{ preferences.vocabBand }}</dd>
        </div>
        <div class="stat-card">
          <dt>整句难度</dt>
          <dd>{{ preferences.effectiveDifficulty }}</dd>
        </div>
        <div class="stat-card">
          <dt>起始建议</dt>
          <dd>{{ preferences.autoDifficulty }}</dd>
        </div>
      </dl>

      <p v-if="!preferences.lastAssessmentAt" class="notice">
        还没有词汇测评结果，当前按 V1 / D1 起步。
        <RouterLink to="/assessment">先测词汇</RouterLink>
      </p>

      <div class="preference-form">
        <fieldset :disabled="busy">
          <legend>备考目标</legend>
          <div class="choices">
            <label v-for="track in examTracks" :key="track.code">
              <input v-model="selectedTrack" type="radio" name="track" :value="track.code" />
              <span><Icon name="check" />{{ track.label }}</span>
            </label>
          </div>
        </fieldset>
        <fieldset :disabled="busy">
          <legend>难度模式</legend>
          <div class="choices">
            <label v-for="mode in modes" :key="mode.code">
              <input v-model="difficultyMode" type="radio" name="mode" :value="mode.code" />
              <span><Icon name="check" />{{ mode.label }}</span>
            </label>
          </div>
        </fieldset>
        <fieldset v-if="difficultyMode === 'MANUAL'" :disabled="busy">
          <legend>指定难度</legend>
          <div class="choices">
            <label v-for="(level, index) in difficulties" :key="level">
              <input v-model="manualDifficulty" type="radio" name="difficulty" :value="level" />
              <span>
                <svg width="26" height="24" aria-hidden="true">
                  <rect v-for="n in 4" :key="n" :x="6 * n - 6" :y="22 - 5 * n" width="4.5"
                    :height="5 * n" rx="1.5" :fill="n <= index + 1 ? '#109de9' : '#c4e3f5'" />
                </svg>
                {{ level }}
              </span>
            </label>
          </div>
        </fieldset>
      </div>

      <div class="page-actions">
        <button type="button" class="button button-ghost" :disabled="busy" @click="save">保存偏好</button>
        <button type="button" class="button" :disabled="busy" @click="start">开始下一批</button>
        <RouterLink v-if="preferences.lastAssessmentAt" class="button button-ghost" to="/assessment">重新测词汇</RouterLink>
      </div>

      <div v-if="batch" class="notice">
        本批 {{ batch.actualCount }} 题：{{ batch.reasons.join('；') }}
        <span v-if="batch.fallbackReason">（{{ batch.fallbackReason }}）</span>
      </div>
    </template>
  </section>
</template>

<style scoped>
.preference-form {
  display: grid;
  gap: 1.5rem;
}

fieldset {
  padding: 0;
  margin: 0;
  border: 0;
  min-width: 0;
}

legend {
  font-weight: 700;
  margin-bottom: 0.6rem;
}

.choices {
  display: flex;
  flex-wrap: wrap;
  gap: 0.8rem;
}

label {
  position: relative;
  cursor: pointer;
}

input {
  position: absolute;
  opacity: 0;
  inset: 0;
  margin: 0;
  cursor: inherit;
}

label span {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.55rem;
  padding: 0.7rem 1.25rem;
  font-weight: 700;
  border: 2px solid var(--edge, var(--line));
  border-radius: 15px;
  background: white;
  box-shadow: 0 4px var(--edge, var(--line));
  transition: background 150ms, transform 120ms, border-color 150ms, box-shadow 150ms;
}

label:hover span { --edge: #93d2ff; }
label:active span { transform: translateY(3px); box-shadow: none; }

input:focus-visible + span { outline: 3px solid var(--accent); outline-offset: 4px; }

input:checked + span {
  --edge: #5bbfff;
  background: var(--accent-soft);
  color: var(--accent-strong);
  animation: select-tag 300ms ease-out;
}

span :deep(svg[viewBox]) {
  width: 19px;
  height: 19px;
  padding: 1px;
  color: transparent;
  border-radius: 50%;
  background: var(--bg);
  box-shadow: inset 0 0 0 2px var(--line);
}

input:checked + span :deep(svg[viewBox]) {
  background: var(--accent);
  color: white;
  box-shadow: none;
}

@keyframes select-tag {
  0% { transform: translateY(3px) scale(.98); }
  50% { transform: translateY(-2px) scale(1.035); }
}

@media (max-width: 600px) {
  .choices { display: grid; grid-template-columns: repeat(2, 1fr); }
  label span { padding-inline: 0.4rem; }
  .page-actions .button { flex: 1; white-space: nowrap; }
}
</style>
