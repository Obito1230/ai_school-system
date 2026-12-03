<template>
  <div>
    <div class="ad-toolbar">
      <span class="ad-note">事件积分规则（6.4）：接单 / 完成 / 评价自动结算，流水留痕 rule_id 与版本。</span>
      <button class="btn sm" type="button" @click="openForm(null)">＋ 新增规则</button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else class="ad-table-wrap">
      <table class="ad-table">
        <thead>
          <tr><th>编码</th><th>事件</th><th>条件</th><th>分值</th><th>启用</th><th>版本</th><th style="width: 130px">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="r in items" :key="r.id">
            <td><code class="ad-code">{{ r.rule_code }}</code></td>
            <td>{{ r.event }}</td>
            <td>{{ r.condition }}</td>
            <td :style="{ color: r.delta >= 0 ? 'var(--c-ok)' : 'var(--c-danger)', fontWeight: 600 }">
              {{ r.delta > 0 ? '+' : '' }}{{ r.delta }}
            </td>
            <td><span class="status-badge" :class="r.enabled ? 'st-published' : 'st-cancelled'">{{ r.enabled ? '启用' : '停用' }}</span></td>
            <td class="ad-sub">v{{ r.version }}</td>
            <td class="ad-ops">
              <button class="ad-link" type="button" @click="openForm(r)">编辑</button>
              <button class="ad-link danger" type="button" @click="askDelete(r)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <AppModal v-model="formShow" :title="editing ? '编辑积分规则' : '新增积分规则'">
      <div class="field">
        <label>规则编码</label>
        <input v-model="form.rule_code" class="input" placeholder="如 rate_reward" :disabled="!!editing" />
      </div>
      <div class="form-grid">
        <div class="field">
          <label>事件</label>
          <select v-model="form.event" class="input">
            <option value="publish">publish（发布）</option>
            <option value="accept">accept（接单）</option>
            <option value="complete">complete（完成）</option>
            <option value="rate">rate（评价）</option>
          </select>
        </div>
        <div class="field">
          <label>分值变动（正加负扣）</label>
          <input v-model.number="form.delta" class="input" type="number" />
        </div>
      </div>
      <div class="field">
        <label>条件</label>
        <input v-model="form.condition" class="input" placeholder="守约 / 失信 / 凭证核验通过" />
      </div>
      <label class="row" style="gap: 6px; font-size: 13px">
        <input v-model="form.enabled" type="checkbox" /> 启用该规则
      </label>
      <template #actions>
        <button class="btn ghost" type="button" @click="formShow = false">取消</button>
        <button class="btn" type="button" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存' }}</button>
      </template>
    </AppModal>

    <AppModal v-model="deleteShow" title="删除积分规则">
      <p>确认删除规则 <code class="ad-code">{{ deleteTarget?.rule_code }}</code>？操作会写入审计日志。</p>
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
import AppModal from '../../components/AppModal.vue'

const items = ref([])
const loading = ref(true)
const error = ref('')
const formShow = ref(false)
const editing = ref(null)
const saving = ref(false)
const deleteShow = ref(false)
const deleteTarget = ref(null)

const form = reactive({ rule_code: '', event: 'publish', condition: '守约', delta: 1, enabled: true })

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.creditRules()
    items.value = d.items || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function openForm(r) {
  editing.value = r
  form.rule_code = r?.rule_code || ''
  form.event = r?.event || 'publish'
  form.condition = r?.condition || '守约'
  form.delta = r?.delta ?? 1
  form.enabled = r ? !!r.enabled : true
  formShow.value = true
}

async function save() {
  if (!form.rule_code.trim()) {
    toast('请填写规则编码', 'error')
    return
  }
  saving.value = true
  try {
    const body = { ...form, rule_code: form.rule_code.trim(), delta: Number(form.delta) || 0 }
    if (editing.value) await api.updateCreditRule(editing.value.id, body)
    else await api.createCreditRule(body)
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
    await api.deleteCreditRule(deleteTarget.value.id)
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
