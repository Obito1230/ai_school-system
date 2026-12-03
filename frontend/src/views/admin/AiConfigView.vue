<template>
  <div>
    <div class="ad-config-grid">
      <!-- 左：配置表单 -->
      <div class="ad-panel">
        <h3>AI 接入配置</h3>
        <div class="row" style="margin-bottom: 12px; gap: 8px; flex-wrap: wrap">
          <span class="status-badge" :class="cfg.configured ? 'st-published' : 'st-cancelled'">
            {{ cfg.configured ? '已配置' : '未配置（自动降级规则引擎）' }}
          </span>
          <span class="status-badge">{{ sourceLabelText }}</span>          <span class="status-badge">{{ cfg.model }}</span>
        </div>

        <div class="field">
          <label>API Key（保存后仅显示脱敏值）</label>
          <input
            v-model.trim="form.api_key"
            class="input"
            type="password"
            :placeholder="cfg.api_key_masked ? '已配置：' + cfg.api_key_masked + '（留空不修改）' : '粘贴智谱 API Key'"
            autocomplete="new-password"
          />
          <p class="ad-hint">Key 只保存在本地数据库 / .env，不会返回给前端明文。</p>
        </div>
        <div class="field">
          <label>Base URL（OpenAI 兼容端点）</label>
          <input v-model.trim="form.base_url" class="input" />
        </div>
        <div class="form-grid">
          <div class="field">
            <label>文本模型</label>
            <input v-model.trim="form.model" class="input" />
          </div>
          <div class="field">
            <label>视觉模型</label>
            <input v-model.trim="form.vl_model" class="input" />
          </div>
          <div class="field">
            <label>超时（秒，1~120）</label>
            <input v-model.number="form.timeout_seconds" class="input" type="number" min="1" max="120" />
          </div>
          <div class="field">
            <label>失败重试（0~3）</label>
            <input v-model.number="form.max_retries" class="input" type="number" min="0" max="3" />
          </div>
        </div>
        <div class="field">
          <label>HTTP 代理（可空，如 http://127.0.0.1:7890）</label>
          <input v-model.trim="form.proxy" class="input" placeholder="留空表示直连" />
        </div>

        <div class="row" style="gap: 8px; flex-wrap: wrap">
          <button class="btn" type="button" :disabled="saving" @click="save">
            {{ saving ? '保存中…' : '保存配置' }}
          </button>
          <button class="btn ghost" type="button" :disabled="testing" @click="test">
            {{ testing ? '测试中…' : '⚡ 测试连接' }}
          </button>
          <button class="btn ghost" type="button" @click="clearKey">清除 Key</button>
        </div>
        <p class="ad-hint" style="margin-top: 8px">
          配置保存在 app_configs 表，保存后立即生效，<b>不需要重启服务</b>；
          旧版只能改 .env 后重启，是"配了却不生效"的主要诱因之一。
        </p>
      </div>

      <!-- 右：测试结果 -->
      <div class="ad-panel">
        <h3>真实连通性测试</h3>
        <div class="ad-kv-line"><span class="k">请求地址</span><span class="v">{{ cfg.endpoint }}</span></div>
        <div class="ad-kv-line"><span class="k">当前模型</span><span class="v">{{ cfg.model }}</span></div>
        <div class="ad-kv-line"><span class="k">超时 / 重试</span><span class="v">{{ cfg.timeout_seconds }}s / {{ cfg.max_retries }}</span></div>
        <div class="ad-kv-line"><span class="k">Key 长度</span><span class="v">{{ cfg.api_key_length || 0 }}</span></div>
        <div class="ad-kv-line"><span class="k">最近测试</span><span class="v">{{ cfg.last_test_at || '尚未测试' }}</span></div>

        <div v-if="result" class="ad-test-result" :class="result.ok ? 'ok' : 'fail'">
          <div class="head">
            {{ result.ok ? '✅ 连接成功' : '❌ 连接失败' }}
            <span class="ad-note" style="font-weight: 400">HTTP {{ result.http_status || '—' }} · {{ result.latency_ms }}ms</span>
          </div>
          <div>{{ result.diagnosis }}</div>
          <div v-if="result.reply" style="margin-top: 4px">模型回复：<code class="ad-code">{{ result.reply }}</code></div>
          <div v-if="result.error_code" style="margin-top: 4px">
            错误码：<code class="ad-code">{{ result.error_code }}</code>
            <span v-if="result.error_message"> · {{ result.error_message }}</span>
          </div>
          <div v-if="result.suggestion" style="margin-top: 6px">建议：{{ result.suggestion }}</div>
          <div class="ad-note" style="margin-top: 6px">测试时间：{{ result.tested_at }}</div>
        </div>
        <div v-else-if="cfg.last_test" class="ad-test-result" :class="cfg.last_test.ok ? 'ok' : 'fail'">
          <div class="head">{{ cfg.last_test.ok ? '✅ 上次测试成功' : '❌ 上次测试失败' }}</div>
          <div>{{ cfg.last_test.diagnosis }}</div>
          <div class="ad-note">测试时间：{{ cfg.last_test_at }}</div>
        </div>
        <div v-else class="empty" style="margin-top: 12px">
          点击「测试连接」会真实调用一次上游模型，只有返回 ok=true 才代表配置可用。
        </div>

        <h3 style="margin-top: 18px">Function Calling 工具注册表</h3>
        <div v-for="t in tools" :key="t.name" class="ad-kv-line">
          <span class="k"><code class="ad-code">{{ t.name }}</code></span>
          <span class="v">{{ t.description }}</span>
        </div>
      </div>
    </div>

    <!-- 语音识别 -->
    <div class="ad-panel">
      <h3>语音转写</h3>
      <div class="row" style="gap: 8px; flex-wrap: wrap; margin-bottom: 10px">
        <span class="status-badge" :class="cfg.asr && cfg.asr.configured ? 'st-published' : 'st-pending_manual_review'">
          {{ cfg.asr && cfg.asr.configured ? '已接入真实识别' : '演示模式' }}
        </span>
        <span class="ad-note">{{ cfg.asr && cfg.asr.note }}</span>
      </div>
      <div class="form-grid">
        <div class="field">
          <label>服务提供方</label>
          <select v-model="asr.provider" class="input">
            <option value="mock">mock（演示，不调用上游）</option>
            <option value="openai">openai（/audio/transcriptions 兼容）</option>
          </select>
        </div>
        <div class="field">
          <label>模型</label>
          <input v-model.trim="asr.model" class="input" placeholder="whisper-1" />
        </div>
      </div>
      <div class="field">
        <label>Base URL</label>
        <input v-model.trim="asr.base_url" class="input" placeholder="https://api.openai.com/v1" />
      </div>
      <div class="field">
        <label>API Key（留空不修改；演示模式可不填）</label>
        <input
          v-model.trim="asr.api_key"
          class="input"
          type="password"
          :placeholder="cfg.asr && cfg.asr.api_key_masked ? '已配置：' + cfg.asr.api_key_masked : '粘贴语音服务 Key'"
          autocomplete="new-password"
        />
      </div>
      <div class="field" style="width: 200px">
        <label>超时（秒，5~60）</label>
        <input v-model.number="asr.timeout_seconds" class="input" type="number" min="5" max="60" />
      </div>
      <div class="row" style="gap: 8px">
        <button class="btn" type="button" :disabled="asrSaving" @click="saveAsr">
          {{ asrSaving ? '保存中…' : '保存语音配置' }}
        </button>
        <button class="btn ghost" type="button" @click="clearAsrKey">清除 Key</button>
      </div>
      <p class="ad-hint">
        不配 Key 时语音会返回示例文本，并在适老端标注“演示模式”，不会伪装成真实识别。
        真实接入可对接任意提供 OpenAI 兼容转写接口的服务。
      </p>
    </div>

    <!-- 品牌信息 -->
    <div class="ad-panel">
      <h3>品牌与联系方式</h3>
      <div class="form-grid">
        <div class="field">
          <label>学校名称</label>
          <input v-model.trim="brand.brand_name" class="input" placeholder="济南大学" />
        </div>
        <div class="field">
          <label>校内服务电话（可空）</label>
          <input v-model.trim="brand.campus_phone" class="input" placeholder="如 0531-12345678" />
        </div>
      </div>
      <div class="row" style="gap: 8px">
        <button class="btn" type="button" :disabled="brandSaving" @click="saveBrand">
          {{ brandSaving ? '保存中…' : '保存品牌信息' }}
        </button>
        <span class="ad-note">会用在三端入口页和适老端紧急提示里，换学校不用改代码。</span>
      </div>
    </div>

    <!-- 匹配权重 -->
    <div class="ad-panel">
      <h3>智能匹配权重（多要素加权 · 可解释）</h3>
      <div class="row" style="gap: 14px; flex-wrap: wrap; align-items: flex-end">
        <div class="field" style="width: 150px; margin-bottom: 0">
          <label>技能匹配</label>
          <input v-model.number="weights.skill" class="input" type="number" step="0.05" min="0" />
        </div>
        <div class="field" style="width: 150px; margin-bottom: 0">
          <label>信用分</label>
          <input v-model.number="weights.credit" class="input" type="number" step="0.05" min="0" />
        </div>
        <div class="field" style="width: 150px; margin-bottom: 0">
          <label>完成率</label>
          <input v-model.number="weights.completion" class="input" type="number" step="0.05" min="0" />
        </div>
        <div class="field" style="width: 150px; margin-bottom: 0">
          <label>空闲度</label>
          <input v-model.number="weights.availability" class="input" type="number" step="0.05" min="0" />
        </div>
      </div>
      <div class="field" style="margin-top: 14px; margin-bottom: 0">
        <label>调整依据（必填，会写入审计日志）</label>
        <input
          v-model.trim="weightReason"
          class="input"
          placeholder="例如：复核 20 单后发现熟手响应更快，技能权重从 0.35 调到 0.40"
        />
      </div>
      <div style="margin-top: 12px">
        <button class="btn" type="button" :disabled="weightSaving" @click="saveWeights">
          {{ weightSaving ? '保存中…' : '保存权重' }}
        </button>
      </div>
      <p class="ad-hint">
        保存时按总和归一化；实际生效权重：技能 {{ norm.skill }} · 信用 {{ norm.credit }} ·
        完成率 {{ norm.completion }} · 空闲度 {{ norm.availability }}（来源：{{ weightSource }}）。
        打分由确定性规则引擎完成，不调用生成式模型。
      </p>
    </div>

    <!-- 调用日志 -->
    <div class="ad-panel">
      <h3>AI 调用留痕（最近 20 次）</h3>
      <div v-if="!logs.length" class="ad-note">暂无调用记录</div>
      <div v-else class="ad-table-wrap" style="box-shadow: none">
        <table class="ad-table">
          <thead>
            <tr><th>时间</th><th>场景</th><th>结果</th><th>HTTP</th><th>耗时</th><th>模型</th><th>错误</th><th>操作人</th></tr>
          </thead>
          <tbody>
            <tr v-for="l in logs.slice(0, 20)" :key="l.id">
              <td class="ad-sub">{{ formatTime(l.created_at) }}</td>
              <td>{{ sceneLabel(l.scene) }}</td>
              <td>
                <span class="status-badge" :class="l.ok ? 'st-published' : 'st-blocked'">{{ l.ok ? '成功' : '失败' }}</span>
              </td>
              <td class="ad-sub">{{ l.http_status || '—' }}</td>
              <td class="ad-sub">{{ l.latency_ms }}ms</td>
              <td class="ad-sub">{{ l.model || '—' }}</td>
              <td class="ad-clip ad-sub" :title="l.error_message">{{ l.error_code || '—' }}{{ l.error_message ? ' · ' + l.error_message : '' }}</td>
              <td class="ad-sub">{{ l.operator }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <AppModal v-model="clearShow" title="清除 API Key">
      <p>清除后将立即降级为本地规则引擎（功能仍可用，但不再调用大模型）。确认清除？</p>
      <template #actions>
        <button class="btn ghost" type="button" @click="clearShow = false">取消</button>
        <button class="btn danger" type="button" :disabled="saving" @click="doClear">确认清除</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { api } from '../../api'
import { toast, toastError } from '../../store/toast'
import { formatTime } from '../../utils/format'
import AppModal from '../../components/AppModal.vue'

const cfg = ref({})
const form = reactive({
  api_key: '',
  base_url: '',
  model: '',
  vl_model: '',
  timeout_seconds: 20,
  max_retries: 1,
  proxy: ''
})
const result = ref(null)
const logs = ref([])
const tools = ref([])
const saving = ref(false)
const testing = ref(false)
const clearShow = ref(false)

const asr = reactive({ provider: 'mock', base_url: '', model: '', api_key: '', timeout_seconds: 15 })
const asrSaving = ref(false)
const brand = reactive({ brand_name: '济南大学', campus_phone: '' })
const brandSaving = ref(false)

const weights = reactive({ skill: 0.35, credit: 0.3, completion: 0.2, availability: 0.15 })
const norm = reactive({ skill: 0.35, credit: 0.3, completion: 0.2, availability: 0.15 })
const weightSource = ref('default(AHP 初值)')
const weightSaving = ref(false)
const weightReason = ref('')

const sourceLabel = computed(() => {
  const s = cfg.value.source
  if (s === 'database') return '数据库（可在线修改）'
  if (s === 'env') return '.env / 环境变量'
  return '未配置'
})
const sourceLabelText = computed(() => 'Key 来源：' + sourceLabel.value)

const SCENES = {
  parse: '智能解析',
  parse_retry: '解析重试',
  vision: '拍照识别',
  ask_rag: 'RAG 问答',
  ask_tool: '问答工具成文',
  tool_route: '工具路由',
  asr: '语音识别',
  config_test: '配置测试'
}
function sceneLabel(k) {
  return SCENES[k] || k
}

async function load() {
  try {
    cfg.value = await api.aiConfig()
    form.base_url = cfg.value.base_url
    form.model = cfg.value.model
    form.vl_model = cfg.value.vl_model
    form.timeout_seconds = cfg.value.timeout_seconds
    form.max_retries = cfg.value.max_retries
    form.proxy = cfg.value.proxy
    form.api_key = ''
    result.value = cfg.value.last_test || null
    const a = cfg.value.asr || {}
    asr.provider = a.provider || 'mock'
    asr.base_url = a.base_url || ''
    asr.model = a.model || ''
    asr.timeout_seconds = a.timeout_seconds || 15
    asr.api_key = ''
  } catch (e) {
    toastError(e)
  }
}

async function saveAsr() {
  asrSaving.value = true
  try {
    const body = {
      asr_provider: asr.provider,
      asr_base_url: asr.base_url,
      asr_model: asr.model,
      asr_timeout_seconds: asr.timeout_seconds
    }
    if (asr.api_key) body.asr_api_key = asr.api_key
    cfg.value = await api.saveAiConfig(body)
    asr.api_key = ''
    toast('语音配置已保存', 'success')
  } catch (e) {
    toastError(e)
  } finally {
    asrSaving.value = false
  }
}

async function clearAsrKey() {
  asrSaving.value = true
  try {
    cfg.value = await api.saveAiConfig({ asr_clear_key: true })
    toast('已清除语音 Key，回到演示模式', 'success')
  } catch (e) {
    toastError(e)
  } finally {
    asrSaving.value = false
  }
}

async function saveBrand() {
  brandSaving.value = true
  try {
    const d = await api.saveBrand({ brand_name: brand.brand_name, campus_phone: brand.campus_phone })
    brand.brand_name = d.brand_name
    brand.campus_phone = d.campus_phone
    toast('品牌信息已保存', 'success')
  } catch (e) {
    toastError(e)
  } finally {
    brandSaving.value = false
  }
}

async function loadAux() {
  try {
    const l = await api.aiLogs(50)
    logs.value = l.items || []
  } catch (e) {
    /* 日志失败不阻断配置页 */
  }
  try {
    const t = await api.tools()
    tools.value = t.tools || []
  } catch (e) {
    tools.value = []
  }
  try {
    const pub = await api.publicConfig()
    brand.brand_name = pub.brand_name || '济南大学'
    brand.campus_phone = pub.campus_phone || ''
  } catch (e) {
    /* ignore */
  }
  try {
    const w = await api.matchWeights()
    Object.assign(norm, w)
    Object.assign(weights, { skill: w.skill, credit: w.credit, completion: w.completion, availability: w.availability })
    weightSource.value = w.source
  } catch (e) {
    /* ignore */
  }
}

async function save() {
  saving.value = true
  try {
    const body = { ...form }
    if (!body.api_key) delete body.api_key
    cfg.value = await api.saveAiConfig(body)
    form.api_key = ''
    toast('配置已保存并生效', 'success')
    await load()
    await loadAux()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

async function test() {
  testing.value = true
  try {
    result.value = await api.testAi({
      api_key: form.api_key || '',
      base_url: form.base_url,
      model: form.model,
      timeout_seconds: form.timeout_seconds,
      proxy: form.proxy
    })
    if (result.value.ok) toast('连接成功，模型可用', 'success')
    else toast('连接失败：' + result.value.diagnosis, 'error', 5000)
    await load()
    await loadAux()
  } catch (e) {
    toastError(e)
  } finally {
    testing.value = false
  }
}

function clearKey() {
  clearShow.value = true
}

async function doClear() {
  saving.value = true
  try {
    await api.saveAiConfig({ clear_key: true })
    clearShow.value = false
    toast('已清除 Key，当前为规则引擎模式')
    await load()
    await loadAux()
  } catch (e) {
    toastError(e)
  } finally {
    saving.value = false
  }
}

async function saveWeights() {
  if (weightReason.value.trim().length < 2) {
    toast('请填写调整依据：审计需要能解释这次权重为什么改', 'error')
    return
  }
  weightSaving.value = true
  try {
    const d = await api.saveMatchWeights({ ...weights, adjust_reason: weightReason.value.trim() })
    Object.assign(norm, d)
    weightSource.value = d.source
    weightReason.value = ''
    toast('权重已保存（已按总和归一化，已记入审计）', 'success')
  } catch (e) {
    toastError(e)
  } finally {
    weightSaving.value = false
  }
}

onMounted(async () => {
  await load()
  await loadAux()
})
</script>
