<template>
  <div>
    <div class="ad-toolbar">
      <div class="left">
        <select v-model="action" class="input" @change="search">
          <option value="">全部动作</option>
          <option v-for="(label, key) in ACTIONS" :key="key" :value="key">{{ label }}</option>
        </select>
        <button class="btn sm ghost" type="button" @click="load">刷新</button>
      </div>
      <div class="right">
        <span class="ad-note">共 {{ total }} 条</span>
        <button class="btn sm ghost" type="button" @click="exportCsv">导出 CSV</button>
      </div>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else-if="!items.length" class="empty">暂无日志</div>
    <template v-else>
      <div class="ad-table-wrap">
        <table class="ad-table">
          <thead>
            <tr><th>时间</th><th>动作</th><th>对象</th><th>操作人</th><th>详情</th></tr>
          </thead>
          <tbody>
            <tr v-for="l in items" :key="l.id">
              <td class="ad-sub" style="white-space: nowrap">{{ formatTime(l.created_at) }}</td>
              <td><span class="status-badge" :class="badgeClass(l.action)">{{ ACTIONS[l.action] || l.action }}</span></td>
              <td class="ad-clip">{{ l.target }}</td>
              <td>{{ l.operator }}</td>
              <td class="ad-clip ad-sub" :title="detailText(l.detail)">{{ detailText(l.detail) }}</td>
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
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api, downloadCsv } from '../../api'
import { toast, toastError } from '../../store/toast'
import { formatTime } from '../../utils/format'

const ACTIONS = {
  l3_block: 'L3 拦截',
  manual_review: '人工复核',
  risk_rule_create: '新增风险规则',
  risk_rule_update: '修改风险规则',
  risk_rule_delete: '删除风险规则',
  credit_rule_create: '新增积分规则',
  credit_rule_update: '修改积分规则',
  credit_rule_delete: '删除积分规则',
  login: '登录',
  login_failed: '登录失败',
  official_task_create: '发布官方任务',
  user_create: '新建用户',
  user_edit: '编辑用户',
  admin_cancel: '管理员取消',
  order_transition: '状态迁移',
  pending_review: '进入待复核',
  credit_appeal: '积分申诉',
  credit_appeal_decision: '申诉处理',
  auto_close: '超时关闭',
  auto_rate: '超时默认好评',
  brand_update: '修改品牌信息',
  ai_config_update: '保存 AI 配置',
  ai_config_test: '测试 AI 连接',
  match_weight_update: '调整匹配权重'
}

const items = ref([])
const total = ref(0)
const action = ref('')
const page = ref(1)
const size = 50
const loading = ref(true)
const error = ref('')

const pages = computed(() => Math.max(1, Math.ceil(total.value / size)))

function badgeClass(a) {
  if (a === 'l3_block' || a === 'admin_cancel') return 'st-blocked'
  if (a === 'manual_review' || a === 'pending_review') return 'st-pending_manual_review'
  return ''
}

function detailText(detail) {
  if (detail === null || detail === undefined) return '—'
  try {
    return JSON.stringify(detail)
  } catch (e) {
    return String(detail)
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.auditLogs({ action: action.value, page: page.value, size })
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
function go(p) {
  page.value = p
  load()
}

async function exportCsv() {
  try {
    await downloadCsv(api.exportAuditUrl({ action: action.value, limit: 2000 }), 'audit.csv')
    toast('已导出当前筛选结果', 'success')
  } catch (e) {
    toastError(e)
  }
}

onMounted(load)
</script>
