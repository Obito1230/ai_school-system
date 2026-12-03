<template>
  <svg class="nav-ico" viewBox="0 0 24 24" aria-hidden="true">
    <template v-if="name === 'dashboard'">
      <path d="M4 19V11M9.3 19V6M14.7 19v-5M20 19V9" stroke-linecap="round" />
    </template>
    <template v-else-if="name === 'review'">
      <circle cx="10.6" cy="10.6" r="5.4" />
      <path d="m15 15 4 4" stroke-linecap="round" />
      <path d="m8.4 10.7 1.6 1.6 2.6-2.8" stroke-linecap="round" stroke-linejoin="round" />
    </template>
    <template v-else-if="name === 'orders'">
      <rect x="4.2" y="5" width="15.6" height="14" rx="2" />
      <path d="M4.2 9.4h15.6M8.6 13h6.8M8.6 16h4.4" stroke-linecap="round" />
    </template>
    <template v-else-if="name === 'official'">
      <path d="M4.5 10.2v3.6l9.4 4.2V6z" stroke-linejoin="round" />
      <path d="M17.2 9.2a4 4 0 0 1 0 5.6M7.2 14.6V18a1.4 1.4 0 0 0 1.4 1.4h1.2" stroke-linecap="round" />
    </template>
    <template v-else-if="name === 'appeals'">
      <path d="M12 5v14M7.6 19h8.8" stroke-linecap="round" />
      <path d="M6 8.2h12M6 8.2 3.6 13.4h4.8zM18 8.2l-2.4 5.2h4.8z" stroke-linejoin="round" />
    </template>
    <template v-else-if="name === 'risk'">
      <path d="M12 4.4 19 7v5.2c0 3.7-2.9 6.4-7 7.4-4.1-1-7-3.7-7-7.4V7z" stroke-linejoin="round" />
      <path d="M9.4 12.1 11.2 14l3.6-3.9" stroke-linecap="round" stroke-linejoin="round" />
    </template>
    <template v-else-if="name === 'credit'">
      <ellipse cx="12" cy="7.4" rx="6.4" ry="2.6" />
      <path d="M5.6 7.4v4.2c0 1.4 2.9 2.6 6.4 2.6s6.4-1.2 6.4-2.6V7.4" />
      <path d="M5.6 11.6v4.2c0 1.4 2.9 2.6 6.4 2.6s6.4-1.2 6.4-2.6v-4.2" />
    </template>
    <template v-else-if="name === 'config'">
      <path d="M4.6 8.2h4.2M12.6 8.2h6.8M4.6 15.8h7.2M15.6 15.8h3.8" stroke-linecap="round" />
      <circle cx="10.8" cy="8.2" r="1.9" />
      <circle cx="13.8" cy="15.8" r="1.9" />
    </template>
    <template v-else-if="name === 'users'">
      <circle cx="9.4" cy="9" r="3.1" />
      <path d="M3.8 18.4c.8-2.7 3-4.1 5.6-4.1s4.8 1.4 5.6 4.1" stroke-linecap="round" />
      <path d="M16 6.4a2.8 2.8 0 0 1 0 5.4M17.2 14.6c1.8.4 3 1.7 3.5 3.6" stroke-linecap="round" />
    </template>
    <template v-else-if="name === 'audit'">
      <path d="M6 4.6h8.4L18 8.4v11H6z" stroke-linejoin="round" />
      <path d="M14 4.8V9h4M9 12.4h6M9 15.6h4.2" stroke-linecap="round" />
    </template>
  </svg>
</template>

<script setup>
defineProps({ name: { type: String, default: 'dashboard' } })
</script>
