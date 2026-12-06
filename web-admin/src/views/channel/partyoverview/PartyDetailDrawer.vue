<template>
  <el-drawer v-model="visible" :title="current?.name || '主体'" size="680px">
    <div v-loading="loading">
      <!-- 钱 -->
      <el-descriptions :column="2" border class="mb-8px">
        <el-descriptions-item label="合同额">{{
          formatWan(current?.contractAmount)
        }}</el-descriptions-item>
        <el-descriptions-item label="已收">{{ formatWan(current?.received) }}</el-descriptions-item>
        <el-descriptions-item label="还欠">
          <span :class="Number(current?.owed) > 0 ? 'pv-danger' : ''">{{
            formatWan(current?.owed)
          }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="承诺兑现率">
          <span
            v-if="current?.promiseFulfillRate === null || current?.promiseFulfillRate === undefined"
            >—</span
          >
          <span v-else>{{ (Number(current?.promiseFulfillRate) * 100).toFixed(0) }}%</span>
          <!-- 一个比率不带样本量最容易骗人：2 笔全兑现和 20 笔兑现 16 笔不是一回事 -->
          <span
            v-if="Number(current?.promiseSampleCount ?? 0) > 0"
            class="pv-sample"
            :title="`按 ${current?.promiseSampleCount} 笔已到期或已结案的承诺算；样本少的渠道别看百分比`"
            >（{{ current?.promiseSampleCount }} 笔）</span
          >
        </el-descriptions-item>
      </el-descriptions>
      <el-button link type="primary" class="mb-12px" @click="goDebt">去欠款页看明细 →</el-button>

      <!-- 联系人 -->
      <div class="pv-section-head">
        <span>联系人（{{ contacts.length }}）</span>
        <!-- 没有联系人 = 打不通电话，催款时最先卡住，点一句 -->
        <span v-if="!contacts.length" class="pv-no-contact">还没有联系人，催款前先加一个</span>
        <el-button
          link
          type="primary"
          @click="contactFormRef?.open('create', undefined, current?.partyId)"
        >
          新增联系人
        </el-button>
      </div>
      <el-table :data="contacts" size="small">
        <el-table-column label="姓名" prop="name" min-width="100" />
        <el-table-column label="职位" prop="position" width="120" />
        <el-table-column label="电话" prop="phone" min-width="140" />
        <el-table-column label="主要" align="center" width="70">
          <template #default="{ row }">
            <el-tag v-if="row.isPrimary" size="small" type="success">主要</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="contactFormRef?.open('update', row.id)"
              >编辑</el-button
            >
            <el-button link type="danger" @click="removeContact(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 项目 -->
      <div class="pv-section-head"
        ><span>项目（{{ projects.length }}）</span></div
      >
      <el-table :data="projects" size="small" @row-click="openOpportunity">
        <el-table-column label="商机" prop="name" min-width="180" />
        <el-table-column label="阶段" align="center" width="100">
          <template #default="{ row }">
            <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="row.stage" />
          </template>
        </el-table-column>
        <el-table-column label="合同额" align="right" width="120">
          <template #default="{ row }">{{ formatWan(row.contractAmount) }}</template>
        </el-table-column>
        <el-table-column label="还欠" align="right" width="110">
          <template #default="{ row }">
            <span :class="Number(row.owed) > 0 ? 'pv-danger' : ''">{{ formatWan(row.owed) }}</span>
          </template>
        </el-table-column>
      </el-table>

      <!-- Excel 别名 -->
      <div class="pv-section-head"
        ><span>Excel 别名（{{ aliases.length }}）</span></div
      >
      <el-table :data="aliases" size="small">
        <el-table-column label="表里的写法" prop="alias" min-width="160" />
        <el-table-column label="归到" prop="canonicalName" min-width="160" />
        <el-table-column label="操作" align="center" width="100">
          <template #default="{ row }">
            <el-button link type="danger" @click="removeAlias(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pv-muted"
        >删除后，下次导入用这个写法的行会被当成新的客户/新项目，可能重复建商机；请确认这些项目已用规范名称导过。</div
      >
    </div>
  </el-drawer>

  <PartyContactForm ref="contactFormRef" @success="load" />
</template>

<script setup lang="ts">
import {
  PartyOverviewApi,
  type PartyAlias,
  type PartyOpportunity,
  type PartyOverview
} from '@/api/channel/partyoverview'
import { PartyContactApi, type PartyContact } from '@/api/channel/partycontact'
import { OpportunityApi } from '@/api/channel/opportunity'
import { DICT_TYPE } from '@/utils/dict'
import { formatWan } from '../components/useChannelFormat'
import PartyContactForm from '../partycontact/PartyContactForm.vue'

defineOptions({ name: 'PartyDetailDrawer' })

const emit = defineEmits(['changed', 'opportunity'])
const router = useRouter()
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const current = ref<PartyOverview>()
const aliases = ref<PartyAlias[]>([])
const projects = ref<PartyOpportunity[]>([])
const contacts = ref<PartyContact[]>([])
const contactFormRef = ref()

const load = async () => {
  const partyId = current.value?.partyId
  if (!partyId) return
  loading.value = true
  try {
    const [aliasList, opportunityList, contactPage] = await Promise.all([
      PartyOverviewApi.aliasList(partyId),
      PartyOverviewApi.opportunities(partyId),
      PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 100, partyId })
    ])
    aliases.value = aliasList ?? []
    projects.value = opportunityList ?? []
    contacts.value = contactPage.list ?? []
  } finally {
    loading.value = false
  }
}

const open = async (row: PartyOverview) => {
  current.value = row
  visible.value = true
  await load()
}

const goDebt = () => {
  router.push({ name: 'ChannelMoney', query: { tab: 'debt', channel: String(current.value?.partyId) } })
}

const openOpportunity = async (row: PartyOpportunity) => {
  const opportunity = await OpportunityApi.getOpportunity(row.opportunityId)
  visible.value = false
  emit('opportunity', opportunity)
}

const removeContact = async (row: PartyContact) => {
  await message.dangerConfirm('删除后不可恢复；已被引用的联系人不能删除。', {
    title: `删除联系人「${row.name}」？`,
    action: '删除'
  })
  await PartyContactApi.deletePartyContact(row.id as number)
  await load()
  emit('changed')
}

const removeAlias = async (row: PartyAlias) => {
  await message.dangerConfirm(
    `删除后，下次导入用「${row.alias}」这个写法的行会被当成新的客户/新项目，可能重复建商机` +
      (row.canonicalName ? `（原本会归到「${row.canonicalName}」）` : '') +
      '。',
    { title: `删除 Excel 别名「${row.alias}」？`, action: '仍要删除' }
  )
  await PartyOverviewApi.aliasDelete(row.id)
  await load()
  emit('changed')
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.pv-section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 12px 0 6px;
  font-weight: 500;
}

.pv-muted {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}

.pv-danger {
  color: var(--el-color-danger);
}

.pv-no-contact {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}
</style>