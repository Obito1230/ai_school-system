<template>
  <div class="toast-stack">
    <transition-group name="toast">
      <div v-for="t in toasts" :key="t.id" class="toast-item" :class="'toast-' + t.type">
        {{ t.message }}
      </div>
    </transition-group>
  </div>
</template>

<script setup>
import { toasts } from '../store/toast'
</script>
