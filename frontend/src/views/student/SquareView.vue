<template>
  <div>
    <div class="stu-hero">
      <div class="grow">
        <div class="hi">你好，{{ user.real_name || user.username || '同学' }}</div>
        <div class="sub">看看同学们需要什么帮助</div>
      </div>
      <div class="credit-chip">
        <b>{{ user.credit_score ?? '-' }}</b>
        <span>信用</span>
      </div>
    </div>
    <div class="stu-head stu-head-row">
      <span>任务广场</span>
      <button class="stu-range" type="button" @click="toggleRange">
        {{ days ? (expanded ? '更早的求助' : '近 14 天') : '全部' }} · {{ filtered.length }} 条
      </button>
    </div>
    <div v-if="expanded && !loading" class="stu-tip" style="margin: 0 14px 6px">
      近 14 天没有新任务，先看看更早的求助。
    </div>
    <div class="stu-tabs">
      <button v-for="t in tabs" :key="t" :class="{ on: tab === t }" @click="tab = t">{{ t }}</button>
    </div>

    <div v-if="loading" class="stu-list">
      <div v-for="n in 3" :key="n" class="card stu-order-card skeleton-card">
        <div class="sk-line w40"></div>
        <div class="sk-line w80"></div>
        <div class="sk-line w60"></div>
      </div>
    </div>
    <div v-else-if="error" class="stu-list">
      <div class="empty">
        <p>列表加载失败：{{ error }}</p>
        <button class="btn sm" type="button" @click="load">重试</button>
      </div>
    </div>
    <div v-else-if="!filtered.length" class="stu-list">
      <div class="empty">
        <p>这个分类暂时没有待接的任务</p>
        <button class="btn sm" type="button" @click="$router.push('/app/publish')">发布一条求助</button>
      </div>
    </div>
    <div v-else class="stu-list">
      <div
        v-for="o in filtered"
        :key="o.id"
        class="card stu-order-card"
        :class="'rk-' + (o.risk_level || 'L1').toLowerCase()"
        @click="$router.push('/app/order/' + o.id)"
      >
        <div class="stu-title-row">
          <span v-if="o.is_official" class="stu-official">官方</span>
          <RiskTag v-else-if="o.risk_level && o.risk_level !== 'L1'" :level="o.risk_level" />
          <div class="stu-order-title">{{ o.title || o.description || '(无标题)' }}</div>
          <span class="stu-urg" :class="urgencyClass(o.urgency)">{{ o.urgency || '普通' }}</span>
        </div>
        <div class="stu-meta">
          <span>{{ o.requester_name || ('#' + o.requester_id) }}</span>
          <span>{{ o.location || '地点不限' }}</span>
          <span>{{ o.time_slot || '时间灵活' }}</span>
          <span class="stu-tag">{{ o.task_type }}</span>
          <span class="stu-when">{{ timeAgo(o.created_at) }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api'
import { auth } from '../../store/auth'
import RiskTag from '../../components/RiskTag.vue'
import { timeAgo, urgencyClass } from '../../utils/format'

const tabs = ['全部', '学业答疑', '生活互助', '后勤服务', '官方任务']
const tab = ref('全部')
const items = ref([])
const loading = ref(true)
const error = ref('')
const days = ref(14)
const expanded = ref(false)
const user = computed(() => auth.user || {})

const filtered = computed(() => {
  if (tab.value === '全部') return items.value
  if (tab.value === '官方任务') return items.value.filter((o) => o.is_official)
  return items.value.filter((o) => o.task_type === tab.value && !o.is_official)
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    let d = await api.orders({ status: 'published', size: 100, days: days.value || undefined })
    expanded.value = false
    if (!(d.items || []).length && days.value) {
      // 近两周没有新任务时，自动放宽到全部，避免老人/学生看到空广场
      d = await api.orders({ status: 'published', size: 100 })
      expanded.value = true
    }
    items.value = d.items || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function toggleRange() {
  days.value = days.value ? 0 : 14
  load()
}

onMounted(load)
</script>
