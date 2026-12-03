<template>
  <div>
    <div v-if="loading" class="el-card" style="text-align: center">加载中…</div>
    <template v-else>
      <div class="el-card" style="text-align: center">
        <div class="el-hint">我的信用分</div>
        <div class="el-credit-score" :style="{ color: scoreColor }">{{ score ?? '-' }}</div>
        <p class="el-hint">{{ scoreHint }}</p>
      </div>
      <h2 class="el-head" style="font-size: 30px">得分记录</h2>
      <div v-if="!ledger.length" class="el-card" style="text-align: center">
        <p style="font-size: 24px">还没有记录，完成一次互助就能得分</p>
      </div>
      <div v-for="it in ledger" :key="it.id" class="el-card el-ledger">
        <div style="text-align: left">
          <div style="font-size: 26px; font-weight: 700">{{ eventLabel(it.event) }}</div>
          <div class="el-hint" style="font-size: 19px">
            {{ formatTime(it.created_at) }}{{ it.remark ? ' · ' + it.remark : '' }}
          </div>
        </div>
        <div
          style="font-size: 36px; font-weight: 800"
          :class="it.delta >= 0 ? 'el-delta-up' : 'el-delta-down'"
        >{{ it.delta >= 0 ? '+' : '' }}{{ it.delta }}</div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api'
import { auth } from '../../store/auth'
import { toastError } from '../../store/toast'
import { EVENT_LABEL, formatTime } from '../../utils/format'

const score = ref(null)
const ledger = ref([])
const loading = ref(true)

const scoreColor = computed(() => {
  const s = Number(score.value)
  if (s >= 100) return 'var(--c-ok)'
  if (s >= 80) return 'var(--c-warn)'
  return 'var(--c-danger)'
})
const scoreHint = computed(() => {
  const s = Number(score.value)
  if (s >= 100) return '信用很好，互助优先安排'
  if (s >= 80) return '信用良好，继续保持'
  return '信用偏低，完成互助可加分'
})

function eventLabel(e) {
  return EVENT_LABEL[e] || e || '积分变动'
}

onMounted(async () => {
  try {
    const id = auth.user?.id
    const c = await api.credit(id)
    score.value = c.credit_score
    const l = await api.ledger(id, 1, 30)
    ledger.value = l.items || []
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
})
</script>
