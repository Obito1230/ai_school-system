<template>
  <svg
    class="app-ico"
    :class="'app-ico-' + name"
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    :stroke-width="stroke"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <template v-if="name === 'home'">
      <path d="M4.5 10.4 12 4.2l7.5 6.2V19a1 1 0 0 1-1 1h-4v-5h-5v5h-4a1 1 0 0 1-1-1z" />
    </template>
    <template v-else-if="name === 'plus'">
      <circle cx="12" cy="12" r="8" />
      <path d="M12 8.6v6.8M8.6 12h6.8" />
    </template>
    <template v-else-if="name === 'chat'">
      <path d="M20 12.3c0 3.6-3.6 6.5-8 6.5-.9 0-1.8-.1-2.6-.4L5.2 20l1.1-3c-.8-1.1-1.3-2.4-1.3-3.7 0-3.6 3.6-6.5 8-6.5s7 2.9 7 6.5Z" />
      <path d="M9.4 12.2h.01M12 12.2h.01M14.6 12.2h.01" stroke-width="2" />
    </template>
    <template v-else-if="name === 'user'">
      <circle cx="12" cy="8.8" r="3.2" />
      <path d="M5.4 19c.9-2.9 3.5-4.4 6.6-4.4s5.7 1.5 6.6 4.4" />
    </template>
    <template v-else-if="name === 'users'">
      <circle cx="9.6" cy="9" r="2.9" />
      <path d="M4.2 18.2c.7-2.5 2.9-3.9 5.4-3.9s4.7 1.4 5.4 3.9" />
      <path d="M16 6.6a2.6 2.6 0 0 1 0 5M17.2 14.5c1.7.4 2.8 1.6 3.3 3.4" />
    </template>
    <template v-else-if="name === 'list'">
      <rect x="4.4" y="4.8" width="15.2" height="14.4" rx="2.2" />
      <path d="M8.4 9.2h7.2M8.4 12.2h7.2M8.4 15.2h4.6" />
    </template>
    <template v-else-if="name === 'check'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="m8.4 12.2 2.4 2.4 4.8-5" />
    </template>
    <template v-else-if="name === 'shield'">
      <path d="M12 4.2 19 6.8v5.3c0 3.6-2.9 6.3-7 7.3-4.1-1-7-3.7-7-7.3V6.8z" />
    </template>
    <template v-else-if="name === 'shield-off'">
      <path d="M12 4.2 19 6.8v5.3c0 3.6-2.9 6.3-7 7.3-4.1-1-7-3.7-7-7.3V6.8z" />
      <path d="m9.2 9.4 5.6 5.6M14.8 9.4l-5.6 5.6" />
    </template>
    <template v-else-if="name === 'star'">
      <path d="m12 4.6 2.4 4.9 5.4.8-3.9 3.8.9 5.4-4.8-2.5-4.8 2.5.9-5.4L4.2 10.3l5.4-.8z" />
    </template>
    <template v-else-if="name === 'coins'">
      <ellipse cx="12" cy="7.4" rx="6.4" ry="2.6" />
      <path d="M5.6 7.4v4.1c0 1.4 2.9 2.6 6.4 2.6s6.4-1.2 6.4-2.6V7.4" />
      <path d="M5.6 11.5v4.1c0 1.4 2.9 2.6 6.4 2.6s6.4-1.2 6.4-2.6v-4.1" />
    </template>
    <template v-else-if="name === 'clock'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M12 7.6V12l3 1.8" />
    </template>
    <template v-else-if="name === 'pin'">
      <path d="M12 20s6-5.1 6-9.4A6 6 0 0 0 6 10.6C6 14.9 12 20 12 20Z" />
      <circle cx="12" cy="10.4" r="2.1" />
    </template>
    <template v-else-if="name === 'phone'">
      <path d="M6.4 4.8h2.9l1.3 3.4-2 1.4a11 11 0 0 0 5.4 5.4l1.4-2 3.4 1.3v2.9a2 2 0 0 1-2.2 2A15.4 15.4 0 0 1 4.4 7a2 2 0 0 1 2-2.2Z" />
    </template>
    <template v-else-if="name === 'mic'">
      <rect x="9.2" y="3.8" width="5.6" height="9.6" rx="2.8" />
      <path d="M6.2 11.4a5.8 5.8 0 0 0 11.6 0M12 17.2V20M9.4 20h5.2" />
    </template>
    <template v-else-if="name === 'camera'">
      <path d="M4.6 8.6h2.6l1.3-2h7l1.3 2h2.6a1 1 0 0 1 1 1v7.6a1 1 0 0 1-1 1H4.6a1 1 0 0 1-1-1V9.6a1 1 0 0 1 1-1Z" />
      <circle cx="12" cy="13.4" r="3" />
    </template>
    <template v-else-if="name === 'text'">
      <path d="M5 6.4h14M5 12h9.4M5 17.6h11" />
    </template>
    <template v-else-if="name === 'spark'">
      <path d="M12 3.8 13.7 9l5.2 1.7-5.2 1.7L12 17.6l-1.7-5.2L5.1 10.7 10.3 9z" />
      <path d="M18.4 16.2l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z" stroke-width="1.4" />
    </template>
    <template v-else-if="name === 'volume'">
      <path d="M4.8 9.6h3.3L12.4 6v12l-4.3-3.6H4.8z" />
      <path d="M15.8 9.4a3.6 3.6 0 0 1 0 5.2M18.2 7.2a7 7 0 0 1 0 9.6" />
    </template>
    <template v-else-if="name === 'volume-off'">
      <path d="M4.8 9.6h3.3L12.4 6v12l-4.3-3.6H4.8z" />
      <path d="m16 9.8 4 4.4M20 9.8l-4 4.4" />
    </template>
    <template v-else-if="name === 'refresh'">
      <path d="M19.2 12a7.2 7.2 0 1 1-2.1-5.1" />
      <path d="M19.4 5.2v4.2h-4.2" />
    </template>
    <template v-else-if="name === 'download'">
      <path d="M12 5v9.4M8.4 11l3.6 3.6 3.6-3.6" />
      <path d="M5.6 18.4h12.8" />
    </template>
    <template v-else-if="name === 'filter'">
      <path d="M4.6 6.4h14.8L13.4 12v6.2l-2.8 1.4V12z" />
    </template>
    <template v-else-if="name === 'arrow-right'">
      <path d="M5 12h13M13.4 7l5 5-5 5" />
    </template>
    <template v-else-if="name === 'chevron-down'">
      <path d="m7 10 5 5 5-5" />
    </template>
    <template v-else-if="name === 'cap'">
      <path d="m3.6 9.4 8.4-3.8 8.4 3.8-8.4 3.9z" />
      <path d="M7.4 11.2v4.1c0 1.3 2 2.4 4.6 2.4s4.6-1.1 4.6-2.4v-4.1M19.6 10.2v4.4" />
    </template>
    <template v-else-if="name === 'cane'">
      <circle cx="9.4" cy="6.4" r="2.4" />
      <path d="M9.4 9v5.2M6.6 19l2.8-4.8 2.4 1.6 1.6 3.2" />
      <path d="M15.4 19V8.6a2.2 2.2 0 0 1 4.4 0" />
    </template>
    <template v-else-if="name === 'sliders'">
      <path d="M5 8.2h3.4M13.2 8.2H19M5 15.8h6.2M16 15.8h3" />
      <circle cx="10.8" cy="8.2" r="1.8" />
      <circle cx="14.2" cy="15.8" r="1.8" />
    </template>
    <template v-else-if="name === 'search'">
      <circle cx="11" cy="11" r="5.8" />
      <path d="m15.4 15.4 3.6 3.6" />
    </template>
    <template v-else-if="name === 'warning'">
      <path d="M12 4.8 20 19H4z" />
      <path d="M12 9.6v4.2M12 16.4h.01" />
    </template>
    <template v-else-if="name === 'info'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M12 11v5M12 7.8h.01" />
    </template>
    <!-- 默认：小圆点，避免未知名称时渲染空白 -->
    <circle v-else cx="12" cy="12" r="3" />
  </svg>
</template>

<script setup>
defineProps({
  name: { type: String, default: 'info' },
  size: { type: [Number, String], default: 18 },
  stroke: { type: [Number, String], default: 1.7 }
})
</script>

<style scoped>
.app-ico {
  display: block;
  flex: none;
  color: inherit;
}
</style>
