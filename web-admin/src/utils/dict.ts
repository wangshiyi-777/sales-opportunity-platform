/**
 * 数据字典工具类
 */
import { useDictStoreWithOut } from '@/store/modules/dict'
import { ElementPlusInfoType } from '@/types/elementPlus'

const dictStore = useDictStoreWithOut()

/**
 * 获取 dictType 对应的数据字典数组
 *
 * @param dictType 数据类型
 * @returns {*|Array} 数据字典数组
 */
export interface DictDataType {
  dictType: string
  label: string
  value: string | number | boolean
  colorType: ElementPlusInfoType | ''
  cssClass: string
}

export interface NumberDictDataType extends DictDataType {
  value: number
}

export interface StringDictDataType extends DictDataType {
  value: string
}

export interface BooleanDictDataType extends DictDataType {
  value: boolean
}

export const getDictOptions = (dictType: string) => {
  return dictStore.getDictByType(dictType) || []
}

export const getIntDictOptions = (dictType: string): NumberDictDataType[] => {
  // 获得通用的 DictDataType 列表
  const dictOptions: DictDataType[] = getDictOptions(dictType)
  // 转换成 number 类型的 NumberDictDataType 类型
  // why 需要特殊转换：避免 IDEA 在 v-for="dict in getIntDictOptions(...)" 时，el-option 的 key 会告警
  const dictOption: NumberDictDataType[] = []
  dictOptions.forEach((dict: DictDataType) => {
    dictOption.push({
      ...dict,
      value: parseInt(dict.value + '')
    })
  })
  return dictOption
}

export const getStrDictOptions = (dictType: string) => {
  // 获得通用的 DictDataType 列表
  const dictOptions: DictDataType[] = getDictOptions(dictType)
  // 转换成 string 类型的 StringDictDataType 类型
  // why 需要特殊转换：避免 IDEA 在 v-for="dict in getStrDictOptions(...)" 时，el-option 的 key 会告警
  const dictOption: StringDictDataType[] = []
  dictOptions.forEach((dict: DictDataType) => {
    dictOption.push({
      ...dict,
      value: dict.value + ''
    })
  })
  return dictOption
}

export const getBoolDictOptions = (dictType: string): BooleanDictDataType[] => {
  const dictOption: BooleanDictDataType[] = []
  const dictOptions: DictDataType[] = getDictOptions(dictType)
  dictOptions.forEach((dict: DictDataType) => {
    dictOption.push({
      ...dict,
      value: dict.value + '' === 'true'
    })
  })
  return dictOption
}

/**
 * 获取指定字典类型的指定值对应的字典对象
 * @param dictType 字典类型
 * @param value 字典值
 * @return DictDataType 字典对象
 */
export const getDictObj = (dictType: string, value: any): DictDataType | undefined => {
  const dictOptions: DictDataType[] = getDictOptions(dictType)
  for (const dict of dictOptions) {
    if (dict.value === value + '') {
      return dict
    }
  }
}

/**
 * 获得字典数据的文本展示
 *
 * @param dictType 字典类型
 * @param value 字典数据的值
 * @return 字典名称
 */
export const getDictLabel = (dictType: string, value: any): string => {
  const dictOptions: DictDataType[] = getDictOptions(dictType)
  const dictLabel = ref('')
  dictOptions.forEach((dict: DictDataType) => {
    if (dict.value === value + '') {
      dictLabel.value = dict.label
    }
  })
  return dictLabel.value
}

export enum DICT_TYPE {
  USER_TYPE = 'user_type',
  COMMON_STATUS = 'common_status',
  TERMINAL = 'terminal', // 终端
  DATE_INTERVAL = 'date_interval', // 数据间隔

  // ========== SYSTEM 模块 ==========
  SYSTEM_USER_SEX = 'system_user_sex',
  SYSTEM_MENU_TYPE = 'system_menu_type',
  SYSTEM_ROLE_TYPE = 'system_role_type',
  SYSTEM_DATA_SCOPE = 'system_data_scope',
  SYSTEM_NOTICE_TYPE = 'system_notice_type',
  SYSTEM_LOGIN_TYPE = 'system_login_type',
  SYSTEM_LOGIN_RESULT = 'system_login_result',
  SYSTEM_SMS_CHANNEL_CODE = 'system_sms_channel_code',
  SYSTEM_SMS_TEMPLATE_TYPE = 'system_sms_template_type',
  SYSTEM_SMS_SEND_STATUS = 'system_sms_send_status',
  SYSTEM_SMS_RECEIVE_STATUS = 'system_sms_receive_status',
  SYSTEM_OAUTH2_GRANT_TYPE = 'system_oauth2_grant_type',
  SYSTEM_MAIL_SEND_STATUS = 'system_mail_send_status',
  SYSTEM_NOTIFY_TEMPLATE_TYPE = 'system_notify_template_type',
  SYSTEM_SOCIAL_TYPE = 'system_social_type',

  // ========== INFRA 模块 ==========
  INFRA_BOOLEAN_STRING = 'infra_boolean_string',
  INFRA_JOB_STATUS = 'infra_job_status',
  INFRA_JOB_LOG_STATUS = 'infra_job_log_status',
  INFRA_API_ERROR_LOG_PROCESS_STATUS = 'infra_api_error_log_process_status',
  INFRA_CONFIG_TYPE = 'infra_config_type',
  INFRA_CODEGEN_TEMPLATE_TYPE = 'infra_codegen_template_type',
  INFRA_CODEGEN_FRONT_TYPE = 'infra_codegen_front_type',
  INFRA_CODEGEN_SCENE = 'infra_codegen_scene',
  INFRA_FILE_STORAGE = 'infra_file_storage',
  INFRA_OPERATE_TYPE = 'infra_operate_type',

