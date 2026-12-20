<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { onMounted } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { useIdentityStore } from '@/features/account/identity'
import Icon from '@/shared/Icon.vue'

const identity = useIdentityStore()
const { kind, nickname, email, loading, error } = storeToRefs(identity)

onMounted(() => {
  void identity.loadSession()
})

</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink to="/courses" class="brand" aria-label="英游 · 英语整句打字训练">
        <img src="@/assets/penguin.svg" alt="" width="48" height="50" />
        英游
      </RouterLink>

      <nav aria-label="主要导航">
        <RouterLink class="header-link" to="/courses" :class="{ 'router-link-active': $route.name === 'course-detail' }">
          <Icon name="book" />课程
        </RouterLink>
        <RouterLink class="header-link" to="/overview"><Icon name="chart" />学习概览</RouterLink>
        <RouterLink class="header-link" to="/assessment" :class="{ 'router-link-active': $route.name === 'assessment-result' || $route.name === 'vocabulary-assessment' }">
          <Icon name="quiz" />水平测试
        </RouterLink>
        <RouterLink class="header-link" to="/personalized"><Icon name="target" />定制练习</RouterLink>
      </nav>
      <div class="identity">
        <span v-if="kind === 'UNKNOWN'" class="identity-text">正在识别身份</span>
        <template v-else-if="kind === 'GUEST'">
          <span class="identity-text">访客</span>
          <RouterLink class="button button-ghost button-small" to="/login">登录</RouterLink>
        </template>
        <RouterLink v-else-if="kind === 'ACCOUNT'" class="header-link" to="/account">
          {{ nickname || email || '我的账号' }}
        </RouterLink>
        <template v-else>
          <RouterLink class="button button-ghost button-small" :disabled="loading" to="/login">登录</RouterLink>
          <RouterLink class="button button-small" to="/register">注册</RouterLink>
        </template>
      </div>
    </header>

    <p v-if="error" class="identity-error">{{ error }}</p>

    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
