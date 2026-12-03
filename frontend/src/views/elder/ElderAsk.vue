<template>
  <div>
    <div class="el-head">我要求助</div>

    <div v-show="mode === 'voice' && !showForm" class="el-card" style="text-align: center">
      <h2>按住下面按钮说话</h2>
      <p class="el-hint">说清楚：什么时候、在哪儿、需要什么帮助</p>
      <button
        class="el-mic"
        :class="{ rec: recording }"
        type="button"
        @mousedown.prevent="startRec"
        @mouseup.prevent="stopRec"
        @mouseleave="recording && stopRec()"
        @touchstart.prevent="startRec"
        @touchend.prevent="stopRec"
        @contextmenu.prevent
      >
        <span class="ico"><AppIcon name="mic" :size="54" :stroke="1.7" /></span>
        <span>{{ recording ? '松开结束' : '按住说话' }}</span>
      </button>
      <div class="el-hint">{{ recState }}</div>
      <button class="el-bigbtn ghost" type="button" @click="mode = 'text'">不会说？打字求助</button>
    </div>

    <div v-show="mode === 'text' && !showForm" class="el-card">
      <h2>打字求助</h2>
      <textarea
        v-model="text"
        class="el-input"
        placeholder="例如：明天上午请人帮我在图书馆取一份资料"
      ></textarea>
      <button class="el-bigbtn" type="button" :disabled="parsing" @click="parseText">
        {{ parsing ? '识别中…' : '识别一下' }}
      </button>
      <button class="el-bigbtn ghost" type="button" @click="mode = 'voice'">返回语音</button>
    </div>

    <div v-if="showForm" class="el-card">
      <h2>请核对求助内容</h2>
      <p class="el-hint">点一下每一行，就可以修改</p>

      <button class="el-row" type="button" @click="editType">
        <span class="k">帮助类型</span>
        <span class="v">{{ form.task_type }}<em>修改 ›</em></span>
      </button>
      <button class="el-row" type="button" @click="editUrgency">
        <span class="k">着急程度</span>
        <span class="v">{{ elderUrgency(form.urgency) }}<em>修改 ›</em></span>
      </button>
      <button class="el-row" type="button" @click="editField('location', '地点', '例如：图书馆三楼')">
        <span class="k">地点</span>
        <span class="v">{{ form.location || '未填写' }}<em>修改 ›</em></span>
      </button>
      <button class="el-row" type="button" @click="editField('time_slot', '时间', '例如：明天上午')">
        <span class="k">时间</span>
        <span class="v">{{ form.time_slot || '未填写' }}<em>修改 ›</em></span>
      </button>
      <button class="el-row" type="button" @click="editField('description', '具体情况', '请把需要帮助的事情说清楚')">
        <span class="k">具体情况</span>
        <span class="v">{{ form.description }}<em>修改 ›</em></span>
      </button>

      <button class="el-bigbtn ok" type="button" :disabled="publishing" @click="publish">
        {{ publishing ? '发布中…' : '确认发布' }}
      </button>
      <button class="el-bigbtn ghost" type="button" @click="reset">再说一次</button>
    </div>

    <!-- 大字编辑弹窗：点行修改，替代表单输入 -->
    <AppModal v-model="editShow" :title="editTitle">
      <div v-if="editKind === 'type'" class="el-opts">
        <button
          v-for="t in types"
          :key="t"
          type="button"
          :class="{ on: form.task_type === t }"
          @click="pickType(t)"
        >{{ t }}</button>
      </div>
      <div v-else-if="editKind === 'urgency'" class="el-opts">
        <button
          v-for="u in urgencies"
          :key="u"
          type="button"
          :class="{ on: form.urgency === u }"
          @click="pickUrgency(u)"
        >{{ elderUrgency(u) }}</button>
      </div>
      <template v-else>
        <textarea
          v-if="editKey === 'description'"
          v-model="editValue"
          class="el-input"
          :placeholder="editPlaceholder"
        ></textarea>
        <input v-else v-model="editValue" class="el-input" :placeholder="editPlaceholder" />
        <button class="el-bigbtn ok" type="button" @click="saveEdit">保存</button>
      </template>
      <template #actions>
        <button class="el-bigbtn ghost" type="button" @click="editShow = false">取消</button>
      </template>
    </AppModal>

    <AppModal v-model="blockedShow" title="⚠️ 需要通过官方渠道办理">
      <p>您反映的事项（{{ blockedOrder?.task_type || '相关服务' }}）已由学校统一服务：</p>
      <p style="font-size: 28px; font-weight: 800; margin: 12px 0">
        {{ blockedOrder?.official_channel_ref || '校内后勤服务中心' }}
      </p>
      <p class="el-hint">请拨打对应电话或到服务点现场办理，更安全可靠。</p>
      <template #actions>
        <button class="el-bigbtn ok" type="button" @click="closeBlocked">我知道了</button>
      </template>
    </AppModal>

    <AppModal v-model="successShow" title="✅ 发布成功">
      <p>已发布到任务广场，学生看到后会尽快联系。<br />可以在「我的工单」里查看进展。</p>
      <template #actions>
        <button class="el-bigbtn ok" type="button" @click="goMine">看我的工单</button>
        <button class="el-bigbtn ghost" type="button" @click="goHome">回首页</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../../api'
