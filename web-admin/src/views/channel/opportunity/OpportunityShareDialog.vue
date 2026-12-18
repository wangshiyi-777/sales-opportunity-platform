<template>
  <Drawer title="共享商机" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="share-form"
    >
      <!-- ① 共享哪一单：只读一行，别让用户误以为可以改 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>共享哪一单</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="cobalt" icon="dot">{{ accessLabel }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="share-form__row">
            <span class="share-form__label"><ChIcon name="file-text" :size="14" />商机</span>
            <span class="share-form__value">{{ opportunity?.name || '—' }}</span>
          </div>
          <div class="share-form__row">
            <span class="share-form__label"><ChIcon name="layers" :size="14" />当前阶段</span>
            <span class="share-form__value">
              <dict-tag
                v-if="opportunity?.stage"
                :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
                :value="opportunity.stage"
              />
              <span v-else class="share-form__muted">—</span>
            </span>
          </div>
        </div>
      </section>

      <!-- ② 给谁、给到什么程度：双列并排 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="users" :size="13" />
          <span>共享给谁</span>
          <span class="ap-form-group__hint">成员按最小权限给</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />协作成员</div>
            <el-form-item prop="userId">
              <UserSelect v-model="formData.userId" placeholder="请选择协作成员" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="sliders" :size="13" />访问级别</div>
            <el-form-item prop="accessLevel">
              <el-select
                v-model="formData.accessLevel"
                placeholder="请选择访问级别"
                class="!w-full"
              >
                <el-option
                  v-for="dict in getStrDictOptions(
                    DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL
                  )"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
        </div>
        <div class="af-foot-note">
          只读成员看不到渠道名与价格；要在交付里出力，给他「交付参与」而不是「可编辑」。
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">共享商机</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import UserSelect from '../components/UserSelect.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelOpportunityShareDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const opportunity = ref<Opportunity>()
const formRef = ref()
const formData = reactive<{ userId?: number; accessLevel: string }>({
  userId: undefined,
  accessLevel: 'read'
})
/** 头部胶囊实时跟着下拉走，选完就知道给到哪一档 */
const accessLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL).find(
      (item) => item.value === formData.accessLevel
    )?.label ?? '未选访问级别'
)
const formRules: FormRules = {
  userId: [{ required: true, message: '请选择协作成员', trigger: 'change' }],
  accessLevel: [{ required: true, message: '请选择访问级别', trigger: 'change' }]
}
const open = async (row: Opportunity) => {
  dialogVisible.value = true
  loading.value = true
  formData.userId = undefined
  formData.accessLevel = 'read'
  formRef.value?.clearValidate()
  try {
    opportunity.value = row.id ? await OpportunityApi.getOpportunity(row.id) : row
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!opportunity.value?.id || opportunity.value.lockVersion === undefined || !formData.userId)
    return
  loading.value = true
  try {
    await OpportunityApi.shareOpportunity({
      opportunityId: opportunity.value.id,
      lockVersion: opportunity.value.lockVersion,
      userId: formData.userId,
      accessLevel: formData.accessLevel
    })
    message.success('已共享商机')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.share-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.share-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 82px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.share-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.share-form__muted {
  font-size: 12.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}
</style>
