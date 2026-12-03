<template>
  <div>
    <div class="stu-ai-head">
      <AppIcon name="spark" :size="17" />
      AI 助手
      <span>· RAG 知识库问答 · 流式输出</span>
    </div>

    <div ref="chatRef" class="card stu-chat">
      <div v-if="!chat.messages.length" class="stu-chat-empty">
        你好，我是校园助手「小互助」。<br />
        问问校园卡补办、图书借阅、报修流程…
      </div>
      <template v-for="(m, i) in chat.messages" :key="i">
        <div v-if="m.role === 'user'" class="stu-bubble-user">{{ m.text }}</div>
        <div v-else style="align-self: flex-start; max-width: 88%">
          <div class="stu-bubble-ai" :class="{ streaming: m.streaming }">{{ m.text }}</div>
          <div v-if="m.ai && m.ai.mode && m.ai.mode !== 'llm'" class="stu-fallback-tip" style="margin: 5px 0 0">
            {{ m.ai.mode === 'deterministic' ? m.ai.fallback_reason : '本次未使用模型：' + (m.ai.fallback_reason || '已降级为检索 / 规则模式') }}
          </div>
          <div v-if="m.sources && m.sources.length" class="stu-sources">
            <span class="small muted">来源：</span>
            <span v-for="(s, j) in m.sources" :key="j" class="stu-source-chip">{{ s.title || ('#' + s.id) }}</span>
          </div>
          <div v-if="m.ai && m.ai.mode === 'llm'" class="stu-sources">
            <AiModeBadge :ai="m.ai" />
            <span v-if="m.ai.latency_ms" class="small muted">{{ m.ai.latency_ms }}ms</span>
          </div>
        </div>
      </template>
      <div v-if="thinking" class="stu-thinking">
        <span class="stu-dot"></span><span class="stu-dot" style="animation-delay: .15s"></span>
        <span class="stu-dot" style="animation-delay: .3s"></span>
        <span style="margin-left: 4px">正在检索知识库…</span>
      </div>
    </div>

    <div class="stu-chips">
      <button v-for="c in chips" :key="c" class="stu-chip" type="button" @click="send(c)">{{ c }}</button>
    </div>

    <form class="stu-ai-form" @submit.prevent="submit">
      <input v-model="input" class="input" placeholder="输入你的问题…" autocomplete="off" />
      <button class="btn" type="submit" :disabled="busy">发送</button>
    </form>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { api, askStream } from '../../api'
import { aiChat as chat } from '../../store/aiChat'
import { toast } from '../../store/toast'
import AiModeBadge from '../../components/AiModeBadge.vue'
import AppIcon from '../../components/AppIcon.vue'

const chips = ['校园卡丢了怎么补办？', '图书馆最多能借几本书？', '宿舍报修流程是什么？', 'stu01 的信用分多少？']
const input = ref('')
const busy = ref(false)
const thinking = ref(false)
const chatRef = ref(null)

function scrollBottom() {
  nextTick(() => {
    if (chatRef.value) chatRef.value.scrollTop = chatRef.value.scrollHeight
  })
}

async function submit() {
  const q = input.value.trim()
  if (!q) return
  input.value = ''
  await send(q)
}

async function send(question) {
  if (busy.value) {
    toast('小互助还在回答中，请稍候…')
    return
  }
  busy.value = true
  thinking.value = true

  chat.messages.push({ role: 'user', text: question })
  chat.messages.push({ role: 'ai', text: '', sources: [], streaming: true, ai: null })
  const msg = chat.messages[chat.messages.length - 1] // 取 reactive 代理，保证增量渲染
  scrollBottom()

  try {
    await askStream(question, {
      sources: (d) => {
        msg.sources = d.items || []
        thinking.value = false
        scrollBottom()
      },
      delta: (d) => {
        msg.text += d.text || ''
        thinking.value = false
        scrollBottom()
      },
      done: (d) => {
        msg.streaming = false
        msg.ai = {
          mode: d.mode === 'rag_llm' || d.mode === 'tool_llm' ? 'llm' : (d.mode === 'guard' ? 'deterministic' : 'rule_fallback'),
          latency_ms: d.latency_ms,
          fallback_reason: d.mode === 'rag_fallback' ? '知识库检索兜底（模型未参与或调用失败）'
            : d.mode === 'tool_fallback' ? '工具结果直接成文'
              : null
        }
        scrollBottom()
      }
    })
  } catch (e) {
    // 错误边界：流式失败 → 回退非流式接口一次
    try {
      const d = await api.ask(question)
      msg.text = d.answer
      msg.sources = d.sources || []
      msg.ai = d.ai
      msg.streaming = false
    } catch (e2) {
      msg.streaming = false
      msg.text = msg.text || '网络异常：' + (e2.message || e.message)
      msg.ai = { mode: 'rule_fallback', fallback_reason: e2.message || e.message }
    }
  } finally {
    thinking.value = false
    busy.value = false
    scrollBottom()
  }
}

onMounted(scrollBottom)
</script>
