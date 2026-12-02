<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="主体编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入主体编码" />
      </el-form-item>
      <el-form-item label="主体名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入主体名称" />
      </el-form-item>
      <el-form-item label="主体形态" prop="kind">
        <el-select v-model="formData.kind" placeholder="请选择主体形态" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_PARTY_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="上级渠道" prop="parentId">
        <PartySelect v-model="formData.parentId" placeholder="如县分公司的上级市公司，可不填" />
      </el-form-item>
      <el-form-item label="统一社会信用代码或登记号" prop="registrationNo">
        <el-input v-model="formData.registrationNo" placeholder="请输入统一社会信用代码或登记号" />
      </el-form-item>
      <el-form-item label="维护负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" placeholder="请选择负责人" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="formData.status" placeholder="请选择状态" class="!w-full">
          <el-option
            v-for="dict in getIntDictOptions(DICT_TYPE.CHANNEL_PARTY_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <template v-if="canCostAccounting">
        <el-divider content-position="left">购方开票资料</el-divider>
        <el-form-item label="纳税人识别号"><el-input v-model="formData.taxNo" maxlength="64" /></el-form-item>
        <el-form-item label="开户行"><el-input v-model="formData.bankName" maxlength="200" /></el-form-item>
        <el-form-item label="银行账号"><el-input v-model="formData.bankAccount" maxlength="100" /></el-form-item>
        <el-form-item label="注册地址及电话"><el-input v-model="formData.billingAddressPhone" maxlength="300" /></el-form-item>
      </template>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" placeholder="请输入备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">
        {{ formType === 'create' ? '新增主体' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Drawer>
</template>
<script setup lang="ts">
import { useChannelPerm } from '../components/useChannelPerm'
import PartySelect from '../debt/PartySelect.vue'
import { useUserStore } from '@/store/modules/user'
import { getIntDictOptions, getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { PartyApi, Party } from '@/api/channel/party'
import UserSelect from '../components/UserSelect.vue'

/** 参与主体（个人或组织） 表单 */
defineOptions({ name: 'PartyForm' })

const { t } = useI18n() // 国际化
const message = useMessage()
const { canCostAccounting } = useChannelPerm() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref<Party>({
  id: undefined,
  code: undefined,
  name: undefined,
  kind: undefined,
  registrationNo: undefined,
  parentId: null as number | null,
  ownerUserId: useUserStore().getUser.id,
  status: 0,
  remark: undefined
})
const formRules = reactive({
  code: [{ required: true, message: '主体编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '主体名称不能为空', trigger: 'blur' }],
  kind: [{ required: true, message: '主体形态不能为空', trigger: 'change' }],
  ownerUserId: [
    { required: true, message: '维护负责人，关联system_users不能为空', trigger: 'blur' }
  ],
  status: [{ required: true, message: '状态：0正常、1停用不能为空', trigger: 'change' }]
})
const formRef = ref() // 表单 Ref

/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await PartyApi.getParty(id)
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
    const data = formData.value as unknown as Party
    if (formType.value === 'create') {
      await PartyApi.createParty(data)
      message.success(t('common.createSuccess'))
    } else {
      await PartyApi.updateParty(data)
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
    code: undefined,
    name: undefined,
    kind: undefined,
    registrationNo: undefined,
    parentId: null as number | null,
    ownerUserId: useUserStore().getUser.id,
    status: 0,
    remark: undefined
  }
  formRef.value?.resetFields()
}
</script>
