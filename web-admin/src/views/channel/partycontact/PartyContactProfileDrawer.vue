<template>
  <el-drawer v-model="visible" :title="'对接人档案 · ' + (profile?.name || '')" size="620px">
    <div v-loading="loading">
      <template v-if="profile">
        <div class="pf-head">
          <div class="pf-head__main">
            <b class="pf-head__name">{{ profile.name }}</b>
            <el-tag v-if="profile.isPrimary" size="small" type="success">主要联系人</el-tag>
            <span class="pf-head__party">{{ profile.partyName || '未指定渠道' }}</span>
          </div>
          <div class="pf-head__meta">
            <span v-if="profile.position">职务 {{ profile.position }}</span>
            <span v-if="profile.phone">电话 {{ profile.phone }}</span>
            <span v-if="profile.email">邮箱 {{ profile.email }}</span>
          </div>
          <div v-if="profile.remark" class="pf-head__remark">{{ profile.remark }}</div>
        </div>

        <div class="pf-stats">
          <div class="pf-stat">
            <span>价格凭证</span><b>{{ profile.evidenceCount }}</b>
          </div>
          <div class="pf-stat">
            <span>还款承诺</span><b>{{ profile.promiseCount }}</b>
          </div>
          <div class="pf-stat">
            <span>待兑现承诺</span
            ><b class="is-warn">{{ formatMoneyExact(profile.openPromiseAmount) }}</b>
          </div>
          <div class="pf-stat">
            <span>催款记录</span><b>{{ profile.logCount }}</b>
          </div>
        </div>

        <div class="pf-section">价格凭证</div>
        <el-empty
          v-if="!profile.evidences.length"
          description="没有关联的价格凭证"
          :image-size="50"
        />
        <div v-for="item in profile.evidences" :key="'e' + item.id" class="pf-row">
          <div class="pf-row__main">
            <el-tag size="small" type="info">{{
              PRICE_TYPE[item.priceType] || item.priceType
            }}</el-tag>
            <b>{{ formatMoneyExact(item.amount) }}</b>
            <span class="pf-row__muted">{{ item.occurredDate }}</span>
            <el-tag size="small" effect="plain">{{
              EVIDENCE_TYPE[item.evidenceType] || item.evidenceType
            }}</el-tag>
          </div>
          <div class="pf-row__sub">{{ item.opportunityName }}</div>
          <div v-if="item.content" class="pf-row__content">{{ item.content }}</div>
        </div>

        <div class="pf-section">还款承诺</div>
        <el-empty
          v-if="!profile.promises.length"
          description="没有关联的还款承诺"
          :image-size="50"
        />
        <div v-for="item in profile.promises" :key="'p' + item.id" class="pf-row">
          <div class="pf-row__main">
            <b>{{ formatMoneyExact(item.amount, '未定额') }}</b>
            <span class="pf-row__muted">到期 {{ item.promisedDate }}</span>
            <el-tag size="small" :type="PROMISE_STATUS[item.status]?.type">
              {{ PROMISE_STATUS[item.status]?.label || item.status }}
            </el-tag>
            <el-tag v-if="item.written" size="small" type="success" effect="plain">书面</el-tag>
          </div>
          <div class="pf-row__sub">
            兑现 {{ formatMoneyExact(item.fulfilledAmount) }}
            <template v-if="item.source"> · {{ item.source }}</template>
          </div>
        </div>

        <div class="pf-section">催款记录</div>
        <el-empty v-if="!profile.logs.length" description="没有关联的催款记录" :image-size="50" />
        <div v-for="item in profile.logs" :key="'l' + item.id" class="pf-row">
          <div class="pf-row__main">
            <b>{{ item.logDate }}</b>
            <el-tag size="small">{{ collectionLogWayLabel(item.way) }}</el-tag>
            <el-tag size="small" type="warning">{{ collectionLogResultLabel(item.result) }}</el-tag>
          </div>
          <div v-if="item.content" class="pf-row__content">{{ item.content }}</div>
          <div v-if="item.nextAction" class="pf-row__next"
            >下一步：{{ item.nextAction }} {{ item.nextDate || '' }}</div
          >
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { PartyContactApi, PartyContactProfile } from '@/api/channel/partycontact'
import { collectionLogResultLabel, collectionLogWayLabel } from '@/api/channel/debt'
import { formatMoneyExact } from '../components/useChannelFormat'

/** 对接人档案：联系人与价格凭证、承诺、催款记录 */
defineOptions({ name: 'PartyContactProfileDrawer' })

const visible = ref(false)
const loading = ref(false)
const profile = ref<PartyContactProfile>()

const PRICE_TYPE: Record<string, string> = { cost: '成本价', agreed: '约定价', contract: '合同价' }
const EVIDENCE_TYPE: Record<string, string> = {
  document: '文件',
  email: '邮件',
  chat: '聊天',
  minutes: '会议纪要',
  verbal: '口头'
}
const PROMISE_STATUS: Record<
  string,
  { label: string; type: 'info' | 'warning' | 'success' | 'danger' }
> = {
  open: { label: '待兑现', type: 'warning' },
  partial: { label: '部分兑现', type: 'warning' },
  fulfilled: { label: '已兑现', type: 'success' },
  broken: { label: '未兑现', type: 'danger' },
  cancelled: { label: '取消', type: 'info' }
}

const open = async (id: number) => {
  visible.value = true
  loading.value = true
  try {
    profile.value = await PartyContactApi.getPartyContactProfile(id)
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.pf-head {
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.pf-head__main {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pf-head__name {
  font-size: 16px;
}

.pf-head__party {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pf-head__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pf-head__remark {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.pf-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-top: 12px;
}

.pf-stat {
  padding: 8px 10px;
  border-radius: 8px;
  border: 1px solid var(--el-border-color-lighter);
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pf-stat b {
  display: block;
  margin-top: 2px;
  font-size: 18px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.pf-stat b.is-warn {
  color: var(--el-color-danger);
}

.pf-section {
  margin: 16px 0 6px;
  font-size: 14px;
  font-weight: 600;
}

.pf-row {
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.pf-row__main {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.pf-row__main b {
  font-variant-numeric: tabular-nums;
}

.pf-row__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pf-row__sub,
.pf-row__content,
.pf-row__next {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.pf-row__next {
  color: var(--el-color-primary);
}
</style>
