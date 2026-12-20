<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import { formatDateTime, percentText } from '@/features/progress/api'
import {
  difficultyText,
  fetchStudyPlan,
  planDateLabel,
  planStatusLabels,
  startPlanDay,
  type PlanDay,
  type StudyPlan,
} from './api'

const identity = useIdentityStore()
const { kind, loading: identityLoading } = storeToRefs(identity)
const router = useRouter()

const plan = ref<StudyPlan | null>(null)
const loading = ref(false)
const error = ref<string | null>(null)
const selectedDayId = ref<string | null>(null)
const startingId = ref<string | null>(null)
const startError = ref<string | null>(null)

const selectedDay = computed<PlanDay | null>(() => {
  if (!plan.value) {
    return null
  }
  return plan.value.days.find((day) => day.id === selectedDayId.value) ?? plan.value.days[0] ?? null
})

onMounted(() => {
  if (identity.kind === 'UNKNOWN') {
    void identity.loadSession()
  }
})

watch(
  kind,
  async (value) => {
    if (value === 'GUEST' || value === 'ACCOUNT') {
      await load()
    } else if (value === 'ANONYMOUS') {
      plan.value = null
      selectedDayId.value = null
      error.value = null
    }
  },
  { immediate: true },
)

async function load() {
  loading.value = true
  error.value = null
  try {
    plan.value = await fetchStudyPlan()
    const days = plan.value.days
    if (!selectedDayId.value || !days.some((day) => day.id === selectedDayId.value)) {
      selectedDayId.value = days.find((day) => day.today)?.id ?? days[0]?.id ?? null
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法加载学习计划'
  } finally {
    loading.value = false
  }
}

function selectDay(day: PlanDay) {
  selectedDayId.value = day.id
  startError.value = null
}

async function start(day: PlanDay) {
  startingId.value = day.id
  startError.value = null
  try {
    const session = await startPlanDay(day.id)
    await router.push({ name: 'practice', params: { sessionId: session.id } })
  } catch (cause) {
    startError.value = cause instanceof Error ? cause.message : '无法开始今天的学习'
  } finally {
    startingId.value = null
  }
}

async function startToday() {
  if (startingId.value) {
    return
  }
  if (!plan.value) {
    if (kind.value === 'UNKNOWN') {
      await identity.loadSession()
    }
    if (kind.value === 'GUEST' || kind.value === 'ACCOUNT') {
      await load()
    }
  }
  const day = plan.value?.days.find((item) => item.today) ?? plan.value?.days[0]
  if (!day) {
    await router.push({ name: 'assessment' })
    return
  }
  selectedDayId.value = day.id
  startError.value = null
  if (day.status === 'NOT_STARTED') {
    await start(day)
  } else if (day.status === 'IN_PROGRESS' && day.practiceSessionId) {
    await router.push({ name: 'practice', params: { sessionId: day.practiceSessionId } })
  } else if (day.status === 'COMPLETED' && day.practiceSessionId) {
    await router.push({ name: 'practice-result', params: { sessionId: day.practiceSessionId } })
  }
}

defineExpose({ startToday })
</script>

<template>
  <section class="plan-section" aria-label="学习计划">
    <div class="plan-heading">
      <div>
        <h2 class="course-list-title">学习计划</h2>
        <p class="plan-subtitle">完成水平测试后，按六项能力得分匹配题库难度，安排每天的学习题目和需要学习的单词。</p>
      </div>
      <RouterLink v-if="plan?.assessment" class="button button-ghost button-small" to="/assessment">
        重新测试
      </RouterLink>
    </div>

    <p v-if="loading || identityLoading" class="notice">正在读取学习计划…</p>
    <p v-else-if="error" class="notice notice-error">{{ error }}</p>
    <p v-else-if="!plan || !plan.assessment || plan.days.length === 0" class="notice">
      还没有学习计划。先完成<RouterLink to="/assessment">水平测试</RouterLink>，系统会为各项能力打分并生成每日学习计划。
    </p>

    <template v-else>
      <div class="plan-summary">
        <div class="plan-summary-head">
          <span class="track-tag">{{ plan.assessment.goalLabel }}</span>
          <strong>目标覆盖度 {{ plan.assessment.coverage === null ? '待补测' : plan.assessment.coverage + '%' }}</strong>
          <span class="plan-meta">测于 {{ formatDateTime(plan.assessment.createdAt) }}</span>
        </div>
        <div class="plan-abilities">
          <div v-for="item in plan.assessment.priorities" :key="item.axis" class="plan-ability">
            <span>{{ item.label }}</span>
            <strong>{{ item.score ?? '待测' }}<small>/{{ item.target }}</small></strong>
            <span class="plan-difficulty">{{ difficultyText(item.difficulty) }}</span>
          </div>
        </div>
        <p class="plan-hint">
          优先补强：{{ plan.assessment.priorities.slice(0, 2).map((item) => item.label).join('、') }}
        </p>
      </div>

      <div class="plan-day-list" role="tablist" aria-label="每日学习计划">
        <button
          v-for="day in plan.days"
          :key="day.id"
          type="button"
          class="plan-day-tab"
          :class="{ active: day.id === selectedDay?.id }"
          :aria-pressed="day.id === selectedDay?.id"
          @click="selectDay(day)"
        >
          <span class="plan-day-date">{{ day.today ? '今天' : planDateLabel(day.date) }}</span>
          <span class="plan-day-focus">{{ day.focus.map((item) => item.label).join(' · ') }}</span>
          <span class="result-status" :data-status="day.status">{{ planStatusLabels[day.status] }}</span>
        </button>
      </div>

      <div v-if="selectedDay" class="plan-day-detail">
        <div class="plan-day-head">
          <div>
            <p class="eyebrow">
              {{ selectedDay.today ? '今日学习' : planDateLabel(selectedDay.date) + ' 学习' }} · 第 {{ selectedDay.dayIndex }} 天
            </p>
            <h3>
              {{ selectedDay.focus.map((item) => `${item.label} ${difficultyText(item.difficulty)}`).join(' + ') }}
            </h3>
            <p class="plan-meta">
              预计 {{ selectedDay.estimatedMinutes }} 分钟 · {{ selectedDay.totalItems }} 题 · {{ selectedDay.words.length }} 个单词
            </p>
          </div>
          <div class="plan-actions">
            <button
              v-if="selectedDay.status === 'NOT_STARTED'"
              type="button"
              class="button"
              :disabled="startingId === selectedDay.id"
              @click="start(selectedDay)"
            >
              {{ startingId === selectedDay.id ? '正在准备…' : '开始学习' }}
            </button>
            <RouterLink
              v-else-if="selectedDay.status === 'IN_PROGRESS' && selectedDay.practiceSessionId"
              class="button"
              :to="{ name: 'practice', params: { sessionId: selectedDay.practiceSessionId ?? '' } }"
            >
              继续学习
            </RouterLink>
            <RouterLink
              v-else-if="selectedDay.status === 'COMPLETED' && selectedDay.practiceSessionId"
              class="button"
              :to="{ name: 'practice-result', params: { sessionId: selectedDay.practiceSessionId ?? '' } }"
            >
              查看结果
            </RouterLink>
          </div>
        </div>

        <p v-if="startError" class="notice notice-error" role="alert">{{ startError }}</p>

        <div v-if="selectedDay.status !== 'NOT_STARTED'" class="progress-track" aria-hidden="true">
          <span
            class="progress-fill"
            :style="{
              width: percentText(selectedDay.totalItems ? selectedDay.completedItems / selectedDay.totalItems : 0),
            }"
          ></span>
        </div>

        <div class="plan-columns">
          <div>
            <h4>学习单词</h4>
            <ul class="plan-words">
              <li v-for="word in selectedDay.words" :key="word.word">
                <strong>{{ word.word }}</strong>
                <span>{{ word.meaning }}</span>
                <small>{{ word.context }}</small>
              </li>
            </ul>
          </div>
          <div>
            <h4>练习题库（{{ selectedDay.sentences.length }} 题）</h4>
            <ol class="plan-sentences">
              <li v-for="sentence in selectedDay.sentences" :key="sentence.id">
                <span>{{ sentence.promptZh }}</span>
                <span class="plan-difficulty">{{ difficultyText(sentence.difficulty) }}</span>
              </li>
            </ol>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.plan-section {
  display: grid;
  gap: 1rem;
  margin-bottom: 2rem;
}

