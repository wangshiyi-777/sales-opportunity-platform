<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-divider content-position="left">基本信息</el-divider>
      <el-form-item label="来源商机" prop="opportunityId">
        <OpportunitySelect v-model="formData.opportunityId" placeholder="搜索商机名称" />
      </el-form-item>
      <el-form-item label="基线方案版本" prop="baselineSolutionVersionId">
        <SolutionVersionSelect
          v-model="formData.baselineSolutionVersionId"
          :opportunity-id="formData.opportunityId"
          placeholder="搜索方案版本"
        />
      </el-form-item>
      <el-form-item label="本方合同" prop="ownContractId">
        <ContractSelect v-model="formData.ownContractId" kind="own" placeholder="搜索本方合同" />
      </el-form-item>
      <el-form-item label="项目编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入项目编码" />
      </el-form-item>
      <el-form-item label="项目名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入项目名称" />
      </el-form-item>
      <el-form-item label="交付负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" placeholder="请选择交付负责人" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="formData.status" placeholder="请选择状态" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_PROJECT_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-divider content-position="left">计划与执行日期</el-divider>
      <el-form-item label="计划开始日期" prop="plannedStartDate">
        <el-date-picker
          v-model="formData.plannedStartDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="计划结束日期" prop="plannedEndDate">
        <el-date-picker
          v-model="formData.plannedEndDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="实际开始日期" prop="actualStartDate">
        <el-date-picker
          v-model="formData.actualStartDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="实际结束日期" prop="actualEndDate">
        <el-date-picker
          v-model="formData.actualEndDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-divider content-position="left">备注</el-divider>
      <el-form-item label="项目备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="3"
          placeholder="请输入项目备注"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增项目' }}
      </el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { useUserStore } from '@/store/modules/user'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { ProjectApi, Project } from '@/api/channel/project'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import SolutionVersionSelect from '../components/SolutionVersionSelect.vue'
import ContractSelect from '../components/ContractSelect.vue'
import UserSelect from '../components/UserSelect.vue'

/** 交付项目 表单 */
defineOptions({ name: 'ChannelProjectForm' })

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref<Project>({
  id: undefined,
  opportunityId: undefined,
  ownContractId: undefined,
  baselineSolutionVersionId: undefined,
  code: undefined,
  name: undefined,
  ownerUserId: useUserStore().getUser.id,
  status: 'planned',
  plannedStartDate: undefined,
  plannedEndDate: undefined,
  actualStartDate: undefined,
  actualEndDate: undefined,
  remark: undefined
})
const formRules = reactive({
  opportunityId: [{ required: true, message: '来源商机不能为空', trigger: 'change' }],
  baselineSolutionVersionId: [
    { required: true, message: '基线方案版本不能为空', trigger: 'change' }
  ],
  code: [{ required: true, message: '项目编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '项目名称不能为空', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '交付负责人不能为空', trigger: 'change' }],
  status: [{ required: true, message: '状态不能为空', trigger: 'change' }]
})
const formRef = ref() // 表单 Ref

/** 打开弹窗 */
const open = async (type: string, id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  // 从商机详情等上下文发起新增时，预填所属商机/合同等字段
  if (type === 'create' && defaults) Object.assign(formData.value, defaults)
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await ProjectApi.getProject(id)
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

/** 提交表单 */
const emit = defineEmits(['success']) // 定义 success 事件，用于操作成功后的回调
const submitForm = async () => {
  // 校验表单
  await formRef.value.validate()
  // 提交请求
  formLoading.value = true
  try {
    const data = formData.value as unknown as Project
    if (formType.value === 'create') {
      await ProjectApi.createProject(data)
      message.success(t('common.createSuccess'))
    } else {
      await ProjectApi.updateProject(data)
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    // 发送操作成功的事件
    emit('success')
  } finally {
    formLoading.value = false
  }
}

/** 重置表单 */
const resetForm = () => {
  formData.value = {
    id: undefined,
    opportunityId: undefined,
    ownContractId: undefined,
    baselineSolutionVersionId: undefined,
    code: undefined,
    name: undefined,
    ownerUserId: useUserStore().getUser.id,
    status: 'planned',
    plannedStartDate: undefined,
    plannedEndDate: undefined,
    actualStartDate: undefined,
    actualEndDate: undefined,
    remark: undefined
  }
  formRef.value?.resetFields()
}
</script>
