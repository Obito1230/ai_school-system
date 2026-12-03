<template>
  <div>
    <div class="ad-toolbar">
      <span class="ad-note">
        规则即配置（R11）：修改即时生效，操作全部留痕。条件支持 == / != / in / and / or / not / 括号。
      </span>
      <button class="btn sm" type="button" @click="openForm(null)">＋ 新增规则</button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else-if="!items.length" class="empty">暂无规则，请新增</div>
    <div v-else class="ad-table-wrap">
      <table class="ad-table">
        <thead>
          <tr><th>ID</th><th>维度</th><th>条件表达式</th><th>等级</th><th>动作</th><th>官方指引</th><th>版本</th><th>修改人</th><th style="width: 130px">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="r in items" :key="r.id">
            <td class="ad-sub">{{ r.id }}</td>
            <td>{{ r.dimension }}</td>
            <td><code class="ad-code">{{ r.condition }}</code></td>
            <td><RiskTag :level="r.level" /></td>
            <td class="ad-sub">{{ actionLabel(r.action) }}</td>
            <td class="ad-sub ad-clip">{{ r.official_channel_ref || '—' }}</td>
            <td>v{{ r.version }}</td>
            <td class="ad-sub">{{ r.updated_by }}</td>
            <td class="ad-ops">
              <button class="ad-link" type="button" @click="openForm(r)">编辑</button>
              <button class="ad-link danger" type="button" @click="askDelete(r)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <AppModal v-model="formShow" :title="editing ? '编辑风险规则' : '新增风险规则'" width="540px">
      <div class="field">
        <label>维度</label>
        <select v-model="form.dimension" class="input">
          <option value="task_type">task_type（任务类型）</option>
          <option value="urgency">urgency（紧急程度）</option>
          <option value="scope">scope（涉及范围）</option>
        </select>
      </div>
      <div class="field">
        <label>条件表达式</label>
        <input v-model="form.condition" class="input" placeholder="如 task_type=='代办跑腿'" />
        <p class="ad-hint">
          示例：<code class="ad-code">task_type=='代办跑腿'</code> ·
          <code class="ad-code">'维修' in task_type or '搬运' in task_type</code> ·
          <code class="ad-code">urgency=='特急'</code>
        </p>
      </div>
      <div class="form-grid">
        <div class="field">
          <label>等级</label>
          <select v-model="form.level" class="input">
            <option value="L1">L1</option><option value="L2">L2</option><option value="L3">L3</option>
          </select>
        </div>
        <div class="field">
          <label>动作</label>
          <select v-model="form.action" class="input">
            <option value="auto_publish">自动发布</option>
            <option value="warn_manual_review">人工复核</option>
            <option value="block_and_guide">拦截并引导官方渠道</option>
          </select>
        </div>
      </div>
      <div class="field">
        <label>官方渠道指引（L3 用）</label>
        <input v-model="form.official_channel_ref" class="input" placeholder="校内后勤服务中心 / 校园保卫处" />
      </div>
      <div class="field">
        <label>调整依据（留痕）</label>
        <input v-model="form.adjust_reason" class="input" placeholder="为什么调整该规则" />
      </div>
      <div v-if="preview" class="ad-preview">
        <div class="ad-preview-head">
          <b>试跑结果</b>
          <span class="ad-sub">最近 {{ preview.sample_size }} 条工单 · 命中 {{ preview.hits }} 条 · 等级变化 {{ preview.changed }} 条</span>
        </div>
        <div v-for="p in preview.samples" :key="p.id" class="ad-preview-row">
          <span class="ad-clip">{{ p.title || p.work_order_no }}</span>
          <span class="ad-sub">{{ p.task_type }} · {{ p.urgency }}</span>
          <span class="ad-preview-level">
            {{ p.current_level }} → {{ p.new_level || p.current_level }}
          </span>
        </div>
        <div v-if="!preview.samples.length" class="ad-sub">没有工单命中这条规则，建议检查关键字或放宽条件。</div>
      </div>
      <template #actions>
        <button class="btn ghost" type="button" :disabled="previewing" @click="runPreview">
          {{ previewing ? '试跑中…' : '试跑最近 50 条' }}
        </button>
        <button class="btn ghost" type="button" @click="formShow = false">取消</button>
        <button class="btn" type="button" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存' }}</button>
      </template>
    </AppModal>

    <AppModal v-model="deleteShow" title="删除风险规则">
      <p>确认删除规则 <code class="ad-code">{{ deleteTarget?.condition }}</code>？删除后不可恢复，操作会写入审计日志。</p>
      <template #actions>
        <button class="btn ghost" type="button" @click="deleteShow = false">取消</button>
        <button class="btn danger" type="button" :disabled="saving" @click="doDelete">确认删除</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api } from '../../api'
import { toast, toastError } from '../../store/toast'
import RiskTag from '../../components/RiskTag.vue'
import AppModal from '../../components/AppModal.vue'

const items = ref([])
const loading = ref(true)
const error = ref('')
const formShow = ref(false)
const editing = ref(null)
const saving = ref(false)
const deleteShow = ref(false)
const deleteTarget = ref(null)
const preview = ref(null)
const previewing = ref(false)

const form = reactive({
  dimension: 'task_type',
  condition: '',
  level: 'L2',
  action: 'warn_manual_review',
  official_channel_ref: '',
  adjust_reason: ''
})

const ACTIONS = {
  auto_publish: '自动发布',
  warn_manual_review: '人工复核',
  block_and_guide: '拦截并引导'
}
function actionLabel(a) {
  return ACTIONS[a] || a
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.riskRules()
    items.value = d.items || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function openForm(r) {
  editing.value = r
  form.dimension = r?.dimension || 'task_type'
  form.condition = r?.condition || ''
  form.level = r?.level || 'L2'
  form.action = r?.action || 'warn_manual_review'
  form.official_channel_ref = r?.official_channel_ref || ''
  form.adjust_reason = ''
  preview.value = null
  formShow.value = true
}

async function runPreview() {
  if (!form.condition.trim()) {
    toast('先填写条件表达式，再试跑', 'error')
    return
  }
  previewing.value = true
  try {
    preview.value = await api.previewRiskRule({
      dimension: form.dimension,
      condition: form.condition.trim(),
      level: form.level,
      action: form.action,
      official_channel_ref: form.official_channel_ref
    }, 50)
  } catch (e) {
    preview.value = null
    toastError(e)
  } finally {
    previewing.value = false
  }
}

async function save() {
  if (!form.condition.trim()) {
    toast('请填写条件表达式', 'error')
    return
  }
  saving.value = true
  try {
    const body = { ...form, condition: form.condition.trim() }
    if (editing.value) await api.updateRiskRule(editing.value.id, body)
    else await api.createRiskRule(body)
    formShow.value = false
    toast('已保存', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

function askDelete(r) {
  deleteTarget.value = r
  deleteShow.value = true
}

async function doDelete() {
  saving.value = true
  try {
    await api.deleteRiskRule(deleteTarget.value.id)
    deleteShow.value = false
    toast('已删除', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>
