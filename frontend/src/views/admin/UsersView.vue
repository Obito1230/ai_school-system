<template>
  <div>
    <div class="ad-toolbar">
      <span class="ad-note">共 {{ total }} 个账号 · 信用分调整会写入积分流水，可追溯</span>
      <button class="btn sm" type="button" @click="openForm(null)">＋ 新建账号</button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <div v-else class="ad-table-wrap">
      <table class="ad-table">
        <thead>
          <tr><th>ID</th><th>用户名</th><th>姓名</th><th>角色</th><th>租户</th><th>信用分</th><th>状态</th><th style="width: 100px">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="u in items" :key="u.id">
            <td class="ad-sub">{{ u.id }}</td>
            <td>{{ u.username }}</td>
            <td>{{ u.real_name || '—' }}</td>
            <td><span class="status-badge">{{ u.role }}</span></td>
            <td>{{ u.tenant_id }}</td>
            <td :style="{ fontWeight: 600, color: u.credit_score >= 80 ? 'var(--c-ok)' : u.credit_score >= 60 ? 'var(--c-warn)' : 'var(--c-danger)' }">
              {{ u.credit_score }}
            </td>
            <td>
              <span class="status-badge" :class="u.is_active ? 'st-published' : 'st-cancelled'">{{ u.is_active ? '正常' : '禁用' }}</span>
            </td>
            <td><button class="btn sm ghost" type="button" @click="openForm(u)">编辑</button></td>
          </tr>
        </tbody>
      </table>
    </div>

    <AppModal v-model="formShow" :title="editing ? '编辑用户' : '新建账号'">
      <div v-if="!editing" class="form-grid">
        <div class="field">
          <label>用户名</label>
          <input v-model.trim="form.username" class="input" placeholder="登录名" />
        </div>
        <div class="field">
          <label>初始密码</label>
          <input v-model="form.password" class="input" type="password" placeholder="至少 6 位" />
        </div>
      </div>
      <div v-else class="ad-note" style="margin-bottom: 10px">账号：{{ editing.username }}</div>
      <div class="form-grid">
        <div class="field">
          <label>姓名</label>
          <input v-model="form.real_name" class="input" placeholder="真实姓名" />
        </div>
        <div class="field">
          <label>角色</label>
          <select v-model="form.role" class="input">
            <option value="student">student</option>
            <option value="senior">senior</option>
            <option value="admin">admin</option>
          </select>
        </div>
      </div>
      <div class="field">
        <label>租户（学院 / 校区）</label>
        <input v-model="form.tenant_id" class="input" />
      </div>
      <template v-if="editing">
        <div class="form-grid">
          <div class="field">
            <label>信用分调整（正加负扣）</label>
            <input v-model.number="form.credit_delta" class="input" type="number" placeholder="如 -5 或 3" />
          </div>
          <div class="field">
            <label>调整依据（留痕）</label>
            <input v-model="form.credit_reason" class="input" placeholder="调整原因" />
          </div>
        </div>
        <label class="row" style="gap: 6px; font-size: 13px">
          <input v-model="form.is_active" type="checkbox" /> 账号启用
        </label>
      </template>
      <template #actions>
        <button class="btn ghost" type="button" @click="formShow = false">取消</button>
        <button class="btn" type="button" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存' }}</button>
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
const total = ref(0)
const loading = ref(true)
const error = ref('')
const formShow = ref(false)
const editing = ref(null)
const saving = ref(false)

const form = reactive({
  username: '',
  password: '',
  real_name: '',
  role: 'student',
  tenant_id: 'default',
  credit_delta: null,
  credit_reason: '',
  is_active: true
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.users({ size: 100 })
    items.value = d.items || []
    total.value = d.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function openForm(u) {
  editing.value = u
  form.username = u?.username || ''
  form.password = ''
  form.real_name = u?.real_name || ''
  form.role = u?.role || 'student'
  form.tenant_id = u?.tenant_id || 'default'
  form.credit_delta = null
  form.credit_reason = ''
  form.is_active = u ? !!u.is_active : true
  formShow.value = true
}

async function save() {
  saving.value = true
  try {
    if (editing.value) {
      const body = {
        real_name: form.real_name.trim(),
        role: form.role,
        tenant_id: form.tenant_id.trim() || 'default',
        is_active: form.is_active
      }
      if (form.credit_delta !== null && form.credit_delta !== '' && Number(form.credit_delta) !== 0) {
        body.credit_delta = Number(form.credit_delta)
        body.credit_reason = form.credit_reason.trim()
      }
      await api.editUser(editing.value.id, body)
    } else {
      await api.createUser({
        username: form.username.trim(),
        password: form.password,
        real_name: form.real_name.trim(),
        role: form.role,
        tenant_id: form.tenant_id.trim() || 'default'
      })
    }
    formShow.value = false
    toast('已保存', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>
