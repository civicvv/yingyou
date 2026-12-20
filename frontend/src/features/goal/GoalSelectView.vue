<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import { goals } from '@/features/assessment/level'
import { submitSelfLevel } from '@/features/plan/api'
import Icon from '@/shared/Icon.vue'

type Step = 'GOAL' | 'METHOD' | 'LEVEL'

const router = useRouter()
const identity = useIdentityStore()

const step = ref<Step>('GOAL')
const selectedGoalCode = ref<string | null>(null)
const selectedMethod = ref<'SELF' | 'TEST' | null>(null)
const selectedLevel = ref<'D1' | 'D2' | 'D3' | 'D4' | null>(null)
const busy = ref(false)
const error = ref<string | null>(null)

const selectedGoal = computed(() => goals.find((goal) => goal.code === selectedGoalCode.value) ?? null)

const speech = computed(() => {
  if (step.value === 'GOAL') {
    return '先选一个你想练习的英语目标吧？'
  }
  if (step.value === 'METHOD') {
    return '来看看我们从哪儿开始吧？'
  }
  return '你现在的英语水平更接近哪一种？'
})

const levels: { code: 'D1' | 'D2' | 'D3' | 'D4'; name: string; summary: string }[] = [
  { code: 'D1', name: '入门', summary: '认识常用词，还不太会组织完整句子' },
  { code: 'D2', name: '基础', summary: '能读懂简单句子，会写常见短句' },
  { code: 'D3', name: '进阶', summary: '能读懂较长文章，表达比较复杂的意思' },
  { code: 'D4', name: '高级', summary: '能流畅阅读和写作，想打磨细节和逻辑' },
]

const canContinue = computed(() => {
  if (busy.value) {
    return false
  }
  if (step.value === 'GOAL') {
    return selectedGoalCode.value !== null
  }
  if (step.value === 'METHOD') {
    return selectedMethod.value !== null
  }
  return selectedLevel.value !== null
})

function clearError() {
  error.value = null
}

function chooseGoal(code: string) {
  selectedGoalCode.value = code
  clearError()
}

function chooseMethod(method: 'SELF' | 'TEST') {
  selectedMethod.value = method
  clearError()
}

function chooseLevel(level: 'D1' | 'D2' | 'D3' | 'D4') {
  selectedLevel.value = level
  clearError()
}

function goBack() {
  clearError()
  if (step.value === 'LEVEL') {
    step.value = 'METHOD'
  } else if (step.value === 'METHOD') {
    step.value = 'GOAL'
  }
}

