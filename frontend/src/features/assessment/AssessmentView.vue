<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AnswerBurst from './AnswerBurst.vue'
import Icon from '@/shared/Icon.vue'
import { useRouter } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import { newRequestId } from '@/shared/api/requestId'
import { ApiError } from '@/shared/api/client'
import {
  createAssessment,
  fetchAssessment,
  submitAssessmentAnswer,
  type AnswerFeedback,
  type AssessmentSession,
} from './api'

const STORAGE_KEY = 'yingyou.assessment.session'
const identity = useIdentityStore()
const router = useRouter()
const session = ref<AssessmentSession | null>(null)
const loading = ref(true)
const error = ref<string | null>(null)
const item = computed(() => session.value?.currentItem)
const selected = ref<string | null>(null)
const feedback = ref<AnswerFeedback | null>(null)
const leaving = ref(false)
const submitting = computed(() => selected.value !== null)
const feedbackText = { CORRECT: '答对啦！', INCORRECT: '这题答错了，继续加油！', UNKNOWN: '已标记为不认识' }
const holdMs = { CORRECT: 1300, INCORRECT: 1100, UNKNOWN: 650 }
let timer: number | undefined
let disposed = false

function onKeydown(event: KeyboardEvent) {
  if (event.repeat || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return
  const option = item.value?.options[Number(event.key) - 1]
  if (option) void answer(option.id)
}

onBeforeUnmount(() => {
  disposed = true
  window.clearTimeout(timer)
  window.removeEventListener('keydown', onKeydown)
})

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  try {
    await identity.ensureGuest()
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved) {
      try {
        session.value = await fetchAssessment(saved)
      } catch (cause) {
        if (!(cause instanceof ApiError && cause.status === 404)) throw cause
      }
    }
    if (!session.value) {
      session.value = await createAssessment(newRequestId())
      localStorage.setItem(STORAGE_KEY, session.value.id)
    }
    if (!disposed && session.value.status === 'COMPLETED') {
      localStorage.removeItem(STORAGE_KEY)
      await router.replace({ name: 'assessment-result', params: { sessionId: session.value.id } })
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法开始词汇测评'
  } finally {
    loading.value = false
  }
})

async function answer(optionId?: string) {
  const current = session.value
  if (!current?.currentItem || submitting.value) return
  selected.value = optionId ?? ''
  error.value = null
  try {
    const next = await submitAssessmentAnswer(current.id, {
      requestId: newRequestId(),
      revision: current.revision,
      itemId: current.currentItem.id,
      optionId,
      unknown: !optionId,
    })
    if (disposed) return
    feedback.value = next.feedback
    timer = window.setTimeout(() => {
      leaving.value = true
      timer = window.setTimeout(() => advance(next), 160)
    }, holdMs[next.feedback] ?? 650)
  } catch (cause) {
    selected.value = null
    error.value = cause instanceof Error ? cause.message : '提交失败，请重试'
  }
}

function advance(next: AssessmentSession) {
  if (next.status === 'COMPLETED') {
    localStorage.removeItem(STORAGE_KEY)
    void router.push({ name: 'assessment-result', params: { sessionId: next.id } })
    return
  }
  session.value = next
  selected.value = null
  feedback.value = null
  leaving.value = false
}
</script>

<template>
  <section class="assessment-page" aria-label="快速测词汇">
    <p v-if="loading" class="notice">正在准备试卷…</p>
    <p v-if="error" class="notice notice-error" role="alert">{{ error }}</p>

    <template v-if="session && item">
      <div class="assessment-progress">
        <RouterLink to="/courses" aria-label="退出测评，保留进度"><Icon name="close" /></RouterLink>
        <progress aria-label="测评进度" :value="session.answeredCount + Number(!!feedback)" :max="session.total"></progress>
        <span><strong>{{ session.position }}</strong> / {{ session.total }}</span>
      </div>

      <div :key="item.id" class="question" :class="{ leaving }" :data-feedback="feedback">
        <div aria-live="polite" aria-atomic="true">
          <h1>{{ item.promptZh }}</h1>
          <div class="question-example">
            <img src="@/assets/penguin.svg" alt="" />
            <p lang="en"><strong>{{ item.word }}</strong>{{ item.contextEn }}</p>
          </div>
        </div>
        <div class="assessment-options">
          <button
            v-for="(option, index) in item.options" :key="option.id"
            type="button" class="assessment-option"
            :class="{ selected: option.id === selected }"
            :disabled="submitting" :aria-keyshortcuts="String(index + 1)"
            @click="answer(option.id)"
          >
            <span class="option-key">{{ index + 1 }}</span>
            {{ option.label }}
            <template v-if="option.id === selected">
              <Icon v-if="feedback" :name="feedback === 'CORRECT' ? 'check' : 'close'" />
              <AnswerBurst v-if="feedback === 'CORRECT'" />
            </template>
          </button>
        </div>
        <button type="button" class="skip" :disabled="submitting" @click="answer()">
          不认识 / 不确定
        </button>
      </div>
      <div role="status" class="answer-note" :data-feedback="feedback">
        {{ feedback ? feedbackText[feedback] : submitting ? '正在提交…' : '' }}
      </div>
    </template>
  </section>
</template>

<style scoped>
.assessment-page {
  width: min(100%, 820px);
  margin: auto;
}

