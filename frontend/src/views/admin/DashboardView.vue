<template>
  <div>
    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="error" class="empty">{{ error }}</div>
    <template v-else-if="d">
      <div class="ad-cards">
        <div class="ad-stat">
          <div class="ad-stat-top">
            <span class="ad-stat-ico"><AppIcon name="users" :size="17" /></span>
            <span class="label">注册用户</span>
          </div>
          <div class="num">{{ d.total_users }}</div>
          <div class="hint">学生 / 适老 / 管理员</div>
        </div>
        <div class="ad-stat">
          <div class="ad-stat-top">
            <span class="ad-stat-ico"><AppIcon name="list" :size="17" /></span>
            <span class="label">工单总数</span>
          </div>
          <div class="num">{{ d.total_orders }}</div>
          <div class="hint">今日新增 {{ d.today_orders }}</div>
        </div>
        <div class="ad-stat">
          <div class="ad-stat-top">
            <span class="ad-stat-ico warn"><AppIcon name="search" :size="17" /></span>
            <span class="label">待人工复核</span>
          </div>
          <div class="num warn">{{ d.pending_review }}</div>
          <div class="hint">占全部工单 {{ pct(d.review_ratio, 1) }}</div>
        </div>
        <div class="ad-stat">
          <div class="ad-stat-top">
            <span class="ad-stat-ico bad"><AppIcon name="shield-off" :size="17" /></span>
            <span class="label">L3 硬拦截</span>
          </div>
          <div class="num bad">{{ d.blocked_l3 ?? d.blocked }}</div>
          <div class="hint">共拦截 {{ d.blocked }}（含人工驳回）</div>
        </div>
        <div class="ad-stat">
          <div class="ad-stat-top">
            <span class="ad-stat-ico ok"><AppIcon name="coins" :size="17" /></span>
            <span class="label">积分流水</span>
          </div>
          <div class="num ok">{{ d.credit_flows }}</div>
          <div class="hint">可追溯事件结算</div>
        </div>
      </div>

      <div class="ad-panel">
        <h3>AI 调用健康度（近 24 小时）</h3>
        <div class="ad-grid-2">
          <div>
            <div class="ad-kv-line"><span class="k">调用次数</span><span class="v">{{ ai.total }} 次</span></div>
            <div class="ad-kv-line"><span class="k">成功次数</span><span class="v">{{ ai.ok }} 次</span></div>
            <div class="ad-kv-line"><span class="k">成功率</span><span class="v">{{ successRate }}</span></div>
            <div class="ad-kv-line"><span class="k">平均耗时</span><span class="v">{{ ai.avg_latency_ms || 0 }} ms</span></div>
            <p class="ad-hint">
              每次上游调用都会写入 ai_call_logs；失败原因可在「AI 与匹配配置」查看并一键测试。
            </p>
          </div>
          <div>
            <div v-for="(v, k) in ai.scenes || {}" :key="k" class="ad-dist">
              <span class="name">{{ sceneLabel(k) }}</span>
              <div class="track">
                <div class="fill" :style="{ width: (v.total ? v.ok / v.total * 100 : 0) + '%' }"></div>
              </div>
              <span class="val">{{ v.ok }}/{{ v.total }}</span>
            </div>
            <div v-if="!Object.keys(ai.scenes || {}).length" class="ad-note">近 24 小时暂无 AI 调用</div>
          </div>
        </div>
      </div>

      <div class="ad-panel">
        <h3>复核质量与队列压力</h3>
        <div class="ad-kpi-row">
          <div class="ad-kpi">
            <div class="v">{{ d.review_changed ?? 0 }}</div>
            <div class="k">人工改判</div>
            <div class="d">复核后等级被调整的工单数</div>
          </div>
          <div class="ad-kpi">
            <div class="v">{{ d.review_avg_hours ?? 0 }}<small>h</small></div>
            <div class="k">平均复核耗时</div>
            <div class="d">从发布到给出复核结论</div>
          </div>
          <div class="ad-kpi">
            <div class="v" :class="{ warn: (d.pending_oldest_hours || 0) > 24 }">{{ d.pending_oldest_hours ?? 0 }}<small>h</small></div>
            <div class="k">最久待复核</div>
            <div class="d">队列里等待最久的一条</div>
          </div>
        </div>
        <p class="ad-hint">
          改判数持续偏高说明规则过严，最久等待超过 24 小时建议安排一次集中复核。
        </p>
      </div>

      <div class="ad-grid-2">
        <div class="ad-panel">
          <h3>近 7 日新建工单</h3>
          <div class="ad-bars">
            <div v-for="day in trend" :key="day.date" class="ad-bar-col">
              <div class="ad-bar-num" :class="{ zero: !day.created }">{{ day.created }}</div>
              <div class="ad-bar" :class="{ zero: !day.created }" :style="{ height: barHeight(day.created, maxCreated) + 'px' }"></div>
              <div class="ad-bar-label">{{ day.date.slice(5) }}</div>
            </div>
          </div>
          <div v-if="!maxCreated" class="ad-note" style="margin-top: 6px">近 7 天暂无新建工单</div>
          <div class="ad-legend"><span><i style="background: var(--c-primary)"></i>新建工单</span></div>
        </div>
        <div class="ad-panel">
          <h3>近 7 日拦截</h3>
          <div class="ad-bars">
            <div v-for="day in trend" :key="day.date" class="ad-bar-col">
              <div class="ad-bar-num" :class="{ zero: !day.blocked }">{{ day.blocked }}</div>
              <div class="ad-bar bad" :class="{ zero: !day.blocked }" :style="{ height: barHeight(day.blocked, maxBlocked) + 'px' }"></div>
              <div class="ad-bar-label">{{ day.date.slice(5) }}</div>
            </div>
          </div>
          <div v-if="!maxBlocked" class="ad-note" style="margin-top: 6px">近 7 天暂无拦截记录</div>
          <div class="ad-legend"><span><i style="background: var(--c-danger)"></i>L3 / 人工驳回拦截</span></div>
        </div>
      </div>

      <div class="ad-grid-2">
        <div class="ad-panel">
          <h3>工单状态分布</h3>
          <div v-for="(v, k) in d.orders_by_status" :key="k" class="ad-dist">
            <span class="name">{{ statusLabel(k) }}</span>
            <div class="track">
              <div class="fill" :style="{ width: (d.total_orders ? (v / d.total_orders * 100) : 0) + '%' }"></div>
            </div>
            <span class="val">{{ v }} 单</span>
          </div>
          <div v-if="!Object.keys(d.orders_by_status || {}).length" class="ad-note">暂无数据</div>
        </div>
        <div class="ad-panel">
          <h3>风险等级分布</h3>
          <div v-for="k in ['L1', 'L2', 'L3']" :key="k" class="ad-dist">
            <span class="name"><RiskTag :level="k" /></span>
            <div class="track">
              <div
                class="fill"
                :style="{
                  width: d.total_orders ? ((d.orders_by_risk_level[k] || 0) / d.total_orders * 100) + '%' : '0%',
                  background: k === 'L1' ? 'var(--c-ok)' : k === 'L2' ? 'var(--c-warn)' : 'var(--c-danger)'
                }"
              ></div>
            </div>
            <span class="val">{{ d.orders_by_risk_level[k] || 0 }} 单</span>
          </div>
          <div class="ad-note" style="margin-top: 8px">官方任务累计 {{ d.official_tasks }} 个</div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api'
