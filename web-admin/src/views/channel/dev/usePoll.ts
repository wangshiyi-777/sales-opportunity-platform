/**
 * 统一的轮询封装：组件卸载 / 抽屉关闭 / 切换对象时自动停止，避免「关掉抽屉轮询还在跑」。
 */
import { onUnmounted, ref, type Ref } from 'vue'

export interface PollOptions {
  /** 轮询间隔（毫秒），默认 3000 */
  interval?: number
  /** 超过这个时间自动停止（毫秒），默认 10 分钟 */
  timeout?: number
  /** 每次执行；返回 false 表示结束轮询 */
  run: () => Promise<boolean | void>
}

export function usePoll() {
  const timer: Ref<ReturnType<typeof setTimeout> | undefined> = ref()
  const polling = ref(false)
  const startedAt = ref(0)
  let stopped = false

  const stop = () => {
    stopped = true
    if (timer.value) {
      clearTimeout(timer.value)
      timer.value = undefined
    }
    polling.value = false
  }

  const tick = async (options: PollOptions) => {
    if (stopped) return
    let keep = false
    try {
      const result = await options.run()
      keep = result !== false
    } catch {
      keep = false
    }
    const interval = options.interval ?? 3000
    const timeout = options.timeout ?? 10 * 60 * 1000
    if (stopped || !keep || Date.now() - startedAt.value > timeout) {
      polling.value = false
      return
    }
    timer.value = setTimeout(() => tick(options), interval)
  }

  const start = async (options: PollOptions) => {
    stop()
    stopped = false
    polling.value = true
    startedAt.value = Date.now()
    await tick(options)
  }

  onUnmounted(stop)
  return { start, stop, polling }
}
