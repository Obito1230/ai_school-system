<template>
  <div>
    <div class="stu-head">发布求助</div>
    <div class="stu-seg">
      <button :class="{ on: mode === 'text' }" @click="mode = 'text'">
        <AppIcon name="text" :size="15" />文字发布
      </button>
      <button :class="{ on: mode === 'voice' }" @click="mode = 'voice'">
        <AppIcon name="mic" :size="15" />语音发布
      </button>
      <button :class="{ on: mode === 'photo' }" @click="mode = 'photo'">
        <AppIcon name="camera" :size="15" />拍照报修
      </button>
    </div>

    <!-- 文字 -->
    <div v-show="mode === 'text'" class="card stu-page-card">
      <textarea
        v-model="text"
        class="input"
        placeholder="例如：明天上午帮我从图书馆借三本书送到 6 号楼…"
      ></textarea>
      <button class="btn block" style="margin-top: 12px" :disabled="parsing" @click="parseText">
        {{ parsing ? 'AI 解析中…' : '智能解析' }}
      </button>
      <p class="small muted" style="margin-top: 8px">
        解析会生成一张草稿工单，核对槽位后再确认发布。
      </p>
      <div class="stu-examples">
        <span class="lbl">没想好怎么写？点一句直接套用</span>
        <button
          v-for="s in examples"
          :key="s"
          class="stu-example"
          type="button"
          @click="text = s"
        >{{ s }}</button>
      </div>
      <ul class="stu-tips">
        <li>解析结果可以逐项改，确认后才会正式发布</li>
        <li>L3 高风险描述会被直接拦截，不进入广场</li>
        <li>完成后双方互评，信用分会影响后续匹配排序</li>
      </ul>
    </div>

    <!-- 语音 -->
    <div v-show="mode === 'voice'" class="card stu-page-card" style="text-align: center">
      <p class="small muted">按住下方按钮说话，松开自动识别</p>
      <button
        class="stu-rec"
        :class="{ rec: recording }"
        type="button"
        @mousedown.prevent="startRec"
        @mouseup.prevent="stopRec"
        @mouseleave="recording && stopRec()"
        @touchstart.prevent="startRec"
        @touchend.prevent="stopRec"
      >
        <span class="stu-rec-ico"><AppIcon name="mic" :size="30" :stroke="1.8" /></span>
        <span>{{ recording ? '松开识别' : '按住说话' }}</span>
      </button>
      <p class="small muted">{{ voiceState || '支持中文语音求助（Demo 为模拟识别）' }}</p>
    </div>

    <!-- 拍照 -->
    <div v-show="mode === 'photo'" class="card stu-page-card" style="text-align: center">
      <p class="small muted">拍下故障现场，AI 自动识别生成工单（识别结果可修改）</p>
      <input ref="fileInput" type="file" accept="image/*" capture="environment" style="display: none" @change="onFile" />
      <button class="btn ghost block" style="margin-top: 10px" @click="fileInput?.click()">
        <AppIcon name="camera" :size="16" />选择 / 拍摄照片
      </button>
      <img v-if="photoDataUrl" :src="photoDataUrl" class="stu-photo-preview" alt="故障照片预览" />
      <input v-model="photoNote" class="input" placeholder="补充说明（可空）：如 &quot;插座冒火星了&quot;" style="margin-top: 10px" />
      <button class="btn block" style="margin-top: 10px" :disabled="visionLoading" @click="recognizePhoto">
        {{ visionLoading ? 'AI 识别中…' : 'AI 识别' }}
      </button>
      <p class="small muted">{{ photoState }}</p>
    </div>

    <!-- 解析结果 / 可编辑表单 -->
    <div v-if="showForm">
      <div class="stu-tip" :class="{ warn: !autoPublished }">
        {{ tipText }}
        <AiModeBadge :ai="aiMeta" />
      </div>
      <div v-if="aiMeta && aiMeta.fallback_reason" class="stu-fallback-tip">
        AI 降级原因：{{ aiMeta.fallback_reason }}
      </div>
      <div class="card stu-page-card">
        <div class="field">
          <label>任务类型</label>
          <select v-model="form.task_type" class="input">
            <option v-for="t in types" :key="t" :value="t">{{ t }}</option>
          </select>
        </div>
        <div class="field">
          <label>紧急程度</label>
          <select v-model="form.urgency" class="input">
            <option v-for="u in urgencies" :key="u" :value="u">{{ u }}</option>
          </select>
        </div>
        <div class="field">
          <label>地点</label>
          <input v-model="form.location" class="input" placeholder="如：图书馆" />
        </div>
        <div class="field">
          <label>时间</label>
          <input v-model="form.time_slot" class="input" placeholder="如：明天上午" />
        </div>
        <div class="field">
          <label>需求描述</label>
          <textarea v-model="form.description" class="input"></textarea>
        </div>
        <button class="btn block" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : draft ? '确认发布 / 保存修改' : '确认发布' }}
        </button>
        <p v-if="autoPublished" class="small muted" style="margin-top: 8px; text-align: center">
          当前已自动发布，可直接去「我的」查看；修改后会重新风控。
        </p>
      </div>
    </div>

    <AppModal v-model="blockedShow" title="⛔ 该需求已被拦截">
      <p class="muted" style="font-size: 13px; margin-bottom: 8px">
        拦截原因：{{ blockedOrder?.blocked_reason || '触发高风险规则' }}
      </p>
      <div class="card" style="margin: 0 0 12px">
        <p class="small">请通过官方渠道办理：</p>
        <p class="stu-channel">{{ blockedOrder?.official_channel_ref || '校内后勤服务中心 / 校园保卫处' }}</p>
      </div>
      <template #actions>
        <button class="btn ghost" type="button" @click="blockedShow = false">我知道了</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../../api'
