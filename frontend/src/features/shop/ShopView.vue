<script setup lang="ts">
import { RouterLink } from 'vue-router'
import Icon from '@/shared/Icon.vue'
</script>

<template>
  <section class="page">
    <header class="page-heading">
      <p class="eyebrow">宝石小店</p>
      <h1>宝石小店</h1>
      <p class="lede">用学习赚取的宝石兑换装扮和奖励。</p>
    </header>

    <div class="shop-empty">
      <span class="shop-gem"><Icon name="shop" /></span>
      <h2>小店正在装修中</h2>
      <p>继续完成每日学习计划，宝石和商品很快就会上架。</p>
      <RouterLink class="button" to="/courses">去学习</RouterLink>
    </div>
  </section>
</template>

<style scoped>
.shop-empty {
  display: grid;
  justify-items: center;
  gap: 0.6rem;
  padding: clamp(2rem, 6vw, 3.5rem) 1.5rem;
  background: white;
  border: 2px dashed var(--line);
  border-radius: var(--radius);
  text-align: center;
}

.shop-gem {
  display: inline-grid;
  place-items: center;
  width: 72px;
  height: 72px;
  border-radius: 22px;
  background: #ffe8e8;
  color: #ff4b4b;
}

.shop-gem :deep(svg) {
  width: 38px;
  height: 38px;
}

.shop-empty h2 {
  margin: 0.4rem 0 0;
}

.shop-empty p {
  margin: 0 0 0.6rem;
  color: var(--muted);
}
</style>