import RiskTag from '../../components/RiskTag.vue'
import AppIcon from '../../components/AppIcon.vue'
import { pct, statusLabel } from '../../utils/format'

const d = ref(null)
const loading = ref(true)
const error = ref('')

const ai = computed(() => (d.value && d.value.ai_health) || {})
const successRate = computed(() => {
  const a = ai.value
  if (!a.total) return '—'
  return Math.round((a.ok / a.total) * 1000) / 10 + '%'
})
const trend = computed(() => {
  if (!d.value) return []
  return Object.entries(d.value.trend_7d || {}).map(([date, v]) => ({ date, ...v }))
})
const maxCreated = computed(() => Math.max(0, ...trend.value.map((t) => t.created)))
const maxBlocked = computed(() => Math.max(0, ...trend.value.map((t) => t.blocked)))

function barHeight(v, max) {
  return max > 0 ? Math.round((v / max) * 72) + 4 : 4
}

const SCENES = {
  parse: '智能解析',
  parse_retry: '解析重试',
  vision: '拍照识别',
  ask_rag: 'RAG 问答',
  ask_tool: '问答工具成文',
  tool_route: '工具路由',
  config_test: '配置测试'
}
function sceneLabel(k) {
  return SCENES[k] || k
}

onMounted(async () => {
  try {
    d.value = await api.dashboard()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
})
</script>
