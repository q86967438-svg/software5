<template>
  <div>
    <div class="page-head">
      <div>
        <h2>医患沟通</h2>
        <p>仅支持医生与负责老人、医生与该老人绑定家属之间沟通；可发送文字、图片与语音消息</p>
      </div>
      <el-button @click="refreshAll">刷新消息</el-button>
    </div>

    <div class="chat-layout card">
      <aside class="contact-pane">
        <div class="pane-title">联系人（{{ contacts.length }}）</div>
        <div v-loading="contactsLoading" class="contact-list">
          <div
            v-for="contact in contacts"
            :key="contact.userId"
            class="contact-item"
            :class="{ active: contact.userId === activePeerId }"
            @click="selectContact(contact)"
          >
            <div class="avatar">{{ (contact.name || '?').slice(0, 1) }}</div>
            <div class="contact-info">
              <div class="contact-top">
                <span class="contact-name">{{ contact.name }}</span>
                <span class="tag" :class="contact.role === 'DOCTOR' ? 'ok' : 'info'">{{ roleLabel(contact.role) }}</span>
              </div>
              <div class="contact-preview">{{ contact.lastMessagePreview || '暂无消息，点击开始沟通' }}</div>
            </div>
            <span v-if="contact.unreadCount > 0" class="unread-badge">{{ contact.unreadCount }}</span>
          </div>
          <div v-if="!contactsLoading && !contacts.length" class="empty">
            暂无可用联系人，请联系管理员维护医患 / 家属关系
          </div>
        </div>
      </aside>

      <section class="chat-pane">
        <template v-if="activeContact">
          <div class="chat-head">
            <div>
              <strong>{{ activeContact.name }}</strong>
              <span class="tag" style="margin-left: 8px">{{ roleLabel(activeContact.role) }}</span>
            </div>
            <span class="muted">历史消息按时间顺序展示，进入会话自动回写已读</span>
          </div>

          <div ref="messageBox" class="message-box" v-loading="messagesLoading">
            <div
              v-for="msg in messages"
              :key="msg.id"
              class="message-row"
              :class="{ mine: msg.senderId === session.user?.id }"
            >
              <div class="bubble" :class="msg.msgType.toLowerCase()">
                <template v-if="msg.msgType === 'TEXT'">
                  <div class="text-content">{{ msg.content }}</div>
                </template>
                <template v-else-if="msg.msgType === 'IMAGE'">
                  <el-image
                    v-if="mediaUrls[msg.fileId]"
                    :src="mediaUrls[msg.fileId]"
                    :preview-src-list="[mediaUrls[msg.fileId]]"
                    fit="cover"
                    class="chat-image"
                    preview-teleported
                  />
                  <span v-else class="muted">图片加载中…</span>
                </template>
                <template v-else-if="msg.msgType === 'VOICE'">
                  <div class="voice-wrap">
                    <audio v-if="mediaUrls[msg.fileId]" :src="mediaUrls[msg.fileId]" controls />
                    <span v-else class="muted">语音加载中…</span>
                    <span class="voice-duration">{{ msg.duration || 0 }}″</span>
                  </div>
                </template>
                <div class="message-meta">
                  <span>{{ fmtTime(msg.createdAt) }}</span>
                  <span v-if="msg.senderId === session.user?.id">
                    {{ msg.readStatus === 1 ? '已读' : '未读' }}
                  </span>
                </div>
              </div>
            </div>
            <div v-if="!messagesLoading && !messages.length" class="empty">还没有消息，打个招呼吧</div>
          </div>

          <div class="composer">
            <div class="composer-tools">
              <input
                ref="imageInput"
                type="file"
                accept="image/png,image/jpeg,image/gif,image/webp"
                style="display: none"
                @change="onImageSelected"
              />
              <el-button size="small" :loading="uploading" @click="imageInput?.click()">发送图片</el-button>
              <el-button
                size="small"
                :type="recording ? 'danger' : 'primary'"
                plain
                @click="toggleRecord"
              >
                {{ recording ? `停止录音（${recordSeconds}s）` : '录制语音' }}
              </el-button>
              <span class="muted">图片支持 png/jpg/jpeg/gif/webp，语音支持 amr/mp3/wav/m4a/webm/ogg，单个 ≤20MB</span>
            </div>
            <div class="composer-input">
              <el-input
                v-model="draft"
                type="textarea"
                :rows="3"
                maxlength="2000"
                resize="none"
                placeholder="输入消息内容，Enter 发送，Shift+Enter 换行"
                @keydown.enter.exact.prevent="sendText"
              />
              <el-button type="primary" :loading="sending" :disabled="!draft.trim()" @click="sendText">
                发送
              </el-button>
            </div>
          </div>
        </template>
        <div v-else class="empty chat-placeholder">请从左侧选择联系人开始沟通</div>
      </section>
    </div>
  </div>
