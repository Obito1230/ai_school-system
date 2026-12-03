<template>
  <div class="star-rating">
    <button
      v-for="n in 5"
      :key="n"
      type="button"
      class="star"
      :class="{ on: n <= modelValue }"
      :aria-label="n + ' 星'"
      @click="pick(n)"
    >★</button>
  </div>
</template>

<script setup>
const props = defineProps({ modelValue: { type: Number, default: 5 } })
const emit = defineEmits(['update:modelValue'])
function pick(n) {
  emit('update:modelValue', n)
}
</script>
