<template>
  <span class="status-badge" :class="'st-' + status">{{ statusLabel(status) }}</span>
</template>

<script setup>
import { statusLabel } from '../utils/format'

defineProps({ status: { type: String, default: '' } })
</script>
