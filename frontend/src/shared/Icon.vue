<script setup lang="ts">
defineProps<{
  name:
    | 'book'
    | 'chart'
    | 'quiz'
    | 'target'
    | 'arrow'
    | 'check'
    | 'close'
    | 'layers'
    | 'home'
    | 'practice'
    | 'quest'
    | 'shop'
    | 'profile'
}>()
</script>

<template>
  <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true"
    stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round">
    <g v-if="name === 'book'">
      <path d="M12 6Q8 3 2 4v15q6-1 10 2 4-3 10-2V4q-6-1-10 2v15"/>
    </g>
    <path v-else-if="name === 'chart'" d="M4 20v-6M12 20V4m8 16V9" stroke-width="4"/>
    <g v-else-if="name === 'quiz'">
      <rect x="4" y="4" width="16" height="18" rx="3"/>
      <rect x="8" y="2" width="8" height="4" rx="1.8" fill="currentColor"/>
      <path d="m8.5 13.5 2.5 2.4 4.8-5"/>
    </g>
    <g v-else-if="name === 'target'">
      <path d="M21 11a9.2 9.2 0 1 1-8-8m3 9a4 4 0 1 1-4-4m0 4 5-5V4l3-3v3h3l-3 3h-3"/>
    </g>
    <path v-else-if="name === 'arrow'" d="m9 5 7 7-7 7"/>
    <path v-else-if="name === 'check'" d="m5 12 5 5L20 7" stroke-width="3"/>
    <path v-else-if="name === 'close'" d="m5 5 14 14M5 19 19 5" stroke-width="3"/>
    <path v-else-if="name === 'layers'" d="m2 7 10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5"/>
    <path v-else-if="name === 'home'" d="M3 11.5 12 4l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>
    <path v-else-if="name === 'practice'" d="M6 9v6M3.5 10.5v3M18 9v6m2.5-4.5v3M6 12h12"/>
    <path v-else-if="name === 'quest'" d="M6 3h12a1 1 0 0 1 1 1v17l-7-4-7 4V4a1 1 0 0 1 1-1z"/>
    <g v-else-if="name === 'shop'">
      <path d="M4 9h16l-1.2 11H5.2L4 9Z"/>
      <path d="M9 9a3 3 0 0 1 6 0"/>
    </g>
    <g v-else-if="name === 'profile'">
      <circle cx="12" cy="8" r="4"/>
      <path d="M4.5 21a7.5 7.5 0 0 1 15 0"/>
    </g>
  </svg>
</template>