</template>

<script setup>
import {
  computed, nextTick, onBeforeUnmount, onMounted, reactive, ref,
} from 'vue'
import { ElMessage } from 'element-plus'
import { request, requestBlob, uploadFile } from '../../api/request'
import { session } from '../../store'
import { fmtTime, roleLabel } from '../../utils/format'

const contacts = ref([])
const contactsLoading = ref(false)
const activePeerId = ref(null)
const messages = ref([])
const messagesLoading = ref(false)
const messageBox = ref(null)
const draft = ref('')
const sending = ref(false)
const uploading = ref(false)
const imageInput = ref(null)
const mediaUrls = reactive({})
let pollTimer = null
let mediaRecorder = null
let recordedChunks = []
let recordStartAt = 0
let recordingTimer = null
const recording = ref(false)
const recordSeconds = ref(0)

const activeContact = computed(() => contacts.value.find((item) => item.userId === activePeerId.value) || null)

async function loadContacts(silent = false) {
  if (!silent) contactsLoading.value = true
  try {
    contacts.value = await request('/message/contacts')
  } catch (err) {
    if (!silent) ElMessage.error(err.message || '加载联系人失败')
  } finally {
    if (!silent) contactsLoading.value = false
  }
}

async function fetchMessages(peerId) {
  const all = []
  let page = 1
  const size = 100
  while (page <= 50) {
    const data = await request(`/message/conversations/${peerId}/messages?page=${page}&size=${size}`)
    const items = data.items || data.records || []
    all.push(...items)
    if (all.length >= (data.total || 0) || !items.length) break
    page += 1
  }
  return all
}

async function ensureMedia(msg) {
  if (!['IMAGE', 'VOICE'].includes(msg.msgType) || !msg.fileId) return
  if (mediaUrls[msg.fileId]) return
  try {
    const blob = await requestBlob(`/message/files/${msg.fileId}`)
    mediaUrls[msg.fileId] = URL.createObjectURL(blob)
  } catch {
    // 附件可能因关系解除不可访问，保留占位
  }
}

async function loadMessages(peerId, { scrollBottom = false, silent = false } = {}) {
  if (!silent) messagesLoading.value = true
  try {
    const list = await fetchMessages(peerId)
    if (peerId !== activePeerId.value) return
    messages.value = list
    list.forEach((msg) => ensureMedia(msg))
    if (scrollBottom || !silent) await scrollToBottom()
  } catch (err) {
    if (!silent) ElMessage.error(err.message || '加载消息失败')
  } finally {
    if (!silent) messagesLoading.value = false
  }
}

async function scrollToBottom() {
  await nextTick()
  if (messageBox.value) {
    messageBox.value.scrollTop = messageBox.value.scrollHeight
  }
}

async function markRead(peerId) {
  try {
    await request(`/message/conversations/${peerId}/read`, { method: 'POST' })
    const contact = contacts.value.find((item) => item.userId === peerId)
    if (contact) contact.unreadCount = 0
    window.dispatchEvent(new CustomEvent('chat-unread-refresh'))
  } catch {
    // 忽略已读回写失败
  }
}

