<template>
  <div>
    <a class="stu-back" href="javascript:history.back()">← 返回</a>
    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="stu-list"><div class="empty">{{ error }}</div></div>

    <template v-else-if="order">
      <div class="stu-head">工单详情</div>
      <div
        v-if="!['blocked', 'cancelled', 'pending_manual_review'].includes(order.status)"
        class="stu-steps"
      >
        <div
          v-for="(s, i) in STEPS"
          :key="s"
          class="stu-step"
          :class="{ done: i < stepIndex, current: i === stepIndex }"
        >
          <div class="dot">{{ i < stepIndex ? '✓' : i + 1 }}</div>
          {{ s }}
        </div>
      </div>
      <div class="card stu-page-card" :class="'rk-' + (order.risk_level || 'L1').toLowerCase()">
        <div class="stu-title-row">
          <span v-if="order.is_official" class="stu-official">官方</span>
          <RiskTag v-else-if="order.risk_level && order.risk_level !== 'L1'" :level="order.risk_level" />
          <div class="stu-order-title" style="font-size: 16px">{{ order.title }}</div>
          <StatusTag :status="order.status" />
        </div>
        <div class="stu-kv"><span class="k">类型</span><span class="v">{{ order.task_type }}</span></div>
        <div class="stu-kv">
          <span class="k">紧急程度</span>
          <span class="v"><span class="stu-urg" :class="urgencyClass(order.urgency)">{{ order.urgency }}</span></span>
        </div>
        <div class="stu-kv"><span class="k">地点</span><span class="v">{{ order.location || '-' }}</span></div>
        <div class="stu-kv"><span class="k">时间</span><span class="v">{{ order.time_slot || '-' }}</span></div>
        <div class="stu-kv"><span class="k">描述</span><span class="v">{{ order.description || '-' }}</span></div>
        <div class="stu-kv">
          <span class="k">发布者</span>
          <span class="v">{{ order.requester_name || ('#' + order.requester_id) }}{{ mine ? '（我）' : '' }}</span>
        </div>
        <div class="stu-kv">
          <span class="k">承接人</span>
          <span class="v">{{ order.volunteer_id ? '#' + order.volunteer_id + (taken ? '（我）' : '') : '暂无' }}</span>
        </div>
        <div v-if="order.rating" class="stu-kv">
          <span class="k">评分</span>
          <span class="v" style="color: var(--c-sand)">
            {{ stars(order.rating.score) }}{{ order.rating.comment ? ' · ' + order.rating.comment : '' }}
          </span>
        </div>
      </div>

      <div v-if="order.blocked_reason" class="card stu-page-card stu-block-box">
        <p class="reason"><AppIcon name="warning" :size="15" /> 拦截 / 取消信息：{{ order.blocked_reason }}</p>
        <p class="small muted" style="margin-top: 4px">官方渠道：{{ order.official_channel_ref || '-' }}</p>
      </div>

      <div v-if="reviews.length" class="card stu-page-card">
        <p class="small stu-card-label"><AppIcon name="info" :size="14" />复核记录</p>
        <div v-for="(r, i) in reviews" :key="i" class="stu-review">{{ reviewText(r) }}</div>
      </div>

      <!-- 智能匹配（新增）：确定性打分 + 可解释 -->
      <div class="card stu-page-card">
        <div class="row">
          <b class="stu-card-label"><AppIcon name="spark" :size="15" />智能匹配推荐</b>
          <span class="grow"></span>
          <button class="btn sm ghost" type="button" :disabled="matchLoading" @click="loadMatch">
            {{ matchLoading ? '计算中…' : showMatch ? '刷新' : '查看' }}
          </button>
        </div>
        <p class="small muted" style="margin-top: 4px">
          技能 / 信用 / 完成率 / 空闲度四要素加权，结果可解释。
        </p>
        <div v-if="showMatch && match">
          <div v-if="!match.items.length" class="small muted" style="margin-top: 8px">暂无可推荐志愿者</div>
          <div v-for="(m, i) in match.items" :key="m.user_id" class="stu-match-item">
            <div class="row">
              <b>{{ i + 1 }}. {{ m.real_name || m.username }}</b>
              <span class="small muted">（{{ m.username }} · 信用 {{ m.credit_score }}）</span>
              <span class="grow"></span>
              <span class="stu-match-score">{{ m.score }}</span>
            </div>
            <div class="stu-match-reason">{{ (m.reasons || []).join('；') }}</div>
            <div class="stu-factors">
              <div v-for="(f, name) in m.explain" :key="name" class="stu-factor">
                <span class="n">{{ name }}</span>
                <div class="t"><i :style="{ width: Math.round((f.value || 0) * 100) + '%' }"></i></div>
                <span class="c">{{ Math.round((f.contribution || 0) * 100) }}%</span>
              </div>
            </div>
          </div>
          <p class="small muted" style="margin-top: 6px">
            权重：技能 {{ match.weights.skill }} · 信用 {{ match.weights.credit }} · 完成率 {{ match.weights.completion }} · 空闲度 {{ match.weights.availability }}
          </p>
        </div>
      </div>

      <div class="card stu-page-card">
        <button v-if="canAccept" class="btn block" :disabled="acting" @click="accept">立即接单</button>
        <button v-else-if="canComplete" class="btn block" :disabled="acting" @click="complete">确认完成</button>
        <button v-else-if="canRate" class="btn block" @click="rateShow = true">评价本单</button>
        <p v-if="canRate" class="small muted stu-rate-note">
          完成后 7 天内未评价，系统会按好评自动结算，守约加分照常发放。
        </p>
        <p v-else-if="!canAccept && !canComplete" class="small muted" style="text-align: center">{{ actionHint }}</p>
      </div>
    </template>

    <AppModal v-model="rateShow" title="评价本单">
      <StarRating v-model="ratingScore" />
      <textarea v-model="ratingComment" class="input" placeholder="说说这次互助体验（选填）" style="margin-top: 14px"></textarea>
      <template #actions>
        <button class="btn ghost" type="button" @click="rateShow = false">取消</button>
        <button class="btn" type="button" :disabled="acting" @click="submitRate">提交评价</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../../api'
