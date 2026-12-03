<template>
  <div>
    <div class="ad-toolbar">
      <div class="left">
        <select v-model="filters.status" class="input" @change="search">
          <option value="">全部状态</option>
          <option v-for="(label, key) in STATUS_LABEL" :key="key" :value="key">{{ label }}</option>
        </select>
        <select v-model="filters.risk_level" class="input" @change="search">
          <option value="">全部风险</option>
          <option value="L1">L1</option>
          <option value="L2">L2</option>
          <option value="L3">L3</option>
        </select>
        <input v-model.trim="filters.keyword" class="input" placeholder="搜索标题 / 地点 / 工单号" @keyup.enter="search" />
        <button class="btn sm ghost" type="button" @click="search">筛选</button>
        <button class="btn sm ghost" type="button" @click="reset">重置</button>
      </div>
      <div class="right">
        <span class="ad-note">共 {{ total }} 条</span>
        <button class="btn sm ghost" type="button" @click="exportCsv">导出 CSV</button>
        <button class="btn sm ghost" type="button" @click="openCloseStale">清理超时单</button>
      </div>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else-if="!items.length" class="empty">无匹配工单</div>
    <template v-else>
      <div class="ad-table-wrap">
        <table class="ad-table">
          <thead>
            <tr>
              <th>工单号</th><th>标题</th><th>类型</th><th>地点</th><th>风险</th><th>状态</th><th>来源</th><th>发布者</th><th>创建时间</th><th style="width: 150px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in items" :key="o.id">
              <td class="ad-sub">{{ o.work_order_no }}</td>
              <td class="ad-clip" :title="o.title">{{ o.title }}</td>
              <td style="white-space: nowrap">{{ o.task_type }}</td>
              <td class="ad-clip ad-loc" :title="o.location || ''">{{ o.location || '—' }}</td>
              <td><RiskTag :level="o.risk_level" /></td>
              <td><StatusTag :status="o.status" /></td>
              <td>
                <span v-if="o.is_official" class="status-badge st-published">官方</span>
                <span v-else class="status-badge">个人</span>
              </td>
              <td class="ad-sub">{{ o.requester }}</td>
              <td class="ad-sub" style="white-space: nowrap">{{ formatShort(o.created_at) }}</td>
              <td style="white-space: nowrap">
                <button class="ad-link" type="button" @click="detail(o.id)">详情</button>
                <button class="ad-link danger" type="button" @click="openCancel(o)">取消</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="ad-pager">
        <button class="btn sm ghost" type="button" :disabled="page <= 1" @click="go(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ pages }} 页</span>
        <button class="btn sm ghost" type="button" :disabled="page >= pages" @click="go(page + 1)">下一页</button>
      </div>
    </template>

    <AppModal v-model="detailShow" title="工单详情" width="620px">
      <div v-if="current" class="ad-detail">
        <div><b>编号</b>{{ current.work_order_no }}</div>
        <div><b>标题</b>{{ current.title }}</div>
        <div>
          <b>状态</b><StatusTag :status="current.status" />
          <b style="margin-left: 14px">风险</b><RiskTag :level="current.risk_level" />
          （置信度 {{ Math.round((current.risk_confidence || 0) * 100) }}%）
        </div>
        <div><b>类型</b>{{ current.task_type }}<b style="margin-left: 14px">紧急度</b>{{ current.urgency }}</div>
        <div><b>地点</b>{{ current.location || '—' }}<b style="margin-left: 14px">时间</b>{{ current.time_slot || '—' }}</div>
        <div><b>租户</b>{{ current.tenant_id }}<b style="margin-left: 14px">来源</b>{{ current.is_official ? '官方任务' : '个人工单' }}</div>
        <div><b>发布者</b>{{ current.requester_name }}（{{ current.requester }}）</div>
        <div><b>转写</b>{{ current.transcript || '—' }}</div>
        <div><b>描述</b>{{ current.description || '—' }}</div>
        <div v-if="current.completion_proof"><b>完成凭证</b>{{ current.completion_proof }}</div>
        <div v-if="current.blocked_reason">
          <b>拦截 / 取消原因</b>{{ current.blocked_reason }}
          <span v-if="current.blocked_by">（{{ current.blocked_by }}）</span>
        </div>
        <div v-if="reviewText"><b>复核记录</b>{{ reviewText }}</div>
        <div v-if="current.rating">
          <b>评价</b>{{ stars(current.rating.score) }} {{ current.rating.comment }}（by {{ current.rating.rated_by }}）
        </div>
        <div><b>创建时间</b>{{ formatTime(current.created_at) }}</div>

        <div v-if="adminMatch" style="margin-top: 12px; border-top: 1px dashed var(--c-line); padding-top: 10px">
          <div><b>推荐承接人</b><span class="ad-note">（规则引擎四要素加权，仅供参考）</span></div>
          <div v-for="(m, i) in adminMatch.items" :key="m.user_id" class="ad-match-item">
            <span class="rank">{{ i + 1 }}</span>
            <b>{{ m.real_name || m.username }}</b>
            <span class="ad-sub">（{{ m.username }} · 信用 {{ m.credit_score }}）</span>
            <span class="score">{{ m.score }}</span>
            <div class="reasons">{{ (m.reasons || []).join('；') }}</div>
            <div class="ad-factors">
              <span v-for="(f, name) in m.explain" :key="name" class="ad-factor">
                {{ name }} {{ Math.round((f.contribution || 0) * 100) }}%
              </span>
            </div>
          </div>
          <div v-if="!adminMatch.items.length" class="ad-note">暂无可推荐志愿者</div>
        </div>
      </div>
      <template #actions>
        <button v-if="canMatch" class="btn ghost" type="button" :disabled="matchLoading" @click="loadAdminMatch">
          {{ matchLoading ? '计算中…' : '查看推荐承接人' }}
        </button>
        <button class="btn ghost" type="button" @click="detailShow = false">关闭</button>
      </template>
    </AppModal>

    <AppModal v-model="closeShow" title="清理长期无人接单">
      <p style="margin-bottom: 8px">将关闭 <b>发布超过 30 天仍无人接单</b> 的工单，状态记为已取消，并逐条写入审计。</p>
      <div class="ad-precheck" :class="{ zero: staleCount === 0 }">
        <template v-if="staleCount === null">正在统计受影响的工单…</template>
        <template v-else-if="staleCount === 0">当前没有超过 30 天仍未接单的工单，可以放心关掉。</template>
        <template v-else>本次将影响 <b>{{ staleCount }}</b> 条工单，执行后无法撤回。</template>
      </div>
      <ul class="ad-bullets">
        <li>已接单、复核中、已完成的工单不受影响；</li>
        <li>如果刚好有人接单，会自动跳过并在结果里说明；</li>
        <li>学生端和适老端的历史记录仍可查看。</li>
      </ul>
      <template #actions>
        <button class="btn ghost" type="button" @click="closeShow = false">先不处理</button>
        <button class="btn" type="button" :disabled="closing || staleCount === 0" @click="doCloseStale">
          {{ closing ? '处理中…' : '确认清理' }}
        </button>
      </template>
    </AppModal>

    <AppModal v-model="cancelShow" title="管理员取消工单">
      <p class="ad-note" style="margin-bottom: 10px">
        {{ cancelTarget?.work_order_no }} · {{ cancelTarget?.title }}
      </p>
      <div class="field">
        <label>取消原因（留痕）</label>
        <textarea v-model="cancelReason" class="input" placeholder="例如：信息不实，重复发布"></textarea>
      </div>
      <template #actions>
        <button class="btn ghost" type="button" @click="cancelShow = false">返回</button>
        <button class="btn danger" type="button" :disabled="cancelling" @click="doCancel">
          {{ cancelling ? '提交中…' : '确认取消' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { api, downloadCsv } from '../../api'
import { toast, toastError } from '../../store/toast'
import { STATUS_LABEL, formatShort, formatTime, stars } from '../../utils/format'
import RiskTag from '../../components/RiskTag.vue'
import StatusTag from '../../components/StatusTag.vue'
import AppModal from '../../components/AppModal.vue'

const filters = reactive({ status: '', risk_level: '', keyword: '' })
const page = ref(1)
const size = 20
const total = ref(0)
const items = ref([])
const loading = ref(true)
const error = ref('')

const detailShow = ref(false)
const current = ref(null)
const cancelShow = ref(false)
const cancelTarget = ref(null)
const cancelReason = ref('')
const cancelling = ref(false)
const closeShow = ref(false)
const closing = ref(false)
const staleCount = ref(null)

async function openCloseStale() {
  staleCount.value = null
  closeShow.value = true
  try {
    const d = await api.staleCount(30)
    staleCount.value = d.count || 0
  } catch (e) {
    staleCount.value = 0
    toastError(e)
  }
}
const adminMatch = ref(null)
const matchLoading = ref(false)
const canMatch = computed(() => current.value && ['published', 'matching'].includes(current.value.status))

const pages = computed(() => Math.max(1, Math.ceil(total.value / size)))
const reviewText = computed(() => {
  const recs = current.value && Array.isArray(current.value.review_record) ? current.value.review_record : []
  return recs.map((r) => `${r.operator || '-'} · ${r.decision || '-'} · ${r.opinion || ''}`).join('；')
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.adminOrders({
      status: filters.status,
      risk_level: filters.risk_level,
      keyword: filters.keyword,
      page: page.value,
      size
    })
    items.value = d.items || []
    total.value = d.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}
function reset() {
  filters.status = ''
  filters.risk_level = ''
  filters.keyword = ''
  page.value = 1
  load()
}
function go(p) {
  page.value = p
  load()
}

async function detail(id) {
  try {
    current.value = await api.adminOrder(id)
    adminMatch.value = null
    detailShow.value = true
  } catch (e) {
    toastError(e)
  }
}

async function loadAdminMatch() {
  if (!current.value) return
  matchLoading.value = true
  try {
    adminMatch.value = await api.matchOrder(current.value.id, 3)
  } catch (e) {
    toastError(e)
  } finally {
    matchLoading.value = false
  }
}

function openCancel(o) {
  cancelTarget.value = o
  cancelReason.value = '管理员取消'
  cancelShow.value = true
}

async function doCancel() {
  cancelling.value = true
  try {
    await api.adminCancel(cancelTarget.value.id, cancelReason.value.trim())
    cancelShow.value = false
    toast('已取消', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    cancelling.value = false
  }
}

async function exportCsv() {
  try {
    await downloadCsv(api.exportOrdersUrl({ ...filters, limit: 2000 }), 'orders.csv')
    toast('已导出当前筛选结果', 'success')
  } catch (e) {
    toastError(e)
  }
}

async function doCloseStale() {
  closing.value = true
  try {
    const d = await api.adminCloseStale(30)
    toast('已关闭 ' + d.closed + ' 条，跳过 ' + d.skipped + ' 条', 'success', 4000)
    closeShow.value = false
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    closing.value = false
  }
}

onMounted(load)
</script>