.plan-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}

.plan-subtitle {
  margin: 0.25rem 0 0;
  color: var(--muted);
}

.plan-summary,
.plan-day-detail {
  background: white;
  border: 2px solid var(--line);
  border-radius: var(--radius);
  padding: clamp(1rem, 2.5vw, 1.5rem);
}

.plan-summary {
  display: grid;
  gap: 0.85rem;
}

.plan-summary-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem;
}

.plan-meta {
  color: var(--muted);
  font-size: 0.9rem;
  margin: 0;
}

.plan-abilities {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(130px, 1fr));
  gap: 0.6rem;
}

.plan-ability {
  display: grid;
  gap: 0.15rem;
  padding: 0.6rem 0.75rem;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--bg);
  font-size: 0.88rem;
}

.plan-ability strong {
  font-size: 1.15rem;
}

.plan-ability small {
  color: var(--muted);
  font-weight: 400;
}

.plan-difficulty {
  display: inline-block;
  padding: 0.1rem 0.5rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent-strong);
  font-size: 0.78rem;
  font-weight: 700;
  justify-self: start;
  white-space: nowrap;
}

.plan-hint {
  margin: 0;
  color: var(--muted);
  font-size: 0.9rem;
}

.plan-day-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(130px, 1fr));
  gap: 0.6rem;
}

