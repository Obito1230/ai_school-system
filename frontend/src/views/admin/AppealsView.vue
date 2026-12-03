<template>
  <div>
    <div class="ad-toolbar">
      <div class="ad-tabs">
        <button
          v-for="t in tabs"
          :key="t.key"
          type="button"
          :class="{ on: filter === t.key }"
          @click="filter = t.key"
        >
          {{ t.label }}
          <em v-if="t.key === 'pending' && pendingCount">{{ pendingCount }}</em>
        </button>
      </div>
      <span class="ad-note">学生只申诉自己的流水；一条流水只能申诉一次，采纳后自动补一条调整记录。</span>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">
      <p>{{ error }}</p>
      <button class="btn sm" type="button" @click="load">重试</button>
    </div>
    <div v-else-if="!visible.length" class="empty">这一栏暂时没有申诉记录</div>
    <div v-else class="ad-table-wrap">
      <table class="ad-table">
        <thead>
          <tr>
            <th>学生</th>
            <th>关联流水</th>
            <th>原分值</th>
            <th>申诉理由</th>
            <th>提交时间</th>
            <th>状态</th>
            <th style="width: 110px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in visible" :key="a.ledger_id">
            <td>
              <div class="ad-cell-main">{{ a.user_name || ('#' + a.user_id) }}</div>
              <div class="ad-sub">流水 #{{ a.ledger_id }}</div>
            </td>
            <td>
              <div class="ad-cell-main">{{ eventLabel(a.event) }}</div>
              <div class="ad-sub ad-clip" style="max-width: 220px" :title="a.remark">{{ a.remark }}</div>
            </td>
            <td>
              <span :class="a.delta >= 0 ? 'ad-delta-up' : 'ad-delta-down'">
                {{ a.delta > 0 ? '+' : '' }}{{ a.delta }}
              </span>
            </td>
            <td class="ad-reason">{{ a.reason }}</td>
            <td class="ad-sub">{{ formatTime(a.appealed_at) }}</td>
            <td>
              <span class="status-badge" :class="a.status === 'pending' ? 'st-pending_manual_review' : (a.status === 'accept' ? 'st-published' : 'st-cancelled')">
                {{ a.status === 'pending' ? '待处理' : (a.status === 'accept' ? '已采纳' : '已驳回') }}
              </span>
            </td>
            <td>
              <button v-if="a.status === 'pending'" class="btn sm" type="button" @click="open(a)">处理</button>
              <button v-else class="btn sm ghost" type="button" @click="open(a)">查看</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <AppModal v-model="show" :title="current && current.status === 'pending' ? '处理申诉' : '申诉详情'">
      <template v-if="current">
        <div class="ad-appeal-head">
          <div>
            <div class="ad-cell-main">{{ current.user_name || ('#' + current.user_id) }}</div>
            <div class="ad-sub">{{ eventLabel(current.event) }} · {{ current.remark }}</div>
          </div>
          <div class="ad-appeal-delta" :class="current.delta >= 0 ? 'up' : 'down'">
            {{ current.delta > 0 ? '+' : '' }}{{ current.delta }}
          </div>
        </div>

        <div class="ad-appeal-quote">{{ current.reason }}</div>

        <template v-if="current.status === 'pending'">
          <div class="field">
            <label>处理结果</label>
            <div class="ad-radio-row">
              <label class="ad-radio" :class="{ on: form.decision === 'accept' }">
                <input v-model="form.decision" type="radio" value="accept" /> 采纳，恢复分值
              </label>
              <label class="ad-radio" :class="{ on: form.decision === 'reject' }">
                <input v-model="form.decision" type="radio" value="reject" /> 驳回
              </label>
            </div>
          </div>
          <div v-if="form.decision === 'accept'" class="field">
            <label>恢复分值（最多 {{ Math.abs(current.delta) }} 分）</label>
            <input v-model.number="form.adjust" class="input" type="number" :max="Math.abs(current.delta)" min="1" />
            <p class="ad-sub" style="margin-top: 4px">默认按原流水全额撤销，不会额外加分。</p>
          </div>
          <div class="field">
            <label>处理意见（必填）</label>
            <textarea v-model="form.opinion" class="input" placeholder="例如：核实为系统判定偏差，恢复本次扣分" />
          </div>
        </template>
        <template v-else>
          <div class="ad-appeal-result">
            <div><span>处理结果</span>{{ current.status === 'accept' ? '采纳' : '驳回' }}</div>
            <div><span>处理人</span>{{ current.decided_by || '-' }}</div>
            <div><span>时间</span>{{ formatTime(current.decided_at) }}</div>
            <div><span>意见</span>{{ current.opinion || '-' }}</div>
          </div>
        </template>
      </template>
      <template #actions>
        <button class="btn ghost" type="button" @click="show = false">{{ current && current.status === 'pending' ? '取消' : '关闭' }}</button>
        <button
          v-if="current && current.status === 'pending'"
          class="btn"
          type="button"
          :disabled="saving"
          @click="submit"
        >{{ saving ? '提交中…' : '提交处理' }}</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { api } from '../../api'
import AppModal from '../../components/AppModal.vue'
import { EVENT_LABEL, formatTime } from '../../utils/format'
import { toast, toastError } from '../../store/toast'

const tabs = [
  { key: 'pending', label: '待处理' },
  { key: 'handled', label: '已处理' },
  { key: 'all', label: '全部' }
]
const filter = ref('pending')
const items = ref([])
const loading = ref(true)
const error = ref('')
const show = ref(false)
const saving = ref(false)
const current = ref(null)
const form = reactive({ decision: 'accept', adjust: 1, opinion: '' })

const pendingCount = computed(() => items.value.filter((a) => a.status === 'pending').length)
const visible = computed(() => {
  if (filter.value === 'pending') return items.value.filter((a) => a.status === 'pending')
  if (filter.value === 'handled') return items.value.filter((a) => a.status !== 'pending')
  return items.value
})

function eventLabel(event) {
  return EVENT_LABEL[event] || event || '积分变动'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.appeals({ page: 1, size: 100 })
    items.value = d.items || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function open(a) {
  current.value = a
  form.decision = 'accept'
  form.adjust = Math.abs(a.delta) || 1
  form.opinion = ''
  show.value = true
}

async function submit() {
  if (!form.opinion.trim()) {
    toast('请填写处理意见', 'error')
    return
  }
  saving.value = true
  try {
    await api.decideAppeal(current.value.ledger_id, {
      decision: form.decision,
      opinion: form.opinion.trim(),
      adjust: form.decision === 'accept' ? form.adjust : 0
    })
    toast(form.decision === 'accept' ? '已采纳，分值已恢复' : '已驳回', 'success')
    show.value = false
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>
