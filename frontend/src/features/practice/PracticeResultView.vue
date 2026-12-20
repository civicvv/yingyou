<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ApiError } from '@/shared/api/client'
import { examTrackLabel } from '@/features/catalog/api'
import { fetchPracticeResult, type PracticeResult } from './api'

const props = defineProps<{ sessionId: string }>()

const router = useRouter()
const result = ref<PracticeResult | null>(null)
const loading = ref(true)
const error = ref<string | null>(null)

const statusLabels: Record<string, string> = {
  PASSED_INDEPENDENT: '独立完成',
  PASSED_ASSISTED: '辅助完成',
  SKIPPED: '已跳过',
  OPEN: '未完成',
}

onMounted(async () => {
  try {
    result.value = await fetchPracticeResult(props.sessionId)
  } catch (cause) {
    if (cause instanceof ApiError && cause.status === 409) {
      await router.replace({ name: 'practice', params: { sessionId: props.sessionId } })
      return
    }
    error.value = cause instanceof Error ? cause.message : '无法读取本节结果'
  } finally {
    loading.value = false
  }
})

function accuracyText(value: number) {
  return `${Math.round(value * 100)}%`
}

function barWidth(value: number) {
  return `${Math.max(0, Math.min(100, value / 100))}%`
}
</script>

<template>
  <section class="page result-page">
    <RouterLink
      class="back-link"
      :to="result?.courseId ? `/courses/${result.courseId}` : '/courses'"
    >
      返回课程
    </RouterLink>

    <p v-if="loading" class="notice">正在整理本节结果…</p>
    <p v-else-if="error" class="notice notice-error">{{ error }}</p>

    <template v-else-if="result">
      <header class="page-heading">
        <p class="eyebrow">{{ result.lessonTitle ?? '整句练习' }}</p>
        <h1>本节结果</h1>
        <p class="lede">共 {{ result.total }} 题，首答正确率 {{ accuracyText(result.firstTryAccuracy) }}。</p>
      </header>

      <div v-if="result.examTrack" class="notice">
        定制批次 · {{ examTrackLabel(result.examTrack) }} · 词汇档 {{ result.vocabBand }}
        · 起始难度 {{ result.baselineDifficulty }}
        <span v-if="result.nextDifficultySuggestion"> · 下批建议 {{ result.nextDifficultySuggestion }}</span>
        <RouterLink class="button button-small" to="/goal">重新选择目标</RouterLink>
      </div>

      <dl class="stat-grid">
        <div class="stat-card">
          <dt>题数</dt>
          <dd>{{ result.total }}</dd>
        </div>
        <div class="stat-card">
          <dt>独立完成</dt>
          <dd>{{ result.independentCount }}</dd>
        </div>
        <div class="stat-card">
          <dt>辅助完成</dt>
          <dd>{{ result.assistedCount }}</dd>
        </div>
        <div class="stat-card">
          <dt>跳过</dt>
          <dd>{{ result.skippedCount }}</dd>
        </div>
        <div class="stat-card">
          <dt>首答正确率</dt>
          <dd>{{ accuracyText(result.firstTryAccuracy) }}</dd>
        </div>
      </dl>

      <ol class="result-list">
        <li v-for="item in result.items" :key="item.position" class="result-row">
          <span class="lesson-index">{{ item.position }}</span>
          <div class="result-main">
            <div class="result-topline">
              <span class="result-status" :data-status="item.status">
                {{ statusLabels[item.status] ?? item.status }}
              </span>
              <span v-if="item.firstTryCorrect" class="result-badge">首答正确</span>
              <span v-if="item.hintUsed" class="result-badge result-badge--muted">用过提示</span>
              <span v-if="item.answerRevealed" class="result-badge result-badge--muted">看过答案</span>
            </div>
            <p class="result-prompt">{{ item.promptZh }}</p>
            <p class="result-answer">{{ item.canonicalEn }}</p>
            <p class="result-meta">作答 {{ item.attemptCount }} 次</p>
          </div>
        </li>
      </ol>

      <section v-if="result.reward" class="reward-section" aria-label="本次练习奖励">
        <div class="reward-card ability-card">
          <div class="reward-head">
            <h2>能力增长</h2>
            <span class="reward-scale">能力分满分 10000（测评得分 ×100）</span>
          </div>
          <p v-if="!result.reward.hasAssessment" class="reward-hint">
            还没有能力基线，完成 <RouterLink to="/assessment">水平测试</RouterLink> 后会按测评得分开始累计。
          </p>
          <ul class="ability-list">
            <li v-for="ability in result.reward.abilities" :key="ability.axis" class="ability-row">
              <div class="ability-top">
                <strong>{{ ability.label }}</strong>
                <span class="ability-value">
                  {{ ability.before }} → {{ ability.after }}
                  <span v-if="ability.gain > 0" class="ability-delta">+{{ ability.gain }}</span>
                </span>
              </div>
              <div
                class="ability-track"
                role="img"
                :aria-label="`${ability.label} 从 ${ability.before} 增长到 ${ability.after}`"
              >
                <span class="ability-fill" :style="{ width: barWidth(ability.after) }"></span>
                <span class="ability-marker" :style="{ left: barWidth(ability.before) }"></span>
              </div>
            </li>
          </ul>
        </div>

        <div class="reward-card coin-card">
          <div class="reward-head">
            <h2>金币奖励</h2>
          </div>
          <p class="coin-earned">+{{ result.reward.coinsEarned }}<span>金币</span></p>
          <p class="coin-balance">当前金币：{{ result.reward.coinBalance }}</p>
          <p class="reward-hint">
            按答对题目的难度和数量发放：D1 +10、D2 +20、D3 +30、D4 +40 金币，答错的题不计入。
          </p>
        </div>
      </section>
    </template>
  </section>
