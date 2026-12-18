/**
 * 输入区：回车发送、一句话记账句式、语音输入、附件上传。
 * 附件上传后把读到的文字作为这一轮的输入，走和手打文字同一条链路。
 */
import type { Ref } from 'vue'
import request from '@/config/axios'
import { uploadChannelFile, serializeFileIds } from '../useChannelFiles'

export interface ComposerDeps {
  input: Ref<string>
  inputRef: Ref<any>
  send: (text?: string, attachment?: { name: string; chars: number }) => Promise<void>
}

export const useAgentComposerExtras = (deps: ComposerDeps) => {
  const { input, inputRef } = deps
  const composerFocus = ref(false)

  const focusInput = () => nextTick(() => inputRef.value?.focus())

  /** 回车发送；输入法正在组字（拼音选词按回车）时不发送 */
  const onEnter = (event: KeyboardEvent) => {
    if (event.isComposing || event.keyCode === 229) return
    event.preventDefault()
    deps.send()
  }

  const applyPhrase = (text: string) => {
    input.value = text
    focusInput()
  }

  // 语音输入（浏览器原生语音识别）
  const speechCtor =
    typeof window !== 'undefined'
      ? (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition
      : undefined
  const speechSupported = !!speechCtor
  const listening = ref(false)
  let recognition: any = null

  const toggleVoice = () => {
    if (!speechSupported) return
    if (listening.value) {
      recognition?.stop()
      return
    }
    recognition = new speechCtor()
    recognition.lang = 'zh-CN'
    recognition.interimResults = true
    recognition.continuous = false
    recognition.onresult = (event: any) => {
      let text = ''
      for (let i = 0; i < event.results.length; i++) {
        text += event.results[i][0].transcript
      }
      input.value = text
    }
    recognition.onend = () => {
      listening.value = false
    }
    recognition.onerror = () => {
      listening.value = false
    }
    listening.value = true
    recognition.start()
  }

  /** 四期：上传附件 → 先转成文字 → 作为这一轮的输入发进对话（与手打文字同一条链路） */
  const uploadAttachment = async (options: any) => {
    const file: File = options.file
    const message = useMessage()
    try {
      const item = await uploadChannelFile(file)
      if (!item) {
        message.warning('上传失败，请重试')
        return
      }
      message.info('正在读取「' + file.name + '」…')
      const result: any = await request.post({
        url: '/channel/inbox/extract',
        data: { fileIds: serializeFileIds([item.id]) }
      })
      const text: string = result?.text ?? ''
      if (result?.files?.[0]?.denied) {
        message.error('「' + file.name + '」不是当前账号上传的文件，无法读取')
        return
      }
      if (!text.trim()) {
        message.warning('「' + file.name + '」里没读到文字（可能是扫描件或图片），请直接说明内容')
        return
      }
      message.success('已读取「' + file.name + '」' + text.length + ' 字，正在分析')
      // 把附件文字和一句明确的指令一起发进对话；文件编号也带上，确认入账时能挂凭证
      await deps.send(
        '【附件：' +
          file.name +
          '（文件编号 ' +
          item.id +
          '）】\n' +
          text +
          '\n\n' +
          '以上是我上传的附件内容。请据此整理出要记录的事（金额、日期、项目、对手方等），' +
          '能识别归属商机的就关联，识别不了先不要乱猜，直接出确认卡让我核对。',
        { name: file.name, chars: text.length }
      )
    } catch {
      message.warning('上传失败，请重试')
    }
  }

  return {
    composerFocus,
    focusInput,
    onEnter,
    applyPhrase,
    speechSupported,
    listening,
    toggleVoice,
    uploadAttachment
  }
}
