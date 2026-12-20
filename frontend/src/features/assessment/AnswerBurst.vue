<script setup lang="ts">
const colors = ['#ffc320', '#188fff', '#30d099', '#9362ff', '#ff749c', '#03ccea']
const pieces = Array.from({ length: 40 }, (_, i) => {
  const side = i % 2 ? 1 : -1
  const index = Math.floor(i / 2)
  const kind = index % 4
  return {
    kind,
    style: {
      color: kind === 0 ? '#ffc320' : colors[(i * 2 + index) % colors.length],
      left: side > 0 ? '78%' : '22%',
      '--x': side * ((index * 17 + i * 3) % 62 - 30) + 'cqw',
      '--y': -(55 + (index * 67 + i * 11) % 135) + 'px',
      '--turn': side * (80 + (index * 73) % 275) + 'deg',
      '--lag': (i * 37) % 135 + 'ms',
      '--duration': 820 + (i * 59) % 250 + 'ms',
    },
  }
})
</script>

<template>
  <span class="burst" aria-hidden="true">
    <span v-for="(piece, i) in pieces" :key="i" class="particle" :style="piece.style">
      <svg v-if="piece.kind === 0" viewBox="0 0 24 24" width="25" height="25">
        <path d="m12 2 3 6 7 1-5 5 1 7-6-3-6 3 1-7-5-5 7-1Z"
          stroke="currentColor" stroke-width="2" stroke-linejoin="round" fill="currentColor"/>
      </svg>
      <svg v-else-if="piece.kind === 1" width="18" height="42" viewBox="0 0 18 42">
        <path d="M5 3c27 10-22 13 4 22s-14 8 0 15" fill="none" stroke="currentColor" stroke-width="5"/>
      </svg>
      <span v-else :class="piece.kind === 2 ? 'dot' : 'confetti'"></span>
    </span>
  </span>
</template>

<style scoped>
.burst {
  position: absolute;
  inset: 0;
  pointer-events: none;
  container-type: inline-size;
}

.particle {
  position: absolute;
  top: 20%;
  animation: launch var(--duration) cubic-bezier(.15,.5,.5,.9) var(--lag) both;
}

.particle > * {
  display: block;
  animation: arc var(--duration) var(--lag) both;
}

.dot, .confetti {
  width: 8px;
  height: 17px;
  border-radius: 2px;
  background: currentColor;
}

.dot { height: 8px; border-radius: 50%; }

@keyframes launch {
  0% { transform: translateX(0); opacity: 0; }
  8%, 74% { opacity: 1; }
  100% { transform: translateX(var(--x)); opacity: 0; }
}

@keyframes arc {
  0% { transform: translateY(0) rotate(0) scale(0.3); animation-timing-function: ease-out; }
  42% { transform: translateY(var(--y)) rotate(calc(var(--turn) * 0.5)) scale(1.1); animation-timing-function: ease-in; }
  100% { transform: translateY(60px) rotate(var(--turn)) scale(0.75); }
}

@media (prefers-reduced-motion: reduce) {
  .burst { display: none; }
}
</style>
