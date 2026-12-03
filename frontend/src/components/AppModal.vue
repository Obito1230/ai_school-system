<template>
  <div v-if="modelValue" class="modal-mask" @click.self="close">
    <div class="modal-card" :style="{ maxWidth: width }">
      <div class="modal-head">
        <h3>{{ title }}</h3>
        <button class="modal-x" type="button" aria-label="关闭" @click="close">×</button>
      </div>
      <div class="modal-body">
        <slot />
      </div>
      <div v-if="$slots.actions" class="modal-actions">
        <slot name="actions" />
      </div>
    </div>
  </div>
</template>

<script setup>
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '' },
  width: { type: String, default: '480px' }
})
const emit = defineEmits(['update:modelValue', 'close'])

function close() {
  emit('update:modelValue', false)
  emit('close')
}
</script>
