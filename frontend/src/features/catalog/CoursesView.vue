<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import StudyPlanPanel from '@/features/plan/StudyPlanPanel.vue'
import { fetchMyCourses, percentText, type MyCourse } from '@/features/progress/api'
import type { CourseSummary } from '@/shared/api/types'
import { examTrackLabel, fetchCourses } from './api'
import Icon from '@/shared/Icon.vue'

const identity = useIdentityStore()
const { kind } = storeToRefs(identity)

const courses = ref<CourseSummary[]>([])
const myCourses = ref<MyCourse[]>([])
const loading = ref(true)
const myCoursesLoading = ref(false)
const error = ref<string | null>(null)

const planPanel = ref<InstanceType<typeof StudyPlanPanel> | null>(null)

async function startToday() {
  await planPanel.value?.startToday()
}

const myCoursesById = computed(() => {
  const map = new Map<string, MyCourse>()
  for (const course of myCourses.value) {
    map.set(course.courseId, course)
  }
  return map
})

const unstudiedCourses = computed(() =>
  courses.value.filter((course) => !myCoursesById.value.has(course.id)),
)

onMounted(async () => {
  await loadCourses()
})

watch(kind, async (value) => {
  if (value === 'GUEST' || value === 'ACCOUNT') {
    await loadMyCourses()
  } else if (value === 'ANONYMOUS') {
    myCourses.value = []
  }
})

async function loadCourses() {
  loading.value = true
  error.value = null
  try {
    courses.value = await fetchCourses()
    await identity.loadSession()
    if (identity.kind === 'GUEST' || identity.kind === 'ACCOUNT') {
      await loadMyCourses()
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '无法加载课程'
  } finally {
    loading.value = false
  }
}

async function loadMyCourses() {
  myCoursesLoading.value = true
  try {
    myCourses.value = await fetchMyCourses()
  } catch {
    myCourses.value = []
  } finally {
    myCoursesLoading.value = false
  }
}
</script>

<template>
  <section class="page">
    <header class="page-heading course-hero">
      <img src="@/assets/penguin.svg" alt="" class="hero-mascot" />
      <h1>从一门短课开始</h1>
      <p class="lede">看中文，敲英文。每天练几句，表达更自然。</p>
      <div class="page-actions">
        <button type="button" class="button hero-start" @click="startToday">
          <Icon name="target" />开始今日学习
        </button>
        <RouterLink class="button button-ghost" to="/assessment">
          <Icon name="quiz" />重新进行水平测试
        </RouterLink>
      </div>
    </header>

    <StudyPlanPanel ref="planPanel" />

    <h2 class="course-list-title">我的课程</h2>

    <p v-if="myCoursesLoading || loading" class="notice">正在加载我的课程…</p>
    <p v-else-if="kind === 'ANONYMOUS' || myCourses.length === 0" class="notice">
      还没有学习过的课程。从下方全部课程选择一门开始练习，学习过的课程会显示在这里。
    </p>
    <ul v-else class="course-list">
      <li v-for="course in myCourses" :key="course.courseId" class="course-card">
        <img src="@/assets/books.svg" alt="" class="course-art" />
        <div class="course-card-body">
          <div class="course-meta">
            <span class="track-tag">{{ examTrackLabel(course.examTrack) }}</span>
            <Icon name="layers" /> {{ course.lessonCount }} 个课节
          </div>
          <h3>{{ course.title }}</h3>
          <p class="course-summary">{{ course.summary }}</p>
          <p class="course-progress">
            已完成 {{ course.completedLessonCount }} / {{ course.lessonCount }} 课节 ·
            {{ percentText(course.completionRate) }}
          </p>
        </div>
        <div class="course-card-actions">
          <RouterLink
            v-if="course.continueSessionId"
            class="button"
            :to="{ name: 'practice', params: { sessionId: course.continueSessionId } }"
          >
            继续练习
          </RouterLink>
          <RouterLink
            v-if="course.lastCompletedSessionId"
            class="button button-ghost"
            :to="{ name: 'practice-result', params: { sessionId: course.lastCompletedSessionId } }"
          >
            上次结果
          </RouterLink>
          <RouterLink
            class="button button-ghost"
            :to="{ name: 'course-detail', params: { courseId: course.courseId } }"
          >
            查看课节 <Icon name="arrow" />
          </RouterLink>
        </div>
      </li>
    </ul>

    <h2 class="course-list-title">全部课程</h2>

    <p v-if="loading" class="notice">正在加载课程…</p>
    <p v-else-if="error" class="notice notice-error">{{ error }}</p>
    <p v-else-if="unstudiedCourses.length === 0" class="notice">暂无尚未开始的其他课程。</p>

    <ul v-else class="course-list">
      <li v-for="course in unstudiedCourses" :key="course.id" class="course-card">
        <img src="@/assets/books.svg" alt="" class="course-art" />
        <div class="course-card-body">
          <div class="course-meta">
            <span class="track-tag">{{ examTrackLabel(course.examTrack) }}</span>
            <Icon name="layers" /> {{ course.lessonCount }} 个课节
          </div>
          <h3>{{ course.title }}</h3>
          <p class="course-summary">{{ course.summary }}</p>
        </div>
        <div class="course-card-actions">
          <RouterLink
            class="button button-ghost"
            :to="{ name: 'course-detail', params: { courseId: course.id } }"
          >
            查看课节 <Icon name="arrow" />
          </RouterLink>
        </div>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.hero-start {
  padding: 0.95rem 2rem;
  border-radius: 18px;
  font-size: 1.12rem;
}

.hero-start svg {
  width: 24px;
  height: 24px;
}
</style>
