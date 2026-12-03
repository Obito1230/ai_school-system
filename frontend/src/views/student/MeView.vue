<template>
  <div>
    <div class="card stu-profile">
      <div class="stu-avatar">{{ initial }}</div>
      <div class="grow">
        <div style="font-weight: 700">{{ user.real_name || user.username || '同学' }}</div>
        <div class="small muted">{{ user.username }} · {{ user.tenant_id }}</div>
      </div>
      <div class="stu-credit">
        <b>{{ user.credit_score ?? '-' }}</b>
        <span class="small muted">信用分</span>
      </div>
      <button class="stu-logout" type="button" @click="logout">退出</button>
    </div>

    <div class="card stu-page-card" style="padding: 12px 14px">
      <div class="row" style="cursor: pointer" @click="toggleCredit">
        <b class="stu-ledger-title"><AppIcon name="coins" :size="16" />我的信用记录</b>
        <span class="grow"></span>
        <span class="small muted">{{ creditOpen ? '收起 ▴' : '展开 ▾' }}</span>
      </div>
      <div v-if="creditOpen" style="margin-top: 10px">
        <div v-if="ledgerLoading" class="small muted">加载中…</div>
        <div v-else-if="!ledger.length" class="small muted">暂无积分变动记录</div>
        <div v-for="r in ledger" :key="r.id" class="stu-ledger-row">
          <div class="grow">
            <div class="small" style="font-weight: 600">
              {{ eventLabel(r.event) }}
              <span :class="r.delta > 0 ? 'stu-delta-up' : 'stu-delta-down'">
                {{ r.delta > 0 ? '+' : '' }}{{ r.delta }}
              </span>
            </div>
            <div class="small muted">{{ r.remark || '' }} · {{ formatTime(r.created_at) }}</div>
          </div>
          <button
            v-if="r.appealable"
            class="stu-appeal-btn"
            type="button"
            @click="openAppeal(r)"
          >申诉</button>
          <span v-else-if="r.appeal_status === 'pending'" class="stu-appeal-state pending">处理中</span>
          <span v-else-if="r.appeal_status === 'handled'" class="stu-appeal-state" :class="r.appeal_result === 'accept' ? 'ok' : 'muted'">
            {{ r.appeal_result === 'accept' ? '已恢复' : '已驳回' }}
          </span>
          <span v-else class="stu-appeal-state muted">已过申诉期</span>
        </div>
      </div>
    </div>

    <div class="stu-tabs">
      <button :class="{ on: tab === 'pub' }" @click="tab = 'pub'">我发布的</button>
      <button :class="{ on: tab === 'acc' }" @click="tab = 'acc'">我承接的</button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="!items.length" class="stu-list">
      <div class="empty">暂无{{ tab === 'pub' ? '发布' : '承接' }}的工单</div>
    </div>
    <div v-else class="stu-list">
      <div
        v-for="o in items"
        :key="o.id"
        class="card stu-order-card"
        :class="'rk-' + (o.risk_level || 'L1').toLowerCase()"
        @click="$router.push('/app/order/' + o.id)"
      >
        <div class="stu-title-row">
          <span v-if="o.is_official" class="stu-official">官方</span>
          <RiskTag v-else-if="o.risk_level && o.risk_level !== 'L1'" :level="o.risk_level" />
          <div class="stu-order-title">{{ o.title || o.description || '(无标题)' }}</div>
          <StatusTag :status="o.status" />
        </div>
        <div class="stu-meta"><span><AppIcon name="clock" :size="13" />{{ formatShort(o.created_at) }}</span><span>{{ o.task_type }}</span></div>
      </div>
    </div>

    <AppModal v-model="appealShow" :title="'申诉 · ' + eventLabel(appealTarget?.event)">
      <p class="small muted" style="margin: 4px 0 10px">
        流水 #{{ appealTarget?.id }}：请说明您认为该加减分有误的理由，提交后由管理员处理。
        <template v-if="appealTarget?.appeal_deadline">（申诉截止 {{ appealTarget.appeal_deadline }}）</template>
      </p>
      <textarea v-model="appealReason" class="input" placeholder="例如：该次任务已按约定完成，扣分有误"></textarea>
      <template #actions>
        <button class="btn ghost" type="button" @click="appealShow = false">取消</button>
        <button class="btn" type="button" :disabled="appealSubmitting" @click="submitAppeal">提交申诉</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../../api'
import { auth, clearSession, updateUser } from '../../store/auth'
import { toast, toastError } from '../../store/toast'
import RiskTag from '../../components/RiskTag.vue'
import StatusTag from '../../components/StatusTag.vue'
import AppModal from '../../components/AppModal.vue'
import AppIcon from '../../components/AppIcon.vue'
import { EVENT_LABEL, formatShort, formatTime } from '../../utils/format'

const router = useRouter()
const user = computed(() => auth.user || {})
const initial = computed(() => {
  const name = user.value.real_name || user.value.username || '同学'
  return String(name).trim().slice(0, 1)
})
const tab = ref('pub')
const all = ref([])
const loading = ref(true)

const creditOpen = ref(false)
const ledger = ref([])
const ledgerLoading = ref(false)
const ledgerLoaded = ref(false)

const appealShow = ref(false)
const appealTarget = ref(null)
const appealReason = ref('')
const appealSubmitting = ref(false)

const items = computed(() => {
  const key = tab.value === 'pub' ? 'requester_id' : 'volunteer_id'
  return all.value.filter((o) => String(o[key]) === String(user.value.id))
})

function eventLabel(e) {
  return EVENT_LABEL[e] || e || '积分变动'
}

async function loadMe() {
  loading.value = true
  try {
    const d = await api.myOrders({ size: 200 })
    all.value = d.items || []
    const me = await api.me()
    updateUser(me)
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
}

async function toggleCredit() {
  creditOpen.value = !creditOpen.value
  if (!creditOpen.value || ledgerLoaded.value) return
  ledgerLoading.value = true
  try {
    const d = await api.ledger(user.value.id, 1, 50)
    ledger.value = d.items || []
    ledgerLoaded.value = true
  } catch (e) {
    toastError(e)
  } finally {
    ledgerLoading.value = false
  }
}

function openAppeal(row) {
  appealTarget.value = row
  appealReason.value = ''
  appealShow.value = true
}

async function submitAppeal() {
  if (!appealReason.value.trim()) {
    toast('请填写申诉理由', 'error')
    return
  }
  appealSubmitting.value = true
  try {
    const d = await api.appeal(appealTarget.value.id, appealReason.value.trim())
    appealShow.value = false
    toast(d.message || '申诉已提交', 'success')
  } catch (e) {
    toastError(e)
  } finally {
    appealSubmitting.value = false
  }
}

function logout() {
  clearSession('app')
  router.replace('/app/login')
}

onMounted(loadMe)
</script>