.plan-day-tab {
  display: grid;
  gap: 0.35rem;
  justify-items: start;
  padding: 0.75rem 0.85rem;
  border: 2px solid var(--line);
  border-radius: 16px;
  background: white;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.plan-day-tab:hover,
.plan-day-tab.active {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.plan-day-date {
  font-weight: 800;
}

.plan-day-focus {
  color: var(--muted);
  font-size: 0.82rem;
  line-height: 1.4;
}

.plan-day-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  margin-bottom: 0.75rem;
}

.plan-day-head h3 {
  margin: 0.2rem 0;
}

.plan-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.plan-columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1.25rem;
  margin-top: 1rem;
}

.plan-columns h4 {
  margin: 0 0 0.6rem;
}

.plan-words,
.plan-sentences {
  margin: 0;
  padding: 0;
  list-style: none;
  display: grid;
  gap: 0.55rem;
}

.plan-sentences {
  counter-reset: sentence;
}

.plan-words li {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 0.15rem 0.6rem;
  padding: 0.6rem 0.75rem;
  border: 1px solid var(--line);
  border-radius: 14px;
}

.plan-words strong {
  color: var(--accent-strong);
}

.plan-words small {
  grid-column: 1 / -1;
  color: var(--muted);
}

.plan-sentences li {
  counter-increment: sentence;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.55rem 0.75rem;
  border: 1px solid var(--line);
  border-radius: 14px;
}

.plan-sentences li::before {
  content: counter(sentence);
  display: inline-grid;
  place-items: center;
  min-width: 1.5rem;
  height: 1.5rem;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent-strong);
  font-size: 0.8rem;
  font-weight: 700;
}

.plan-sentences li span:first-of-type {
  flex: 1;
}

@media (max-width: 720px) {
  .plan-columns {
    grid-template-columns: 1fr;
  }
}
</style>