  // ========== BPM 模块 ==========
  BPM_MODEL_TYPE = 'bpm_model_type',
  BPM_MODEL_FORM_TYPE = 'bpm_model_form_type',
  BPM_TASK_CANDIDATE_STRATEGY = 'bpm_task_candidate_strategy',
  BPM_PROCESS_INSTANCE_STATUS = 'bpm_process_instance_status',
  BPM_TASK_STATUS = 'bpm_task_status',
  BPM_COMMENT_TYPE = 'bpm_comment_type',
  BPM_OA_LEAVE_TYPE = 'bpm_oa_leave_type',
  BPM_PROCESS_LISTENER_TYPE = 'bpm_process_listener_type',
  BPM_PROCESS_LISTENER_VALUE_TYPE = 'bpm_process_listener_value_type',

  // ========== AI - 人工智能模块  ==========
  AI_PLATFORM = 'ai_platform', // AI 平台
  AI_MODEL_TYPE = 'ai_model_type', // AI 模型类型
  AI_IMAGE_STATUS = 'ai_image_status', // AI 图片状态
  AI_MUSIC_STATUS = 'ai_music_status', // AI 音乐状态
  AI_GENERATE_MODE = 'ai_generate_mode', // AI 生成模式
  AI_WRITE_TYPE = 'ai_write_type', // AI 写作类型
  AI_WRITE_LENGTH = 'ai_write_length', // AI 写作长度
  AI_WRITE_FORMAT = 'ai_write_format', // AI 写作格式
  AI_WRITE_TONE = 'ai_write_tone', // AI 写作语气
  AI_WRITE_LANGUAGE = 'ai_write_language', // AI 写作语言
  AI_MCP_CLIENT_NAME = 'ai_mcp_client_name', // AI MCP Client 名字
  CHANNEL_ACCEPTANCE_KIND = 'channel_acceptance_kind',
  CHANNEL_ACCEPTANCE_STATUS = 'channel_acceptance_status',
  CHANNEL_AI_RUN_STATUS = 'channel_ai_run_status',
  CHANNEL_AI_RUN_ADOPTION_STATUS = 'channel_ai_run_adoption_status',
  CHANNEL_AI_TOOL_CALL_OPERATION = 'channel_ai_tool_call_operation',
  CHANNEL_AI_TOOL_CALL_STATUS = 'channel_ai_tool_call_status',
  CHANNEL_CHANGE_STATUS = 'channel_change_status',
  CHANNEL_CHANGE_ITEM_ACTION = 'channel_change_item_action',
  CHANNEL_CONTRACT_KIND = 'channel_contract_kind',
  CHANNEL_CONTRACT_STATUS = 'channel_contract_status',
  CHANNEL_CONTRACT_ADJUSTMENT_STATUS = 'channel_contract_adjustment_status',
  CHANNEL_CONTRACT_PARTY_ROLE = 'channel_contract_party_role',
  CHANNEL_FOLLOW_UP_METHOD = 'channel_follow_up_method',
  CHANNEL_NOTIFICATION_DRAFT_STATUS = 'channel_notification_draft_status',
  CHANNEL_OPPORTUNITY_STAGE = 'channel_opportunity_stage',
  /** 二期：商机卡点标签（多选）与丢单主因 */
  CHANNEL_BLOCKER_TAG = 'channel_blocker_tag',
  CHANNEL_LOST_REASON = 'channel_lost_reason',
  CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL = 'channel_opportunity_member_access_level',
  CHANNEL_OPPORTUNITY_PARTY_ROLE = 'channel_opportunity_party_role',
  CHANNEL_PARTY_KIND = 'channel_party_kind',
  CHANNEL_PARTY_STATUS = 'channel_party_status',
  CHANNEL_BOOLEAN = 'channel_boolean',
  CHANNEL_PROJECT_STATUS = 'channel_project_status',
  CHANNEL_PROJECT_SCOPE_SOURCE_TYPE = 'channel_project_scope_source_type',
  CHANNEL_PROJECT_SCOPE_STATUS = 'channel_project_scope_status',
  CHANNEL_QUOTE_VERSION_STATUS = 'channel_quote_version_status',
  CHANNEL_RECEIPT_STATUS = 'channel_receipt_status',
  CHANNEL_RECEIPT_ALLOCATION_STATUS = 'channel_receipt_allocation_status',
  CHANNEL_RECEIVABLE_PLAN_TRIGGER_TYPE = 'channel_receivable_plan_trigger_type',
  CHANNEL_RECEIVABLE_PLAN_STATUS = 'channel_receivable_plan_status',
  CHANNEL_INVOICE_STATUS = 'channel_invoice_status',
  CHANNEL_INVOICE_TYPE = 'channel_invoice_type',
  CHANNEL_REMINDER_RULE_KIND = 'channel_reminder_rule_kind',
  CHANNEL_REQUIREMENT_KIND = 'channel_requirement_kind',
  CHANNEL_REQUIREMENT_STATUS = 'channel_requirement_status',
  CHANNEL_SOLUTION_VERSION_STATUS = 'channel_solution_version_status',
  CHANNEL_TASK_STATUS = 'channel_task_status'

  // TODO @渠道商机管理平台：貌似这几个多了 _enum 后缀
}
