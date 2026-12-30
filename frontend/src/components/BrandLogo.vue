<template>
  <span class="brand-mark" :style="{ width: size + 'px', height: size + 'px' }" aria-hidden="true">
    <svg :width="size * 0.62" :height="size * 0.62" viewBox="0 0 24 24" fill="none" stroke="currentColor"
      stroke-width="2" stroke-linecap="round" stroke-linejoin="round" focusable="false">
      <path d="M3 11.5L12 4l9 7.5" />
      <path d="M5.5 10v9a1 1 0 0 0 1 1h11a1 1 0 0 0 1-1v-9" />
      <path d="M8 14.5h2l1.2-2.3 1.8 4.3 1.2-2H16" />
    </svg>
  </span>
</template>

<script setup>
defineProps({ size: { type: Number, default: 40 } })
</script>
