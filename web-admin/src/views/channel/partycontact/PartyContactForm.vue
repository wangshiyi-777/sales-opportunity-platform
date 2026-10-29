<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属主体" prop="partyId">
        <PartySelect v-model="formData.partyId" />
      </el-form-item>
      <el-form-item label="联系人姓名" prop="name">
        <el-input v-model="formData.name" placeholder="请输入联系人姓名" />
      </el-form-item>
      <el-form-item label="职务" prop="position">
        <el-input v-model="formData.position" placeholder="请输入职务" />
      </el-form-item>
      <el-form-item label="电话" prop="phone">
        <el-input v-model="formData.phone" placeholder="请输入电话" />
      </el-form-item>
      <el-form-item label="邮箱" prop="email">
        <el-input v-model="formData.email" placeholder="请输入邮箱" />
      </el-form-item>
      <el-form-item label="是否主要联系人" prop="isPrimary">
        <el-switch v-model="formData.isPrimary" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" placeholder="请输入备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">
        {{ formType === 'create' ? '新增联系人' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import PartySelect from '../components/PartySelect.vue'

/** 主体联系人 表单 */
defineOptions({ name: 'PartyContactForm' })

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref<PartyContact>({
  id: undefined,
  partyId: undefined,
  name: undefined,
  position: undefined,
  phone: undefined,
  email: undefined,
  isPrimary: false,
  remark: undefined
})
const formRules = reactive({
  partyId: [{ required: true, message: '所属主体编号不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '联系人姓名不能为空', trigger: 'blur' }],
  isPrimary: [{ required: true, message: '是否主要联系人不能为空', trigger: 'change' }]
})
const formRef = ref() // 表单 Ref

/** 打开弹窗 */
const open = async (type: string, id?: number, partyId?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await PartyContactApi.getPartyContact(id)
    } finally {
      formLoading.value = false
    }
  } else if (partyId) {
    // 从主体详情里新增：预设所属主体
    formData.value.partyId = partyId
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
    const data = formData.value as unknown as PartyContact
    if (formType.value === 'create') {
      await PartyContactApi.createPartyContact(data)
      message.success(t('common.createSuccess'))
    } else {
      await PartyContactApi.updatePartyContact(data)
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
    partyId: undefined,
    name: undefined,
    position: undefined,
    phone: undefined,
    email: undefined,
    isPrimary: false,
    remark: undefined
  }
  formRef.value?.resetFields()
}
</script>
