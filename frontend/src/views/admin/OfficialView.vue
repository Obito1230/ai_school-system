<template>
  <div>
    <div class="ad-panel" style="max-width: 620px">
      <h3>发布官方志愿任务（与个人工单统一进入广场）</h3>
      <div class="form-grid">
        <div class="field" style="grid-column: 1 / -1">
          <label>标题</label>
          <input v-model="form.title" class="input" placeholder="如：校运会会务志愿者" />
        </div>
        <div class="field">
          <label>任务类型</label>
          <select v-model="form.task_type" class="input">
            <option>讲座会务</option>
            <option>教室清扫</option>
            <option>校园公益</option>
            <option>其他</option>
          </select>
        </div>
        <div class="field">
          <label>地点</label>
          <input v-model="form.location" class="input" placeholder="如：田径场" />
        </div>
        <div class="field">
          <label>时间</label>
          <input v-model="form.time_slot" class="input" placeholder="如：周六 14:00-17:00" />
        </div>
        <div class="field" style="grid-column: 1 / -1">
          <label>描述</label>
          <textarea v-model="form.description" class="input" placeholder="任务内容与要求"></textarea>
        </div>
      </div>
      <button class="btn" type="button" :disabled="submitting" @click="submit">
        {{ submitting ? '发布中…' : '发布任务' }}
      </button>
    </div>

    <h3 style="font-size: 14.5px; margin: 4px 0 10px">已发布官方任务</h3>
    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="!items.length" class="empty">暂无官方任务</div>
    <div v-else class="ad-table-wrap">
      <table class="ad-table">
        <thead>
          <tr><th>编号</th><th>标题</th><th>类型</th><th>地点</th><th>时间</th><th>状态</th><th>发布时间</th></tr>
        </thead>
        <tbody>
          <tr v-for="o in items" :key="o.id">
            <td class="ad-sub">{{ o.work_order_no }}</td>
            <td>{{ o.title }}</td>
            <td>{{ o.task_type }}</td>
            <td>{{ o.location || '—' }}</td>
            <td>{{ o.time_slot || '—' }}</td>
            <td><StatusTag :status="o.status" /></td>
            <td class="ad-sub">{{ formatTime(o.created_at) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api } from '../../api'
import { toast, toastError } from '../../store/toast'
import { formatTime } from '../../utils/format'
import StatusTag from '../../components/StatusTag.vue'

const form = reactive({ title: '', task_type: '讲座会务', location: '', time_slot: '', description: '' })
const items = ref([])
const loading = ref(true)
const submitting = ref(false)

async function load() {
  loading.value = true
  try {
    const d = await api.officialTasks()
    items.value = d.items || []
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!form.title.trim()) {
    toast('请填写标题', 'error')
    return
  }
  submitting.value = true
  try {
    await api.createOfficial({ ...form, title: form.title.trim() })
    toast('已发布官方任务', 'success')
    form.title = ''
    form.location = ''
    form.time_slot = ''
    form.description = ''
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>