async function selectContact(contact) {
  if (recordingContextStop()) return
  activePeerId.value = contact.userId
  draft.value = ''
  messages.value = []
  await loadMessages(contact.userId, { scrollBottom: true })
  await markRead(contact.userId)
}

async function sendPayload(body) {
  const peerId = activePeerId.value
  const msg = await request(`/message/conversations/${peerId}/messages`, { method: 'POST', body })
  messages.value.push(msg)
  if (['IMAGE', 'VOICE'].includes(msg.msgType)) ensureMedia(msg)
  await scrollToBottom()
  await loadContacts(true)
}

async function sendText() {
  const content = draft.value.trim()
  if (!content || sending.value) return
  sending.value = true
  try {
    await sendPayload({ msgType: 'TEXT', content })
    draft.value = ''
  } catch (err) {
    ElMessage.error(err.message || '发送失败')
  } finally {
    sending.value = false
  }
}

async function onImageSelected(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  if (file.size > 20 * 1024 * 1024) {
    ElMessage.warning('图片大小不能超过 20MB')
    return
  }
  uploading.value = true
  try {
    const uploaded = await uploadFile('/message/files', file)
    await sendPayload({
      msgType: 'IMAGE',
      content: uploaded.originalName,
      fileId: uploaded.fileId,
      fileUrl: uploaded.url,
    })
  } catch (err) {
    ElMessage.error(err.message || '图片发送失败')
  } finally {
    uploading.value = false
  }
}

function recordingContextStop() {
  if (recording.value) {
    ElMessage.warning('正在录音，请先结束录音')
    return true
  }
  return false
}

async function toggleRecord() {
  if (recording.value) {
    if (mediaRecorder && mediaRecorder.state !== 'inactive') {
      mediaRecorder.stop()
    }
    return
  }
  if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
    ElMessage.warning('当前浏览器不支持录音，请使用文字或图片沟通')
    return
  }
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    recordedChunks = []
    const preferredTypes = ['audio/webm;codecs=opus', 'audio/webm', 'audio/ogg;codecs=opus']
    const mimeType = preferredTypes.find((type) => MediaRecorder.isTypeSupported(type)) || ''
    mediaRecorder = mimeType ? new MediaRecorder(stream, { mimeType }) : new MediaRecorder(stream)
    mediaRecorder.ondataavailable = (event) => {
      if (event.data && event.data.size > 0) recordedChunks.push(event.data)
    }
    mediaRecorder.onstop = async () => {
      clearInterval(recordingTimer)
      recording.value = false
      const elapsed = Math.max(1, Math.round((Date.now() - recordStartAt) / 1000))
      stream.getTracks().forEach((track) => track.stop())
      if (elapsed > 300) {
        ElMessage.warning('语音时长不能超过 300 秒，请重新录制')
        return
      }
      const actualType = mediaRecorder?.mimeType || 'audio/webm'
      const ext = actualType.includes('ogg') ? 'ogg' : actualType.includes('mp4') ? 'm4a' : 'webm'
      const blob = new Blob(recordedChunks, { type: actualType })
      if (!blob.size) {
        ElMessage.warning('未录制到有效语音')
        return
      }
      const file = new File([blob], `voice-${Date.now()}.${ext}`, { type: actualType })
      uploading.value = true
      try {
        const uploaded = await uploadFile('/message/files', file)
        await sendPayload({
          msgType: 'VOICE',
          content: uploaded.originalName,
          fileId: uploaded.fileId,
          fileUrl: uploaded.url,
          duration: elapsed,
        })
        ElMessage.success('语音已发送')
      } catch (err) {
        ElMessage.error(err.message || '语音发送失败')
      } finally {
        uploading.value = false
      }
    }
    recording.value = true
    recordStartAt = Date.now()
    recordSeconds.value = 0
    recordingTimer = setInterval(() => {
      recordSeconds.value = Math.floor((Date.now() - recordStartAt) / 1000)
      if (recordSeconds.value >= 300) {
        if (mediaRecorder && mediaRecorder.state !== 'inactive') mediaRecorder.stop()
      }
    }, 500)
    mediaRecorder.start()
  } catch (err) {
    ElMessage.error('无法访问麦克风，请检查浏览器录音权限')
  }
}