async function goNext() {
  if (!canContinue.value) {
    return
  }
  clearError()
  if (step.value === 'GOAL') {
    step.value = 'METHOD'
    return
  }
  if (step.value === 'METHOD') {
    if (selectedMethod.value === 'TEST') {
      await router.push({
        name: 'assessment',
        query: selectedGoalCode.value ? { goal: selectedGoalCode.value } : {},
      })
      return
    }
    step.value = 'LEVEL'
    return
  }
  if (!selectedGoalCode.value || !selectedLevel.value) {
    return
  }
  busy.value = true
  try {
    await identity.ensureGuest()
    await submitSelfLevel({ goal: selectedGoalCode.value, level: selectedLevel.value })
    await router.push('/courses')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '生成学习计划失败，请重试'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="goal-page">
    <header class="goal-top">
      <RouterLink class="goal-close" to="/courses" aria-label="关闭并返回首页">
        <Icon name="close" />
      </RouterLink>
      <span class="goal-title">重新选择目标</span>
      <span class="goal-top-spacer" aria-hidden="true"></span>
    </header>

    <div class="goal-stage">
      <div class="mascot-row">
        <img src="@/assets/penguin.svg" alt="" class="mascot" />
        <div class="bubble">
          <p>{{ speech }}</p>
          <span v-if="step !== 'GOAL' && selectedGoal" class="goal-chip">目标：{{ selectedGoal.name }}</span>
        </div>
      </div>

      <template v-if="step === 'GOAL'">
        <div class="goal-grid" role="group" aria-label="选择学习目标">
          <button
            v-for="goal in goals"
            :key="goal.code"
            type="button"
            class="option-card"
            :class="{ selected: selectedGoalCode === goal.code }"
            :aria-pressed="selectedGoalCode === goal.code"
            @click="chooseGoal(goal.code)"
          >
            <span class="option-icon blue"><Icon name="target" /></span>
            <span class="option-text">
              <strong>{{ goal.name }}</strong>
              <span class="option-sub">{{ goal.topic }}</span>
            </span>
            <span v-if="selectedGoalCode === goal.code" class="check-mark"><Icon name="check" /></span>
          </button>
        </div>
      </template>

      <template v-else-if="step === 'METHOD'">
        <div class="option-stack" role="group" aria-label="选择确定水平的方式">
          <button
            type="button"
            class="option-card"
            :class="{ selected: selectedMethod === 'SELF' }"
            :aria-pressed="selectedMethod === 'SELF'"
            @click="chooseMethod('SELF')"
          >
            <span class="option-icon yellow"><Icon name="chart" /></span>
            <span class="option-text">
              <strong>自己选择语言水平</strong>
              <span class="option-sub">选择你目前最接近的英语水平，直接生成学习计划</span>
            </span>
            <span v-if="selectedMethod === 'SELF'" class="check-mark"><Icon name="check" /></span>
          </button>
          <button
            type="button"
            class="option-card"
            :class="{ selected: selectedMethod === 'TEST' }"
            :aria-pressed="selectedMethod === 'TEST'"
            @click="chooseMethod('TEST')"
          >
            <span class="option-icon blue"><Icon name="quiz" /></span>
            <span class="option-text">
              <strong>通过水平测试评估</strong>
              <span class="option-sub">用约 20 分钟测试六项能力，按得分推荐学习难度</span>
            </span>
            <span v-if="selectedMethod === 'TEST'" class="check-mark"><Icon name="check" /></span>
          </button>
        </div>
      </template>

      <template v-else>
        <div class="option-stack" role="group" aria-label="选择语言水平">
          <button
            v-for="level in levels"
            :key="level.code"
            type="button"
            class="option-card"
            :class="{ selected: selectedLevel === level.code }"
            :aria-pressed="selectedLevel === level.code"
            @click="chooseLevel(level.code)"
          >
            <span class="level-badge">{{ level.code }}</span>
            <span class="option-text">
              <strong>{{ level.name }}</strong>
              <span class="option-sub">{{ level.summary }}</span>
            </span>
            <span v-if="selectedLevel === level.code" class="check-mark"><Icon name="check" /></span>
          </button>
        </div>
      </template>
    </div>

    <footer class="goal-bottom">
      <button
        v-if="step !== 'GOAL'"
        type="button"
        class="button button-ghost"
        :disabled="busy"
        @click="goBack"
      >
        上一步
      </button>
      <span v-else></span>

      <button type="button" class="button goal-next" :disabled="!canContinue" @click="goNext">
        {{ busy ? '正在生成学习计划…' : '继续' }}
      </button>
    </footer>

    <p v-if="error" class="notice notice-error goal-error" role="alert">{{ error }}</p>
  </section>
</template>

<style scoped>
.goal-page {
  max-width: 640px;
  margin: 0 auto;
  min-height: calc(100vh - 190px);
  display: flex;
  flex-direction: column;
  position: relative;
}

.goal-top {
  display: grid;
  grid-template-columns: 44px 1fr 44px;
  align-items: center;
  gap: 0.5rem;
}

.goal-close {
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  color: var(--muted);
}

.goal-close:hover {
  background: var(--accent-soft);
  color: var(--accent-strong);
}

.goal-title {
  text-align: center;
  font-weight: 800;
  color: var(--muted);
}

.goal-stage {
  flex: 1;
  display: grid;
  align-content: start;
  justify-items: center;
  gap: 1.6rem;
  padding: 1.6rem 0 7rem;
}

.mascot-row {
  display: flex;
  align-items: flex-start;
  gap: 0.85rem;
  width: 100%;
  max-width: 520px;
}

.mascot {
  width: 74px;
  height: 77px;
  flex-shrink: 0;
}

.bubble {
  position: relative;
  flex: 1;
  min-width: 0;
  padding: 0.85rem 1rem;
  background: white;
  border: 2px solid var(--line);
  border-radius: 16px;
  box-shadow: 0 3px 0 var(--line);
}

.bubble::before {
  content: '';
  position: absolute;
  left: -9px;
  top: 22px;
  width: 14px;
  height: 14px;
  background: white;
  border-left: 2px solid var(--line);
  border-bottom: 2px solid var(--line);
  transform: rotate(45deg);
}

.bubble p {
  margin: 0;
  font-weight: 800;
  color: var(--ink);
}

.goal-chip {
  display: inline-block;
  margin-top: 0.4rem;
  padding: 0.15rem 0.55rem;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent-strong);
  font-size: 0.8rem;
  font-weight: 700;
}

.goal-grid,
.option-stack {
  display: grid;
  gap: 0.9rem;
  width: 100%;
  max-width: 520px;
}

.goal-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.option-card {
  display: flex;
  align-items: center;
  gap: 0.9rem;
  width: 100%;
  padding: 1rem 1.1rem;
  background: white;
  border: 2px solid var(--line);
  border-bottom-width: 4px;
  border-radius: 16px;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: border-color 150ms, background 150ms, transform 120ms;
}

.option-card:hover {
  border-color: #a9d8fb;
}

.option-card.selected {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.option-card:active {
  transform: translateY(2px);
}

.option-icon,
.level-badge {
  display: inline-grid;
  place-items: center;
  width: 52px;
  height: 52px;
  border-radius: 50%;
  flex-shrink: 0;
  font-weight: 900;
}

.option-icon.yellow {
  background: #fff4cc;
  color: #e0a000;
}

.option-icon.blue {
  background: #e5f5ff;
  color: var(--accent);
}

.level-badge {
  background: var(--accent-soft);
  color: var(--accent-strong);
  font-size: 0.95rem;
}

.option-text {
  display: grid;
  gap: 0.15rem;
  flex: 1;
  min-width: 0;
}

.option-text strong {
  font-size: 1.05rem;
}

.option-sub {
  color: var(--muted);
  font-size: 0.88rem;
  line-height: 1.45;
}

.check-mark {
  display: inline-grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--accent);
  color: white;
  flex-shrink: 0;
}

.check-mark :deep(svg) {
  width: 14px;
  height: 14px;
}

.goal-bottom {
  position: sticky;
  bottom: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 1rem 0 1.2rem;
  background: linear-gradient(180deg, rgba(245, 250, 255, 0), var(--bg) 32%);
}

.goal-next {
  min-width: 140px;
  padding-inline: 2rem;
}

.goal-error {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 5.5rem;
}

@media (max-width: 560px) {
  .goal-grid {
    grid-template-columns: 1fr;
  }

  .goal-stage {
    padding-top: 1rem;
  }

  .mascot {
    width: 60px;
    height: 63px;
  }
}
</style>
