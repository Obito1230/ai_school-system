import { reactive } from 'vue'

/** 会话级 AI 消息（跨页面切换保留，刷新页面清空）。 */
export const aiChat = reactive({
  messages: []
})

export function resetChat() {
  aiChat.messages.splice(0, aiChat.messages.length)
}