.assessment-progress {
  display: flex;
  align-items: center;
  gap: 1.25rem;
  color: var(--muted);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.assessment-progress a {
  display: flex;
  color: #839db6;
  padding: 0.35rem;
}

.assessment-progress strong { color: var(--accent-strong); }

progress {
  appearance: none;
  flex: 1;
  min-width: 0;
  height: 16px;
  border: none;
  border-radius: 99px;
  background: var(--line);
  overflow: hidden;
}

progress::-webkit-progress-bar { background: var(--line); }
progress::-webkit-progress-value {
  border-radius: 99px;
  background: linear-gradient(#57d4ff 35%, #1ea9f9 35%);
  transition: width 400ms ease-out;
}
progress::-moz-progress-bar { background: #1ea9f9; }

.question {
  width: min(100%, 540px);
  margin: clamp(1rem, 4vh, 3rem) auto 0;
  animation: enter 260ms ease-out;
}

.question.leaving { animation: leave 170ms ease-in both; }

h1 {
  margin: 0;
  font-size: clamp(1.35rem, 3vw, 1.8rem);
  line-height: 1.4;
}

.question-example {
  display: flex;
  align-items: center;
  gap: 1.4rem;
  margin: 1.1rem 0 1.5rem;
}

.question-example img { width: 23%; }
.question-example p {
  position: relative;
  margin: 0;
  background: white;
  border: 2px solid var(--line);
  border-radius: 20px;
  padding: 0.75rem 1.25rem 1rem;
  font-size: 1.15rem;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.question-example p::before {
  content: '';
  position: absolute;
  top: 50%;
  left: -10px;
  width: 16px;
  height: 16px;
  border: solid var(--line);
  border-width: 0 0 2px 2px;
  background: white;
  transform: translateY(-50%) rotate(45deg);
}

.question-example strong {
  display: block;
  font-size: 1.55rem;
  color: var(--accent-strong);
  margin-bottom: 0.25rem;
}

.assessment-options {
  display: grid;
  gap: 1rem;
}

button {
  font: inherit;
  font-weight: 700;
  cursor: pointer;
}

button:disabled { cursor: default; opacity: 1; }

.assessment-option {
  position: relative;
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 0.8rem 1.1rem;
  font-size: 1.1rem;
  color: var(--ink);
  background: white;
  border: 2px solid var(--edge, var(--line));
  border-radius: 16px;
  box-shadow: 0 4px var(--edge, var(--line));
  transition: background 140ms, color 140ms, transform 120ms, border-color 140ms, box-shadow 140ms;
}

.option-key {
  display: grid;
  place-items: center;
  width: 1.9rem;
  height: 1.9rem;
  border-radius: 9px;
  border: 2px solid var(--edge, var(--line));
  color: var(--muted);
  font-size: 0.95rem;
}

.assessment-option > svg { margin-left: auto; }
@media (hover: hover) {
  .assessment-option:enabled:hover {
    --edge: #95d4ff;
    background: #f0faff;
    transform: translateY(-2px);
  }
}

.assessment-option:enabled:active,
.assessment-option.selected {
  --edge: #47b6ff;
  transform: translateY(3px);
  box-shadow: 0 1px var(--edge);
  background: var(--accent-soft);
  color: var(--accent-strong);
  z-index: 1;
}

.selected .option-key {
  color: white;
  background: var(--edge);
}

[data-feedback="CORRECT"] { --feedback-color: #16733b; }
[data-feedback="INCORRECT"] { --feedback-color: var(--error); }
[data-feedback="CORRECT"] .selected {
  --edge: #48c559;
  color: var(--feedback-color);
  background: #d8facd;
  animation: pop 420ms both;
}

[data-feedback="CORRECT"] img { animation: cheer 600ms ease-in-out; }

[data-feedback="INCORRECT"] .selected {
  --edge: #ff7985;
  color: var(--feedback-color);
  background: #ffe3e7;
  animation: shake 380ms ease-in-out;
}

.skip {
  display: block;
  border: none;
  background: transparent;
  margin: 1.2rem auto 0;
  padding: 0.55rem 1rem;
  color: var(--muted);
  border-radius: 12px;
}

.skip:enabled:hover, [data-feedback="UNKNOWN"] .skip {
  background: var(--accent-soft);
  color: var(--accent-strong);
}

.answer-note {
  color: var(--feedback-color, var(--accent-strong));
  text-align: center;
  min-height: 1.8rem;
  font-weight: bold;
}

@keyframes enter {
  from { opacity: 0; transform: translateX(12px); }
}
@keyframes leave {
  to { opacity: 0; transform: translateX(-12px); }
}
@keyframes pop {
  0% { transform: scale(0.97); }
  48% { transform: scale(1.04); }
  100% { transform: scale(1); }
}
@keyframes cheer {
  30% { transform: translateY(-15px) rotate(-8deg); }
  60% { transform: translateY(0) rotate(4deg); }
}
@keyframes shake {
  0%, 100% { transform: translateX(0); }
  18%, 52% { transform: translateX(-6px); }
  35%, 69% { transform: translateX(5px); }
  85% { transform: translateX(-2px); }
}

@media (max-width: 600px), (max-height: 780px) {
  .question { margin-top: 1rem; }
  .question-example { margin: 0.85rem 0 1rem; gap: 1rem; }
  .question-example img { max-width: 95px; }
  .question-example p { padding: 0.6rem 0.9rem; font-size: 1rem; }
  .question-example strong { font-size: 1.25rem; }
  .assessment-options { gap: 0.8rem; }
  .assessment-option { padding: 0.55rem 0.9rem; }
  .skip { margin-top: 0.8rem; }
}
</style>
