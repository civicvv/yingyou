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
  <div class="app-shell app-shell-sidebar">
    <aside class="app-sidebar">
      <RouterLink to="/courses" class="brand" aria-label="英语关关过 · 英语整句打字训练">
        <img src="@/assets/penguin.svg" alt="" width="48" height="50" />
        英语关关过
      </RouterLink>

      <nav class="side-nav" aria-label="主要导航">
        <RouterLink class="side-link" to="/courses" :class="{ 'router-link-active': $route.name === 'course-detail' }">
          <span class="side-link-icon side-link-icon-learn"><Icon name="home" /></span>
          <span>学习</span>
        </RouterLink>
        <RouterLink class="side-link" to="/overview">
          <span class="side-link-icon side-link-icon-practice"><Icon name="practice" /></span>
          <span>练习基地</span>
        </RouterLink>
        <RouterLink class="side-link" to="/quests">
          <span class="side-link-icon side-link-icon-quests"><Icon name="quest" /></span>
          <span>特别任务</span>
        </RouterLink>
        <RouterLink class="side-link" to="/shop">
          <span class="side-link-icon side-link-icon-shop"><Icon name="shop" /></span>
          <span>宝石小店</span>
        </RouterLink>
        <RouterLink class="side-link" to="/account">
          <span class="side-link-icon side-link-icon-profile"><Icon name="profile" /></span>
          <span>个人档案</span>
        </RouterLink>
      </nav>

      <div class="identity side-identity">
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
    </aside>

    <div class="app-column">
      <p v-if="error" class="identity-error">{{ error }}</p>

      <main class="app-main">
        <RouterView />
      </main>
    </div>
  </div>
</template>
