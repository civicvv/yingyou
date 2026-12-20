<script setup lang="ts">
import { RouterLink } from 'vue-router'
import Icon from '@/shared/Icon.vue'
</script>

<template>
  <section class="page">
    <header class="page-heading">
      <p class="eyebrow">特别任务</p>
      <h1>特别任务</h1>
      <p class="lede">调整目标或挑战水平测试，让每日学习计划更贴合你。</p>
    </header>

    <ul class="quest-list">
      <li class="quest-card">
        <span class="quest-icon quest-icon-blue"><Icon name="quiz" /></span>
        <div class="quest-body">
          <h2>水平测试</h2>
          <p>用六项能力测评找到薄弱项，按得分匹配题目难度和每日计划。</p>
        </div>
        <RouterLink class="button" to="/assessment">开始测试</RouterLink>
      </li>
      <li class="quest-card">
        <span class="quest-icon quest-icon-yellow"><Icon name="target" /></span>
        <div class="quest-body">
          <h2>重新选择目标</h2>
          <p>换一个学习目标，自己选择语言水平或通过测试重新评估。</p>
        </div>
        <RouterLink class="button button-ghost" to="/goal">选择目标</RouterLink>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.quest-list {
  display: grid;
  gap: 1rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.quest-card {
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 1.1rem 1.25rem;
  background: white;
  border: 2px solid var(--line);
  border-radius: var(--radius);
}

.quest-icon {
  display: inline-grid;
  place-items: center;
  width: 54px;
  height: 54px;
  border-radius: 16px;
  flex-shrink: 0;
}

.quest-icon-blue {
  background: #e3f4ff;
  color: var(--accent);
}

.quest-icon-yellow {
  background: #fff4cc;
  color: #e0a000;
}

.quest-body {
  flex: 1;
  min-width: 0;
}

.quest-body h2 {
  margin: 0 0 0.2rem;
  font-size: 1.15rem;
}

.quest-body p {
  margin: 0;
  color: var(--muted);
  font-size: 0.92rem;
}

@media (max-width: 640px) {
  .quest-card {
    flex-wrap: wrap;
  }

  .quest-card .button {
    width: 100%;
    text-align: center;
  }
}
</style>
