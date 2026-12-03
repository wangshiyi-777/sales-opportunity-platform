<template>
  <ContentWrap>
    <!-- 搜索工作栏 -->
    <el-form
      class="-mb-15px"
      :model="queryParams"
      ref="queryFormRef"
      :inline="true"
      label-width="68px"
    >
      <el-form-item label="所属主体编号" prop="partyId">
        <el-input-number
          v-model="queryParams.partyId"
          :controls="false"
          :min="1"
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="联系人姓名" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入联系人姓名"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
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
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['channel:party-contact:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:party-contact:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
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
      :max-height="tableMaxHeight"
    >
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column v-if="!isHidden('party')" label="所属主体" align="left" min-width="150">
        <template #default="scope">{{ partyName(scope.row.partyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('name')"
        label="联系人姓名"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('position')"
        label="职务"
        align="left"
        prop="position"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('phone')"
        label="电话"
        align="left"
        prop="phone"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('email')"
        label="邮箱"
        align="left"
        prop="email"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('isPrimary')"
        label="是否主要联系人"
        align="center"
        prop="isPrimary"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_BOOLEAN" :value="scope.row.isPrimary" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('remark')"
        label="备注"
        align="left"
        prop="remark"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('createTime')"
        label="创建时间"
        align="center"
        prop="createTime"
        :formatter="dateFormatter"
        sortable
        width="180"
      />
      <el-table-column label="操作" align="center" fixed="right" min-width="240">
        <template #default="scope">
          <el-button link type="primary" @click="openProfile(scope.row.id)"> 档案 </el-button>
          <el-button
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:party-contact:update']"
          >
            编辑
          </el-button>
          <el-button
            link
            type="danger"
            @click="handleDelete(scope.row.id)"
            v-hasPermi="['channel:party-contact:delete']"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无主体联系人" />
      </template>
    </el-table>
    <!-- 分页 -->
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>

  <!-- 表单弹窗：添加/修改 -->
  <PartyContactForm ref="formRef" @success="getList" />
  <PartyContactProfileDrawer ref="profileRef" />
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import PartyContactForm from './PartyContactForm.vue'
import PartyContactProfileDrawer from './PartyContactProfileDrawer.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 主体联系人 列表 */
defineOptions({ name: 'ChannelPartyContact' })

const message = useMessage() // 消息弹窗
const { partyName, loadParties } = useChannelNames() // 外键名称解析
const { t } = useI18n() // 国际化
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'party', label: '所属主体' },
  { key: 'name', label: '联系人姓名' },
  { key: 'position', label: '职务' },
  { key: 'phone', label: '电话' },
  { key: 'email', label: '邮箱' },
  { key: 'isPrimary', label: '是否主要联系人' },
  { key: 'remark', label: '备注' },
  { key: 'createTime', label: '创建时间' }
]

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<PartyContact[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  partyId: undefined,
  name: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await PartyContactApi.getPartyContactPage(queryParams)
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

/** 添加/修改操作 */
const formRef = ref()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}

/** 对接人档案 */
const profileRef = ref()
const openProfile = (id: number) => {
  profileRef.value.open(id)
}

/** 删除按钮操作 */
const handleDelete = async (id: number) => {
  try {
    // 删除的二次确认
    await message.dangerConfirm('删除后不可恢复；已被引用的联系人不能删除。', {
      title: '删除这个联系人？',
      action: '删除'
    })
    // 发起删除
    await PartyContactApi.deletePartyContact(id)
    message.success(t('common.delSuccess'))
    // 刷新列表
    await getList()
  } catch {}
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await PartyContactApi.exportPartyContact(queryParams)
    download.excel(data, '主体联系人.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  loadParties()
  getList()
})
</script>