import AiModeBadge from '../../components/AiModeBadge.vue'
import AppModal from '../../components/AppModal.vue'
import AppIcon from '../../components/AppIcon.vue'
import { TASK_TYPES, URGENCIES } from '../../utils/format'
import { toast, toastError } from '../../store/toast'

const router = useRouter()
const types = TASK_TYPES
const urgencies = URGENCIES

const mode = ref('text')
const text = ref('')
const examples = [
  '明天下午帮我把一箱书从图书馆搬到 6 号楼',
  '求高数第二章的辅导，一小时左右',
  '6 号楼三楼饮水机漏水了，需要报修'
]
const parsing = ref(false)
const submitting = ref(false)
const showForm = ref(false)
const draft = ref(null)
const autoPublished = ref(false)
const aiMeta = ref(null)
const tipText = ref('')

const form = reactive({ task_type: '生活互助', urgency: '普通', location: '', time_slot: '', description: '' })
const blockedShow = ref(false)
const blockedOrder = ref(null)

// ---------- 语音 ----------
const recording = ref(false)
const voiceState = ref('')
let recorder = null
let chunks = []

async function startRec() {
  if (recorder) return
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    recorder = new MediaRecorder(stream)
    chunks = []
    recorder.ondataavailable = (e) => chunks.push(e.data)
    recorder.start()
    recording.value = true
    voiceState.value = '正在录音…'
  } catch (e) {
    toast('无法访问麦克风：' + e.message, 'error')
  }
}

async function stopRec() {
  if (!recorder) return
  const mr = recorder
  recorder = null
  recording.value = false
  const done = new Promise((resolve) => (mr.onstop = resolve))
  mr.stop()
  await done
  mr.stream.getTracks().forEach((t) => t.stop())
  if (!chunks.length) return
  voiceState.value = '识别中…'
  try {
    const blob = new Blob(chunks, { type: mr.mimeType || 'audio/webm' })
    const b64 = await new Promise((resolve, reject) => {
      const fr = new FileReader()
      fr.onload = () => resolve(String(fr.result).split(',')[1])
      fr.onerror = reject
      fr.readAsDataURL(blob)
    })
    const d = await api.asr({ audio_b64: b64, filename: 'rec.webm' })
    if (!d.transcript) throw new Error('识别失败，请重试')
    voiceState.value = `识别结果：${d.transcript}（置信度 ${Math.round((d.confidence || 0) * 100)}%）`
    await createFrom({ transcript: d.transcript, asr_confidence: d.confidence })
  } catch (e) {
    voiceState.value = '就绪'
    toastError(e)
  }
}

