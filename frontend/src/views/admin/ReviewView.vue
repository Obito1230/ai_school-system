<template>
  <div>
    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else-if="!items.length" class="empty">✅ 暂无待复核工单，风控队列已清空</div>
    <template v-else>
      <div class="ad-toolbar">
        <span class="ad-note">共 {{ items.length }} 条待复核 · 通过 / 驳回 / 改判均写入复核记录与审计日志</span>
        <button class="btn sm ghost" type="button" @click="load">刷新</button>
      </div>
      <div class="ad-table-wrap">
        <table class="ad-table">
          <thead>
            <tr>
              <th>工单号</th><th>标题</th><th>类型</th><th>紧急度</th><th>风险</th><th>置信度</th><th>转写文本</th><th style="width: 190px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in items" :key="o.id">
              <td class="ad-sub">{{ o.work_order_no }}</td>
              <td class="ad-clip" :title="o.title">{{ o.title }}</td>
              <td>{{ o.task_type }}</td>
              <td>{{ o.urgency }}</td>
              <td><RiskTag :level="o.risk_level" /></td>
              <td>{{ Math.round((o.risk_confidence || 0) * 100) }}%</td>
              <td class="ad-clip ad-sub" :title="o.transcript">{{ o.transcript }}</td>
              <td class="ad-ops">
                <button class="ad-link ok" type="button" @click="open(o, 'approve')">通过</button>
                <button class="ad-link" type="button" @click="open(o, 'reject')">驳回</button>
                <button class="ad-link" type="button" @click="open(o, 'reclassify')">改判</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <AppModal v-model="show" :title="modalTitle">
      <p class="ad-note" style="margin-bottom: 10px">
        {{ current?.work_order_no }} · 当前风险 {{ current?.risk_level }}（置信度
        {{ Math.round((current?.risk_confidence || 0) * 100) }}%）
      </p>
      <div class="field">
        <label>复核动作</label>
        <select v-model="decision" class="input">
          <option value="approve">通过 — 发布到任务广场</option>
          <option value="reject">驳回 — 拦截并记录原因</option>
          <option value="reclassify">改判 — 重新设置风险等级</option>
        </select>
      </div>
      <div v-if="decision === 'reclassify'" class="field">
        <label>改判等级</label>
        <select v-model="newLevel" class="input">
          <option value="L1">L1 — 自动发布</option>
          <option value="L2">L2 — 继续人工复核</option>
          <option value="L3">L3 — 拦截并引导官方渠道</option>
        </select>
      </div>
      <div class="field">
        <label>复核意见（留痕）</label>
        <textarea v-model="opinion" class="input" placeholder="例如：信息完整，同意发布"></textarea>
      </div>
      <template #actions>
        <button class="btn ghost" type="button" @click="show = false">取消</button>
        <button class="btn" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : '提交复核' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api'
import { toast, toastError } from '../../store/toast'
import { refreshPending } from '../../store/admin'
import RiskTag from '../../components/RiskTag.vue'
import AppModal from '../../components/AppModal.vue'

const items = ref([])
const loading = ref(true)
const error = ref('')
const show = ref(false)
const current = ref(null)
const decision = ref('approve')
const newLevel = ref('L1')
const opinion = ref('')
const submitting = ref(false)

const modalTitle = computed(() => {
  if (!current.value) return '人工复核'
  return '复核 · ' + current.value.title
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.reviewQueue()
    items.value = d.items || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function open(o, d) {
  current.value = o
  decision.value = d
  newLevel.value = 'L1'
  opinion.value = d === 'approve' ? '同意发布' : d === 'reject' ? '信息不全，驳回' : ''
  show.value = true
}

async function submit() {
  if (!current.value) return
  submitting.value = true
  try {
    await api.decideReview(current.value.id, {
      decision: decision.value,
      new_level: decision.value === 'reclassify' ? newLevel.value : null,
      opinion: opinion.value.trim()
    })
    show.value = false
    toast('复核完成', 'success')
    await load()
    await refreshPending()
  } catch (e) {
    toastError(e)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>