import AppModal from '../../components/AppModal.vue'
import AppIcon from '../../components/AppIcon.vue'
import { TASK_TYPES, URGENCIES, elderUrgency } from '../../utils/format'
import { toast, toastError } from '../../store/toast'
import { speak } from '../../utils/speech'

const router = useRouter()
const types = TASK_TYPES
const urgencies = URGENCIES

const mode = ref('voice')
const text = ref('')
const parsing = ref(false)
const publishing = ref(false)
const showForm = ref(false)
const form = reactive({ task_type: '生活互助', urgency: '普通', location: '', time_slot: '', description: '' })

const editShow = ref(false)
const editKind = ref('')
const editTitle = ref('')
const editKey = ref('')
const editValue = ref('')
const editPlaceholder = ref('')

const recording = ref(false)
const recState = ref('')
const asrMode = ref('')
const blockedShow = ref(false)
const blockedOrder = ref(null)
const successShow = ref(false)
let recorder = null
let chunks = []

async function startRec() {
  if (recorder) return
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    const mr = new MediaRecorder(stream)
    recorder = mr
    chunks = []
    mr.ondataavailable = (e) => chunks.push(e.data)
    mr.onstop = async () => {
      stream.getTracks().forEach((t) => t.stop())
      recState.value = '识别中…'
      try {
        const blob = new Blob(chunks, { type: mr.mimeType || 'audio/webm' })
        const b64 = await new Promise((resolve) => {
          const fr = new FileReader()
          fr.onload = () => resolve(String(fr.result).split(',')[1])
          fr.readAsDataURL(blob)
        })
        const d = await api.asr({ audio_b64: b64 })
        recState.value = ''
        asrMode.value = d.mode || ''
        if (d.mode === 'error' || !d.transcript) {
          mode.value = 'text'
          toast(d.note || '没听清楚，请改用打字求助', 'error', 4200)
          return
        }
        if (d.mode === 'demo') {
          toast('演示模式：使用示例内容，请核对后再发布', 'info', 3600)
        }
        await doParse(d.transcript)
      } catch (e) {
        recState.value = ''
        toastError(e)
      }
    }
    mr.start()
    recording.value = true
    recState.value = '正在录音，请说话…'
  } catch (e) {
    toast('无法使用麦克风，请改用打字求助', 'error')
  }
}

function stopRec() {
  const mr = recorder
  if (mr && mr.state !== 'inactive') {
    recorder = null
    recording.value = false
    mr.stop()
  }
}

async function parseText() {
  if (!text.value.trim()) {
    toast('请先输入求助内容', 'error')
    return
  }
  parsing.value = true
  try {
    await doParse(text.value.trim())
  } catch (e) {
    toastError(e)
  } finally {
    parsing.value = false
  }
}

async function doParse(sourceText) {
  const d = await api.parse(sourceText)
  form.task_type = d.task_type || '生活互助'
  form.urgency = d.urgency || '普通'
  form.location = d.location || ''
  form.time_slot = d.time_slot || ''
  form.description = d.description || sourceText
  showForm.value = true
  speak('已识别为：' + form.task_type + '，' + elderUrgency(form.urgency) + '，'
    + (form.location || '地点没说') + '，' + (form.time_slot || '时间没说') + '。请核对，点一下每一行可以修改。')
  window.scrollTo({ top: 200, behavior: 'smooth' })
}

// ---------- 点行修改：大字弹窗，避免老人面对密集表单 ----------
function editType() {
  editKind.value = 'type'
  editTitle.value = '选择帮助类型'
  editShow.value = true
}

function pickType(t) {
  form.task_type = t
  editShow.value = false
}

function editUrgency() {
  editKind.value = 'urgency'
  editTitle.value = '选择着急程度'
  editShow.value = true
}

function pickUrgency(u) {
  form.urgency = u
  editShow.value = false
}

function editField(key, title, placeholder) {
  editKind.value = 'text'
  editKey.value = key
  editTitle.value = '修改' + title
  editValue.value = form[key] || ''
  editPlaceholder.value = placeholder
  editShow.value = true
}

function saveEdit() {
  if (editKey.value === 'description' && !editValue.value.trim()) {
    toast('请把需要帮助的事情说清楚', 'error')
    return
  }
  form[editKey.value] = editValue.value.trim()
  editShow.value = false
}

async function publish() {
  if (!form.description.trim()) {
    toast('请填写具体情况', 'error')
    return
  }
  publishing.value = true
  try {
    const d = await api.createOrder({
      transcript: form.description,
      task_type: form.task_type,
      urgency: form.urgency,
      location: form.location,
      time_slot: form.time_slot,
      description: form.description
    })
    if (d.blocked || d.order.status === 'blocked') {
      blockedOrder.value = d.order
      blockedShow.value = true
      return
    }
    successShow.value = true
  } catch (e) {
    toastError(e)
  } finally {
    publishing.value = false
  }
}

function reset() {
  showForm.value = false
  text.value = ''
  form.description = ''
  form.location = ''
  form.time_slot = ''
}

function closeBlocked() {
  blockedShow.value = false
  router.replace('/elder/home')
}
function goMine() {
  successShow.value = false
  router.replace('/elder/mine')
}
function goHome() {
  successShow.value = false
  router.replace('/elder/home')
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
