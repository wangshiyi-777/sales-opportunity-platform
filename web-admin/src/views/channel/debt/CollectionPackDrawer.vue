<template>
  <el-drawer
    v-model="visible"
    :title="'催款材料包 · ' + (pack?.channelName || '全部渠道')"
    size="760px"
  >
    <div v-loading="loading">
      <template v-if="pack">
        <div class="pack-sum">
          <div class="pack-sum__main">
            <div class="pack-sum__label">还欠我们</div>
            <div class="pack-sum__value">{{ formatWan(pack.outstandingAmount) }}</div>
            <div class="pack-sum__hint"
              >欠款 {{ formatWan(pack.owedAmount) }} − 已还
              {{ formatWan(pack.repaidAmount) }} · 截至 {{ pack.asOfDate }}</div
            >
          </div>
          <div class="pack-sum__cell">
            <div class="pack-sum__label">开发成本差额</div>
            <b>{{ formatWan(pack.costGapAmount) }}</b>
          </div>
          <div class="pack-sum__cell">
            <div class="pack-sum__label">实际收款差额</div>
            <b>{{ formatWan(pack.collectionGapAmount) }}</b>
          </div>
        </div>

        <div class="pack-section">谈话要点</div>
        <ul class="pack-points">
          <li v-for="(point, index) in pack.talkingPoints" :key="index">{{ point }}</li>
        </ul>

        <div class="pack-section">账龄</div>
        <div v-if="!pack.aging.length" class="pack-empty">没有欠款账龄数据</div>
        <div v-else-if="agingAllUnknown" class="pack-empty pack-empty--warn">
          <span>{{ unknownProjectCount }} 个项目缺欠款起算日，账龄算不了</span>
          <el-popover
            v-if="unknownProjects.length > 1"
            placement="bottom-start"
            trigger="click"
            :width="240"
          >
            <template #reference>
              <el-button link type="primary" size="small">
                去补（{{ unknownProjectCount }} 个）
              </el-button>
            </template>
            <div class="pack-goto-list">
              <el-button
                v-for="item in unknownProjects"
                :key="item.opportunityId"
                link
                type="primary"
                size="small"
                class="pack-goto-item"
                @click="gotoProject(item.opportunityId)"
              >
                {{ item.opportunityName }}
              </el-button>
            </div>
          </el-popover>
          <el-button
            v-else
            link
            type="primary"
            size="small"
            @click="gotoProject(unknownProjects[0].opportunityId)"
          >
            去补
          </el-button>
        </div>
        <template v-else>
          <div v-for="bucket in pack.aging" :key="bucket.bucket" class="pack-bucket">
            <div class="pack-bucket__head">
              <b>{{ bucket.label }}</b>
              <span>{{ bucket.projectCount }} 个项目 · {{ formatWan(bucket.amount) }}</span>
            </div>
            <div
              v-for="project in bucket.projects"
              :key="project.opportunityId"
              class="pack-bucket__row"
            >
              <span>{{ project.opportunityName }}</span>
              <span>{{ formatWan(positiveGap(project)) }}</span>
            </div>
          </div>
        </template>

        <div class="pack-section">近期催款记录</div>
        <div v-if="!pack.logs.length" class="pack-empty">还没有催款记录</div>
        <div v-for="log in pack.logs" :key="log.id" class="pack-log">
          <div class="pack-log__head">
            <b>{{ log.logDate }}</b>
            <el-tag size="small">{{ collectionLogWayLabel(log.way) }}</el-tag>
            <el-tag size="small" type="warning">{{ collectionLogResultLabel(log.result) }}</el-tag>
          </div>
          <div v-if="log.content" class="pack-log__text">{{ log.content }}</div>
          <div v-if="log.nextAction" class="pack-log__next"
            >下一步：{{ log.nextAction }} {{ log.nextDate || '' }}</div
          >
        </div>

        <div class="pack-section">
          <span>文字版（可直接发微信）</span>
          <el-button link type="primary" size="small" @click="copyText">复制文字版</el-button>
        </div>
        <pre class="pack-text">{{ pack.textVersion }}</pre>
      </template>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import {
  CollectionPack,
  DebtApi,
  DebtProject,
  collectionLogResultLabel,
  collectionLogWayLabel
} from '@/api/channel/debt'
import { formatWan } from '../components/useChannelFormat'

