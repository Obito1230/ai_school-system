<template>
  <span class="risk-badge" :class="'risk-' + (level || 'L1').toLowerCase()">{{ level || 'L1' }}</span>
</template>

<script setup>
defineProps({ level: { type: String, default: 'L1' } })
</script>
