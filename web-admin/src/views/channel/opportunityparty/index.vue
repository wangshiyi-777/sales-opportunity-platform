<template>
  <ContentWrap>
    <!-- 搜索工作栏 -->
    <el-form
      class="-mb-15px"
      :model="queryParams"
      ref="queryFormRef"
      :inline="true"
      label-width="auto"
    >
      <el-form-item label="商机编号" prop="opportunityId">
        <el-input-number
          v-model="queryParams.opportunityId"
          :controls="false"
          :min="1"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="参与主体编号" prop="partyId">
        <el-input-number
          v-model="queryParams.partyId"
          :controls="false"
          :min="1"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="角色" prop="role">
        <el-select v-model="queryParams.role" placeholder="请选择角色" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="创建时间" prop="createTime">
        <el-date-picker
          v-model="queryParams.createTime"
          value-format="YYYY-MM-DD HH:mm:ss"
          type="daterange"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :default-time="[new Date(1970, 0, 1, 0, 0, 0), new Date(1970, 0, 1, 23, 59, 59)]"
          class="!w-220px"
        />
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:opportunity-party:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <!-- 列表 -->
  <ContentWrap>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table
      v-else
      row-key="id"
      v-loading="loading"
      :data="list"
      :stripe="true"
      :show-overflow-tooltip="true"
    >
      <el-table-column label="商机" align="left" min-width="150">
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) || '—' }}</template>
      </el-table-column>
      <el-table-column label="参与主体" align="left" min-width="150">
        <template #default="scope">{{ partyName(scope.row.partyId) || '—' }}</template>
      </el-table-column>
      <el-table-column label="角色" align="center" prop="role">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE" :value="scope.row.role" />
        </template>
      </el-table-column>
      <el-table-column v-if="canViewContact" label="关联该主体的联系人" align="left" min-width="130">
        <template #default="scope">{{ contactName(scope.row.contactId) }}</template>
      </el-table-column>
      <el-table-column label="合作关系说明" align="left" prop="remark" />
      <el-table-column
        label="创建时间"
        align="center"
        prop="createTime"
        :formatter="dateFormatter"
        sortable
        width="180px"
      />
    </el-table>
    <!-- 分页 -->
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { OpportunityPartyApi, OpportunityParty } from '@/api/channel/opportunityparty'
import { PartyContactApi } from '@/api/channel/partycontact'
import type { PartyContact } from '@/api/channel/partycontact'
import { useChannelNames } from '../components/useChannelNames'
import { checkPermi } from '@/utils/permission'

/** 商机参与方与角色 列表 */
defineOptions({ name: 'ChannelOpportunityParty' })

const message = useMessage() // 消息弹窗
const { opportunityName, partyName } = useChannelNames()

/**
 * e2e-full v5 P1-18：关联联系人原本直接显示 contactId 裸编号。
 * 后端没有统一的「联系人名称解析」，这里按 id 拉一次联系人列表做映射；
 * 没有联系人查询权限时干脆不显示这一列，绝不暴露裸 ID。
 */
const canViewContact = checkPermi(['channel:party-contact:query'])
const contactMap = ref(new Map<number, string>())
const contactName = (id?: number | null) => {
  if (!id) return '—'
  return contactMap.value.get(Number(id)) || '—'
}
const loadContacts = async () => {
  if (!canViewContact) return
  try {
    const data = await PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 200 })
    const map = new Map<number, string>()
    ;((data?.list ?? []) as PartyContact[]).forEach((row) => {
      if (row.id) map.set(row.id, row.name || '—')
    })
    contactMap.value = map
  } catch {
    // 拉不到就显示占位，不退回裸编号
  }
}

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<OpportunityParty[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  partyId: undefined,
  role: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await OpportunityPartyApi.getOpportunityPartyPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  handleQuery()
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await OpportunityPartyApi.exportOpportunityParty(queryParams)
    download.excel(data, '商机参与方与角色.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  loadContacts()
  getList()
})
</script>
