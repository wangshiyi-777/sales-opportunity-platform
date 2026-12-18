<template>
  <!--
    E-79：一键生成周会播报。
    把当前筛选后的风险拼成「本周风险三句话」：
      第一句是总体（几家高风险、一共压了多少欠款），
      第二句是拖得最久的三单，
      第三句是承诺兑现最差的渠道。
    年会在会上念，也可以直接复制发群里；没有欠款权限时整段不出现金额。
  -->
  <div class="brief">
    <div class="brief__head">
      <span class="brief__title">本周风险三句话</span>
      <el-button link type="primary" size="small" @click="copyBrief">复制播报</el-button>
    </div>
    <ol class="brief__list">
      <li v-for="(line, index) in lines" :key="index">{{ line }}</li>
    </ol>
  </div>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import type { ProjectRisk } from '@/api/channel/projectrisk'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ProjectRiskBrief' })

const props = defineProps<{
  rows: ProjectRisk[]
  /** 有欠款权限才把金额写进播报 */
  showAmount: boolean
}>()

const dayOf = (row: ProjectRisk) => Number(row.staleDays ?? 0)
const moneyOf = (row: ProjectRisk) => Number(row.owed ?? 0)
const wan = (value: number) => formatWan(value)

const highRisk = computed(() => props.rows.filter((row) => row.level === 'high'))
const totalOwed = computed(() => props.rows.reduce((acc, row) => acc + moneyOf(row), 0))

/** 拖得最久的三单：天数优先，同天数看金额 */
const stalled = computed(() =>
  props.rows
    .slice()
    .filter((row) => dayOf(row) >= 14)
    .sort((a, b) => dayOf(b) - dayOf(a) || moneyOf(b) - moneyOf(a))
    .slice(0, 3)
)

/** 承诺总不兑现的渠道：至少两条记录、兑现率最低的那家 */
const weakChannel = computed(() => {
  const map = new Map<string, { name: string; sum: number; count: number }>()
  for (const row of props.rows) {
    if (row.promiseFulfillRate == null) continue
    const name = row.channelName || '未指定渠道'
    const item = map.get(name) ?? { name, sum: 0, count: 0 }
    item.sum += Number(row.promiseFulfillRate)
    item.count += 1
    map.set(name, item)
  }
  const pool = [...map.values()].filter((item) => item.count >= 2)
  if (!pool.length) return null
  return pool.sort((a, b) => a.sum / a.count - b.sum / b.count)[0]
})

const lines = computed(() => {
  const result: string[] = []
  const total = props.rows.length
  if (!total) return ['本周没有需要上会的风险项目。']
  // 第一句：总体
  const highText = `高风险 ${highRisk.value.length} 家`
  result.push(
    props.showAmount
      ? `本周在跟的 ${total} 个项目里，${highText}，一共压着 ${wan(totalOwed.value)} 欠款。`
      : `本周在跟的 ${total} 个项目里，${highText}。`
  )
  // 第二句：拖得最久的三单
  if (stalled.value.length) {
    const names = stalled.value
      .map(
        (row) =>
          `${row.opportunityName}（停了 ${dayOf(row)} 天${props.showAmount && moneyOf(row) > 0 ? '，欠 ' + wan(moneyOf(row)) : ''}）`
      )
      .join('、')
    result.push(`最该催的三单：${names}。`)
  } else {
    result.push('没有停留超过两周的单子，节奏还算正常。')
  }
  // 第三句：承诺兑现最差的渠道
  result.push(
    weakChannel.value
      ? `${weakChannel.value.name} 说过的回款只做到了 ${((weakChannel.value.sum / weakChannel.value.count) * 100).toFixed(0)}%，下一轮盯死这一家。`
      : '各家渠道的承诺兑现都还说得过去，继续保持。'
  )
  return result
})

const copyBrief = async () => {
  const text = `本周风险播报\n${lines.value.map((line, index) => `${index + 1}. ${line}`).join('\n')}`
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制，可直接发群里')
  } catch {
    const area = document.createElement('textarea')
    area.value = text
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(area)
    ElMessage[ok ? 'success' : 'warning'](ok ? '已复制播报' : '浏览器不给复制权限，请手动画选复制')
  }
}
</script>

<style scoped lang="scss">
.brief {
  margin-bottom: 12px;
  padding: 10px 0 8px;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  border-radius: 0;
}

.brief__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.brief__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.brief__list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--el-text-color-regular);
}
</style>