import { auth } from '../../store/auth'
import { toast, toastError } from '../../store/toast'
import RiskTag from '../../components/RiskTag.vue'
import StatusTag from '../../components/StatusTag.vue'
import StarRating from '../../components/StarRating.vue'
import AppModal from '../../components/AppModal.vue'
import AppIcon from '../../components/AppIcon.vue'
import { stars, urgencyClass } from '../../utils/format'

const route = useRoute()
const order = ref(null)
const loading = ref(true)
const error = ref('')
const acting = ref(false)
const rateShow = ref(false)
const ratingScore = ref(5)
const ratingComment = ref('')
const match = ref(null)
const showMatch = ref(false)
const matchLoading = ref(false)

const me = computed(() => auth.user || {})
const STEPS = ['发布', '接单', '完成', '评价']
const stepIndex = computed(() => {
  const s = order.value && order.value.status
  if (s === 'evaluated') return 4
  if (s === 'completed') return 3
  if (s === 'accepted' || s === 'in_progress') return 2
  if (s === 'published' || s === 'matching') return 1
  return 0
})
const mine = computed(() => order.value && String(order.value.requester_id) === String(me.value.id))
const taken = computed(() => order.value && String(order.value.volunteer_id) === String(me.value.id))
const rated = computed(() => !!(order.value && order.value.rating && order.value.rating.score))
const reviews = computed(() => (order.value && Array.isArray(order.value.review_record) ? order.value.review_record : []))

const canAccept = computed(() => order.value && order.value.status === 'published' && !mine.value)
const canComplete = computed(() => order.value && ['accepted', 'in_progress'].includes(order.value.status) && taken.value)
const canRate = computed(() => order.value && order.value.status === 'completed' && mine.value && !rated.value)

const actionHint = computed(() => {
  if (!order.value) return ''
  if (order.value.status === 'published' && mine.value) return '这是你发布的任务，等待其他同学接单'
  if (['accepted', 'in_progress'].includes(order.value.status) && !taken.value) return '该任务已被其他同学承接'
  if (order.value.status === 'evaluated') return '该工单已完成评价'
  if (order.value.status === 'blocked') return '该工单已被拦截，请通过官方渠道办理'
  return '暂无可执行操作'
})

function reviewText(r) {
  if (typeof r === 'string') return r
  return `${r.operator || '-'} · ${r.decision || '-'} · ${r.opinion || ''}（${(r.time || '').replace('T', ' ').slice(0, 16)}）`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    order.value = await api.order(route.params.id)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function accept() {
  acting.value = true
  try {
    await api.acceptOrder(route.params.id)
    toast('接单成功', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    acting.value = false
  }
}

async function complete() {
  acting.value = true
  try {
    await api.completeOrder(route.params.id, '志愿者确认完成')
    toast('已完成', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    acting.value = false
  }
}

async function submitRate() {
  acting.value = true
  try {
    await api.rateOrder(route.params.id, ratingScore.value, ratingComment.value.trim())
    rateShow.value = false
    toast('感谢评价', 'success')
    await load()
  } catch (e) {
    toastError(e)
  } finally {
    acting.value = false
  }
}

async function loadMatch() {
  matchLoading.value = true
  try {
    match.value = await api.matchOrder(route.params.id, 5)
    showMatch.value = true
  } catch (e) {
    toastError(e)
  } finally {
    matchLoading.value = false
  }
}

onMounted(load)
watch(() => route.params.id, load)
</script>
