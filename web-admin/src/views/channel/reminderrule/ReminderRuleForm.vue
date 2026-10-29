<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="规则编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入规则编码" />
      </el-form-item>
      <el-form-item label="规则名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入规则名称" />
      </el-form-item>
      <el-form-item label="类型" prop="kind">
        <el-select v-model="formData.kind" placeholder="请选择类型" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REMINDER_RULE_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="是否启用" prop="enabled">
        <el-switch v-model="formData.enabled" />
      </el-form-item>
      <el-form-item label="阈值天数" prop="thresholdDays">
        <el-input-number v-model="formData.thresholdDays" :min="0" :controls="false" />
      </el-form-item>
      <el-form-item label="持续风险再次提醒间隔天数" prop="repeatIntervalDays">
        <el-input-number v-model="formData.repeatIntervalDays" :min="1" :controls="false" />
      </el-form-item>
      <el-form-item label="通知渠道" prop="notifyChannels">
        <el-select
          v-model="notifyChannels"
          multiple
          placeholder="请选择通知渠道"
          class="!w-full"
          @change="handleNotifyChannelsChange"
        >
          <el-option
            v-for="option in notifyChannelOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
            :disabled="option.disabled"
          />
        </el-select>
        <div class="text-12px text-gray-400">当前仅支持「站内待办」渠道</div>
      </el-form-item>
      <el-form-item label="附加规则参数">
        <div class="w-full">
          <div v-for="(row, index) in parameterRows" :key="index" class="flex items-center mb-8px">
            <el-input
              v-model="row.key"
              placeholder="参数名"
              class="!w-180px mr-8px"
              @blur="validateParameters"
            />
            <el-input v-model="row.value" placeholder="参数值" class="flex-1 mr-8px" />
            <el-button link type="danger" @click="removeParameter(index)">删除</el-button>
          </div>
          <el-button link type="primary" @click="addParameter">
            <Icon icon="ep:plus" class="mr-5px" /> 新增参数
          </el-button>
          <div class="text-12px text-gray-400">参数值支持字符串、数字、布尔值</div>
        </div>
      </el-form-item>
      <el-form-item label="规则说明" prop="remark">
        <el-input v-model="formData.remark" type="textarea" placeholder="请输入规则说明" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">
        {{ formType === 'update' ? '保存修改' : '新增提醒规则' }}
      </el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Drawer>
</template>
<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { ReminderRuleApi, ReminderRule } from '@/api/channel/reminderrule'

/** 租户业务提醒规则 表单 */
defineOptions({ name: 'ReminderRuleForm' })

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改

/** 通知渠道：后端当前仅接受 internal_task，其余渠道占位展示 */
const notifyChannelOptions = [
  { value: 'internal_task', label: '站内待办', disabled: false },
  { value: 'email', label: '邮件（暂未支持）', disabled: true },
  { value: 'sms', label: '短信（暂未支持）', disabled: true },
  { value: 'webhook', label: '回调（暂未支持）', disabled: true }
]
const notifyChannels = ref<string[]>(['internal_task'])

interface ParameterRow {
  key: string
  value: string
}
const parameterRows = ref<ParameterRow[]>([])

const formData = ref<ReminderRule>({
  id: undefined,
  code: undefined,
  name: undefined,
  kind: undefined,
  enabled: true,
  thresholdDays: 0,
  repeatIntervalDays: 1,
  notifyChannels: '["internal_task"]',
  parameters: undefined,
  remark: undefined
})
const formRules = reactive({
  code: [{ required: true, message: '规则编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '规则名称不能为空', trigger: 'blur' }],
  kind: [{ required: true, message: '类型不能为空', trigger: 'change' }],
  enabled: [{ required: true, message: '是否启用不能为空', trigger: 'change' }],
  thresholdDays: [{ required: true, message: '阈值天数，由对应规则解释不能为空', trigger: 'blur' }],
  repeatIntervalDays: [
    { required: true, message: '持续风险再次提醒间隔天数不能为空', trigger: 'blur' }
  ],
  notifyChannels: [
    {
      validator: (_rule: any, _value: any, callback: (error?: Error) => void) =>
        callback(notifyChannels.value.length ? undefined : new Error('请至少选择一个通知渠道')),
      trigger: 'change'
    }
  ]
})
const formRef = ref() // 表单 Ref

/** 解析后端返回的通知渠道 JSON 数组 */
const parseNotifyChannels = (value?: string | null): string[] => {
  if (!value) return ['internal_task']
  try {
    const parsed = JSON.parse(value)
    if (Array.isArray(parsed)) return parsed.map(String)
  } catch {
    // 兼容逗号分隔的旧数据
    return value
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean)
  }
  return ['internal_task']
}

/** 解析后端返回的附加参数 JSON 对象为键值行 */
const parseParameterRows = (value?: string | null): ParameterRow[] => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return Object.entries(parsed).map(([key, val]) => ({
        key,
        value: typeof val === 'string' ? val : JSON.stringify(val)
      }))
    }
  } catch {
    return []
  }
  return []
}

/** 将键值行序列化为 JSON 对象字符串，非空值尝试保留原始类型 */
const buildParameters = (): string | undefined => {
  const rows = parameterRows.value.filter((row) => row.key.trim())
  if (!rows.length) return undefined
  const result: Record<string, unknown> = {}
  rows.forEach((row) => {
    const key = row.key.trim()
    let parsed: unknown = row.value
    try {
      parsed = JSON.parse(row.value)
    } catch {
      parsed = row.value
    }
    result[key] = parsed
  })
  return JSON.stringify(result)
}

const addParameter = () => parameterRows.value.push({ key: '', value: '' })
const removeParameter = (index: number) => parameterRows.value.splice(index, 1)

/** 参数校验：参数名不能为空且不能重复 */
const validateParameters = (): boolean => {
  const keys = parameterRows.value.filter((row) => row.key.trim()).map((row) => row.key.trim())
  if (new Set(keys).size !== keys.length) {
    message.error('参数名不能重复')
    return false
  }
  if (parameterRows.value.some((row) => !row.key.trim() && row.value.trim())) {
    message.error('请填写参数名')
    return false
  }
  return true
}

const handleNotifyChannelsChange = () => {
  if (!notifyChannels.value.length) {
    notifyChannels.value = ['internal_task']
  }
}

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
      const data = await ReminderRuleApi.getReminderRule(id)
      formData.value = data
      notifyChannels.value = parseNotifyChannels(data.notifyChannels)
      parameterRows.value = parseParameterRows(data.parameters)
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
  if (!validateParameters()) return
  // 提交请求
  formLoading.value = true
  try {
    const data: ReminderRule = {
      ...formData.value,
      notifyChannels: JSON.stringify(notifyChannels.value),
      parameters: buildParameters()
    }
    if (formType.value === 'create') {
      await ReminderRuleApi.createReminderRule(data)
      message.success(t('common.createSuccess'))
    } else {
      await ReminderRuleApi.updateReminderRule(data)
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
    enabled: true,
    thresholdDays: 0,
    repeatIntervalDays: 1,
    notifyChannels: '["internal_task"]',
    parameters: undefined,
    remark: undefined
  }
  notifyChannels.value = ['internal_task']
  parameterRows.value = []
  formRef.value?.resetFields()
}
</script>