// ---------- 拍照 ----------
const fileInput = ref(null)
const photoDataUrl = ref('')
const photoNote = ref('')
const photoState = ref('')
const visionLoading = ref(false)
let photoB64 = ''

function onFile(ev) {
  const file = ev.target.files && ev.target.files[0]
  if (!file) return
  const img = new Image()
  img.onload = () => {
    const scale = Math.min(1, 800 / Math.max(img.width, img.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(img.width * scale)
    canvas.height = Math.round(img.height * scale)
    canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height)
    photoDataUrl.value = canvas.toDataURL('image/jpeg', 0.8)
    photoB64 = photoDataUrl.value.split(',')[1]
    photoState.value = `已选照片 ${canvas.width}×${canvas.height}，点击「AI 识别」`
  }
  img.src = URL.createObjectURL(file)
}

async function recognizePhoto() {
  if (!photoB64) {
    toast('请先选择照片', 'error')
    return
  }
  visionLoading.value = true
  photoState.value = 'AI 识别中…'
  try {
    const d = await api.vision({ image_b64: photoB64, note: photoNote.value.trim() })
    if (d.mode === 'degraded' && !d.description) {
      toast('视觉识别暂不可用，请改用文字 / 语音发布', 'error')
      photoState.value = '就绪'
      return
    }
    draft.value = null
    showForm.value = true
    autoPublished.value = false
    aiMeta.value = d.ai
    tipText.value = d.mode === 'glm-4v'
      ? `✅ AI 识别完成：${d.scene || '已识别场景'}（识别结果可修改）`
      : '⚠️ 视觉服务已降级，按附言解析（识别结果可修改）'
    form.task_type = d.task_type || '后勤服务'
    form.urgency = d.urgency || '普通'
    form.description = d.description || ''
    photoState.value = '识别完成，请核对下方信息'
  } catch (e) {
    photoState.value = '就绪'
    toastError(e)
  } finally {
    visionLoading.value = false
  }
}

// ---------- 解析 / 提交 ----------
async function parseText() {
  if (!text.value.trim()) {
    toast('请先输入你的需求', 'error')
    return
  }
  parsing.value = true
  try {
    await createFrom({ text: text.value.trim() })
  } catch (e) {
    toastError(e)
  } finally {
    parsing.value = false
  }
}

function fillForm(o) {
  form.task_type = o.task_type || '生活互助'
  form.urgency = o.urgency || '普通'
  form.location = o.location || ''
  form.time_slot = o.time_slot || ''
  form.description = o.description || ''
}

async function createFrom(payload) {
  const d = await api.createOrder(payload)
  const o = d.order
  aiMeta.value = d.ai
  if (d.blocked || o.status === 'blocked') {
    blockedOrder.value = o
    blockedShow.value = true
    showForm.value = false
    return
  }
  draft.value = o
  autoPublished.value = o.status === 'published'
  showForm.value = true
  fillForm(o)
  tipText.value = autoPublished.value
    ? `✅ 解析完成，风险等级 ${o.risk_level}，已自动发布（可修改后重新提交）`
    : `⚠️ 解析完成，风险等级 ${o.risk_level}，需人工复核，请核对后确认`
  window.scrollTo({ top: 260, behavior: 'smooth' })
}

async function submit() {
  submitting.value = true
  try {
    const body = {
      title: form.description.slice(0, 30),
      task_type: form.task_type,
      urgency: form.urgency,
      location: form.location.trim(),
      time_slot: form.time_slot.trim(),
      description: form.description.trim()
    }
    if (draft.value) {
      await api.confirmOrder(draft.value.id, body)
    } else {
      const d = await api.createOrder({ ...body, text: body.description })
      if (d.blocked || d.order.status === 'blocked') {
        blockedOrder.value = d.order
        blockedShow.value = true
        return
      }
    }
    toast('发布成功', 'success')
    router.push('/app/me')
  } catch (e) {
    toastError(e)
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => {
  if (recorder) {
    try {
      recorder.stream.getTracks().forEach((t) => t.stop())
    } catch (e) {
      /* ignore */
    }
    recorder = null
  }
})
</script>
