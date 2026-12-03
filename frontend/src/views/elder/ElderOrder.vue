<template>
  <div>
    <div v-if="loading" class="el-card" style="text-align: center">加载中…</div>
    <div v-else-if="error" class="el-card" style="text-align: center">{{ error }}</div>
    <template v-else-if="order">
      <div class="el-status-block" :class="{ blocked: order.status === 'blocked' }">
        <div class="label">当前进展</div>
        <div>{{ elderStatus(order.status) }}</div>
        <button class="el-readbtn" type="button" @click="readStatus">
          <AppIcon name="volume" :size="24" :stroke="1.8" />
          念给我听
        </button>
      </div>

      <div v-if="timeline.length" class="el-card el-timeline-card">
        <h2>什么时候发生了什么</h2>
        <ol class="el-timeline">
          <li v-for="(t, i) in timeline" :key="i" :class="{ last: i === timeline.length - 1 }">
            <span class="dot"></span>
            <div>
              <div class="what">{{ t.label }}</div>
              <div class="when">{{ formatTime(t.at) }}</div>
            </div>
          </li>
        </ol>
      </div>

      <div class="el-card">
        <h2>
          <span v-if="order.is_official" class="el-official-pill">学校任务</span>
          {{ order.title || '求助详情' }}
        </h2>
        <div v-if="detailText" class="el-kv"><span class="k">具体情况</span><span class="v">{{ detailText }}</span></div>
        <div class="el-kv"><span class="k">类型</span><span class="v">{{ order.task_type }}</span></div>
        <div class="el-kv"><span class="k">着急程度</span><span class="v">{{ elderUrgency(order.urgency) }}</span></div>
        <div class="el-kv"><span class="k">地点</span><span class="v">{{ order.location || '未填写' }}</span></div>
        <div class="el-kv"><span class="k">时间</span><span class="v">{{ order.time_slot || '未填写' }}</span></div>
        <div class="el-kv"><span class="k">发布时间</span><span class="v el-time">{{ formatTime(order.created_at) }}</span></div>
        <div v-if="order.volunteer_id" class="el-kv">
          <span class="k">帮扶学生</span>
          <span class="v">{{ order.volunteer_name || '已安排' }}</span>
        </div>
      </div>

      <div v-if="order.status === 'blocked'" class="el-card" style="border-color: var(--c-danger)">
        <h2 style="color: var(--c-danger)">已拦截</h2>
        <p style="font-size: 24px">{{ order.blocked_reason || '该事项需通过官方渠道办理' }}</p>
        <p style="font-size: 28px; font-weight: 800; margin-top: 10px">
          {{ order.official_channel_ref || '校内后勤服务中心' }}
        </p>
      </div>

      <div v-if="order.rating" class="el-card" style="text-align: center">
        <h2>我的评价</h2>
        <div style="font-size: 40px; color: var(--c-sand)">{{ stars(order.rating.score) }}</div>
        <p style="font-size: 24px">{{ order.rating.comment }}</p>
      </div>

      <div v-if="canRate" class="el-card" style="text-align: center">
        <h2>学生已完成，请评价</h2>
        <div class="el-stars">
          <button
            v-for="n in 5"
            :key="n"
            type="button"
            :class="{ on: n <= score }"
            :aria-label="n + '星'"
            @click="score = n"
          >★</button>
        </div>
        <button class="el-bigbtn ok" type="button" :disabled="submitting" @click="submitRate">确认评价</button>
        <p class="el-hint" style="margin-top: 10px">7 天内没有评价，系统会按好评自动记一次，不影响您的信用。</p>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../../api'
import AppIcon from '../../components/AppIcon.vue'
import { auth } from '../../store/auth'
import { toast, toastError } from '../../store/toast'
import { elderStatus, elderUrgency, formatTime, stars } from '../../utils/format'
import { speak, speech } from '../../utils/speech'

const route = useRoute()
const order = ref(null)
const loading = ref(true)
const error = ref('')
const score = ref(5)
const submitting = ref(false)
const timeline = ref([])

/** 描述与标题相同时不再重复一整段，老人少读一遍。 */
const detailText = computed(() => {
  const d = (order.value?.description || order.value?.transcript || '').trim()
  const t = (order.value?.title || '').trim()
  return d && d !== t ? d : ''
})

const canRate = computed(() =>
  order.value &&
  String(order.value.requester_id) === String(auth.user?.id) &&
  order.value.status === 'completed' &&
  !order.value.rating
)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const prev = localStorage.getItem(statusKey())
    order.value = await api.order(route.params.id)
    timeline.value = await api.orderTimeline(route.params.id).catch(() => [])
    // 只在“状态真的变了”时自动念一句，避免每次进页面都突然说话
    if (prev && prev !== order.value.status && speech.enabled) {
      const who = order.value.volunteer_name ? '，帮扶学生是' + order.value.volunteer_name : ''
      speak('进展更新：' + elderStatus(order.value.status) + who + '。')
    }
    localStorage.setItem(statusKey(), order.value.status)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function statusKey() {
  return 'aic_elder_status_' + route.params.id
}

function readStatus() {
  const who = order.value.volunteer_name ? '，帮扶学生是' + order.value.volunteer_name : ''
  speak('当前进展：' + elderStatus(order.value.status) + who + '。')
}

async function submitRate() {
  submitting.value = true
  try {
    await api.rateOrder(order.value.id, score.value, '谢谢帮忙！')
    toast('评价成功，感谢反馈', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
watch(() => route.params.id, load)
</script>