/** 催款材料包：对账单、账龄、催款记录、谈话要点聚合 */
defineOptions({ name: 'ChannelCollectionPackDrawer' })

const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const pack = ref<CollectionPack>()

/** 账龄全部落在「未知」时（都缺欠款起算日），给一条提示而不是一排「未知」 */
const agingAllUnknown = computed(
  () => !!pack.value?.aging.length && pack.value.aging.every((bucket) => bucket.bucket === 'unknown')
)
const unknownProjectCount = computed(
  () =>
    pack.value?.aging
      .filter((bucket) => bucket.bucket === 'unknown')
      .reduce((sum, bucket) => sum + (bucket.projectCount ?? 0), 0) ?? 0
)
/** 缺欠款起算日的项目（账龄落在 unknown 的那些），供逐个跳去补 */
const unknownProjects = computed(() =>
  (pack.value?.aging ?? [])
    .filter((bucket) => bucket.bucket === 'unknown')
    .flatMap((bucket) => bucket.projects ?? [])
)

/** 跳到项目详情补欠款起算日；先关抽屉，避免回来还压在详情上 */
const router = useRouter()
const gotoProject = (opportunityId: number) => {
  visible.value = false
  router.push({ path: '/channel/project/detail', query: { id: opportunityId } })
}

const positiveGap = (project: DebtProject) => {
  const cost = Number(project.costGap ?? 0) > 0 ? Number(project.costGap) : 0
  const collection = Number(project.collectionGap ?? 0) > 0 ? Number(project.collectionGap) : 0
  return cost + collection
}

const open = async (channelPartyId?: number) => {
  visible.value = true
  loading.value = true
  try {
    pack.value = await DebtApi.collectionPack(channelPartyId)
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const copyText = async () => {
  if (!pack.value) return
  try {
    await navigator.clipboard.writeText(pack.value.textVersion)
    message.success('已复制文字版')
  } catch {
    message.warning('复制失败，请手动选择文字复制')
  }
}
</script>

<style scoped>
.pack-sum {
  display: grid;
  grid-template-columns: 1.4fr 1fr 1fr;
  gap: 12px;
  margin-bottom: 12px;
}

.pack-sum__main,
.pack-sum__cell {
  padding: 12px 14px;
  border-radius: 8px;
  border: 1px solid var(--el-border-color-lighter);
}

.pack-sum__main {
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-7);
}

.pack-sum__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pack-sum__value {
  margin-top: 2px;
  font-size: 26px;
  font-weight: 700;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.pack-sum__cell b {
  font-size: 18px;
  font-variant-numeric: tabular-nums;
}

.pack-sum__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pack-section {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 16px 0 6px;
  font-size: 14px;
  font-weight: 600;
}

.pack-points {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.8;
}

.pack-bucket {
  margin-bottom: 8px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.pack-bucket__head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}

.pack-bucket__head span {
  color: var(--el-text-color-secondary);
}

.pack-bucket__row {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--el-text-color-regular);
  font-variant-numeric: tabular-nums;
}

.pack-log {
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.pack-log__head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.pack-log__text,
.pack-log__next {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.pack-log__next {
  color: var(--el-color-primary);
}

.pack-empty {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pack-empty--warn {
  color: var(--el-color-warning-dark-2);
}

.pack-goto-list {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  max-height: 260px;
  overflow-y: auto;
}

.pack-goto-item {
  justify-content: flex-start;
  margin-left: 0;
}

.pack-text {
  padding: 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