async function refreshAll() {
  await loadContacts()
  if (activePeerId.value) {
    await loadMessages(activePeerId.value, { silent: true })
    await markRead(activePeerId.value)
  }
}

onMounted(async () => {
  await loadContacts()
  pollTimer = setInterval(async () => {
    if (document.visibilityState !== 'visible' || recording.value) return
    try {
      await loadContacts(true)
      if (activePeerId.value) {
        await loadMessages(activePeerId.value, { silent: true })
        await markRead(activePeerId.value)
      }
    } catch {
      // 轮询失败静默处理
    }
  }, 6000)
})

onBeforeUnmount(() => {
  clearInterval(pollTimer)
  clearInterval(recordingTimer)
  if (mediaRecorder && mediaRecorder.state !== 'inactive') {
    try { mediaRecorder.stop() } catch { /* ignore */ }
  }
  Object.values(mediaUrls).forEach((url) => URL.revokeObjectURL(url))
})
</script>

<style scoped>
.chat-layout {
  display: grid;
  grid-template-columns: 290px 1fr;
  height: calc(100vh - 210px);
  min-height: 540px;
  padding: 0;
  overflow: hidden;
}
.contact-pane {
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.pane-title {
  padding: 14px 16px;
  font-weight: 600;
  border-bottom: 1px solid var(--line);
  color: var(--ink);
}
.contact-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}
.contact-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: 12px;
  cursor: pointer;
  position: relative;
}
.contact-item:hover {
  background: #f1f7f6;
}
.contact-item.active {
  background: #e3f1ef;
}
.avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: var(--primary);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  flex-shrink: 0;
}
.contact-info {
  min-width: 0;
  flex: 1;
}
.contact-top {
  display: flex;
  align-items: center;
  gap: 6px;
}
.contact-name {
  font-weight: 600;
  color: var(--ink);
}
.contact-preview {
  color: var(--muted);
  font-size: 12px;
  margin-top: 3px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.unread-badge {
  background: #d97a1f;
  color: #fff;
  border-radius: 10px;
  min-width: 20px;
  height: 20px;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0 6px;
}
.chat-pane {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}
.chat-head {
  padding: 14px 18px;
  border-bottom: 1px solid var(--line);
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.message-box {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  background: #f7fbfa;
}
.message-row {
  display: flex;
  margin-bottom: 14px;
}
.message-row.mine {
  justify-content: flex-end;
}
.bubble {
  max-width: 72%;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 10px 12px;
  box-shadow: 0 2px 8px rgba(17, 60, 58, 0.04);
}
.message-row.mine .bubble {
  background: #dff0ed;
  border-color: #c4e3de;
}
.text-content {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.6;
  font-size: 15px;
  color: #233b39;
}
.chat-image {
  max-width: 240px;
  max-height: 240px;
  border-radius: 8px;
  display: block;
}
.voice-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.voice-wrap audio {
  max-width: 220px;
  height: 36px;
}
.voice-duration {
  color: var(--muted);
  font-size: 13px;
}
.message-meta {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  margin-top: 6px;
  font-size: 11px;
  color: var(--muted);
}
.composer {
  border-top: 1px solid var(--line);
  padding: 12px 16px;
  background: #fff;
}
.composer-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}
.composer-input {
  display: flex;
  gap: 10px;
  align-items: flex-end;
}
.composer-input .el-textarea {
  flex: 1;
}
.chat-placeholder {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
}
@media (max-width: 900px) {
  .chat-layout {
    grid-template-columns: 1fr;
    height: auto;
  }
  .contact-pane {
    max-height: 220px;
    border-right: none;
    border-bottom: 1px solid var(--line);
  }
  .message-box {
    min-height: 320px;
  }
}
</style>