</template>

<style scoped>
.reward-section {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr);
  gap: 1rem;
  margin-top: 1.25rem;
}

.reward-card {
  background: white;
  border: 2px solid var(--line);
  border-radius: var(--radius);
  padding: clamp(1rem, 2.5vw, 1.5rem);
}

.reward-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.5rem;
  margin-bottom: 0.75rem;
}

.reward-head h2 {
  margin: 0;
  font-size: 1.15rem;
}

.reward-scale,
.reward-hint {
  color: var(--muted);
  font-size: 0.85rem;
}

.reward-hint {
  margin: 0.25rem 0 0;
  line-height: 1.5;
}

.ability-list {
  display: grid;
  gap: 0.7rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.ability-row {
  display: grid;
  gap: 0.3rem;
}

.ability-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  font-size: 0.9rem;
}

.ability-value {
  color: var(--muted);
  white-space: nowrap;
}

.ability-delta {
  display: inline-block;
  margin-left: 0.3rem;
  padding: 0.05rem 0.4rem;
  border-radius: 999px;
  background: #e5f8e8;
  color: #1a8f3c;
  font-weight: 800;
  font-size: 0.8rem;
}

.ability-track {
  position: relative;
  height: 0.65rem;
  border-radius: 999px;
  background: #e9f0f7;
  overflow: visible;
}

.ability-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #36b6ff, #1693ef);
}

.ability-marker {
  position: absolute;
  top: -0.15rem;
  width: 2px;
  height: 0.95rem;
  border-radius: 2px;
  background: #ffb020;
  transform: translateX(-1px);
}

.coin-earned {
  margin: 0.25rem 0 0.5rem;
  color: #e59a00;
  font-size: 2rem;
  font-weight: 900;
}

.coin-earned span {
  margin-left: 0.35rem;
  font-size: 0.95rem;
  color: var(--muted);
  font-weight: 700;
}

.coin-balance {
  margin: 0 0 0.75rem;
  font-weight: 800;
}

@media (max-width: 720px) {
  .reward-section {
    grid-template-columns: 1fr;
  }
}
</style>
