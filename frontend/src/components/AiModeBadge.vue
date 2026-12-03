<template>
  <span v-if="ai && ai.mode" class="ai-mode" :class="cls" :title="tip">
    <span class="ai-mode-dot"></span>{{ text }}
  </span>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({ ai: { type: Object, default: null } })

const cls = computed(() => {
  if (!props.ai) return ''
  if (props.ai.mode === 'llm') return 'ai-llm'
  if (props.ai.mode === 'rule_fallback' || props.ai.mode === 'rag_fallback') return 'ai-fallback'
  return 'ai-deterministic'
})

const text = computed(() => {
  if (!props.ai) return ''
  if (props.ai.mode === 'llm') return 'AI 生成'
  if (props.ai.mode === 'rule_fallback' || props.ai.mode === 'rag_fallback') return '规则降级'
  return '确定性规则'
})

const tip = computed(() => {
  if (!props.ai) return ''
  const parts = []
  if (props.ai.model) parts.push('模型：' + props.ai.model)
  if (props.ai.latency_ms) parts.push('耗时：' + props.ai.latency_ms + 'ms')
  if (props.ai.fallback_reason) parts.push('原因：' + props.ai.fallback_reason)
  return parts.join(' · ')
})
</script>
