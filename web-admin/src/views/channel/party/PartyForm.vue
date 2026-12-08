<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="580">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="pf-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="building" :size="13" />
          <span>这是谁</span>
          <span class="ap-form-group__hint">
            <ChBadge :tone="formData.kind === 'channel' ? 'cobalt' : 'neutral'" icon="dot">
              {{ kindLabel }}
            </ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="pf-form__row">
            <span class="pf-form__label"><ChIcon name="building" :size="14" />主体名称</span>
            <div class="pf-form__value">
              <el-form-item prop="name" class="pf-form__item">
                <el-input v-model="formData.name" placeholder="例如：太仓电信 / 华钛科技" />
              </el-form-item>
            </div>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />主体编码</div>
            <el-form-item prop="code">
              <el-input v-model="formData.code" placeholder="请输入主体编码" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />主体形态</div>
            <el-form-item prop="kind">
              <el-select v-model="formData.kind" placeholder="请选择主体形态" class="!w-full">
                <el-option
                  v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_PARTY_KIND)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />上级渠道</div>
            <el-form-item prop="parentId">
              <PartySelect v-model="formData.parentId" placeholder="如县分公司的上级市公司，可不填" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />维护负责人</div>
            <el-form-item prop="ownerUserId">
              <UserSelect v-model="formData.ownerUserId" placeholder="请选择负责人" />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />信用代码或登记号</div>
            <el-form-item prop="registrationNo">
              <el-input v-model="formData.registrationNo" placeholder="统一社会信用代码 / 登记号" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />状态</div>
            <el-form-item prop="status">
              <el-select v-model="formData.status" placeholder="请选择状态" class="!w-full">
                <el-option
                  v-for="dict in getIntDictOptions(DICT_TYPE.CHANNEL_PARTY_STATUS)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
        </div>
      </section>

      <!-- 开票资料：只有成本核算以上才看得到，权限与原来一致 -->
      <section v-if="canCostAccounting" class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>购方开票资料</span>
          <span class="ap-form-group__hint">开票时自动带入这四行</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />纳税人识别号</div>
            <el-form-item>
              <el-input v-model="formData.taxNo" maxlength="64" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />开户行</div>
            <el-form-item>
              <el-input v-model="formData.bankName" maxlength="200" />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="wallet" :size="13" />银行账号</div>
            <el-form-item>
              <el-input v-model="formData.bankAccount" maxlength="100" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="phone" :size="13" />注册地址及电话</div>
            <el-form-item>
              <el-input v-model="formData.billingAddressPhone" maxlength="300" />
            </el-form-item>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>备注</span>
        </div>
        <el-form-item prop="remark" class="pf-form__item--block">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="例如：合作 16 单，结算按季，对接人固定为王主任"
          />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">
        {{ formType === 'create' ? '新增主体' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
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
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/** 参与主体（个人或组织） 表单 */
defineOptions({ name: 'PartyForm' })

const { t } = useI18n() // 国际化
const message = useMessage()
const { canCostAccounting } = useChannelPerm()

const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref('')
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
const formRef = ref()

/** 头部胶囊：把字典值翻成人话（渠道 / 最终客户 / 集成商 …） */
const kindLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_PARTY_KIND).find((item) => item.value === formData.value.kind)
      ?.label ?? '未选形态'
)

/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新建主体' : '编辑主体'
  formType.value = type
  resetForm()
  if (id) {
    formLoading.value = true
    try {
      formData.value = await PartyApi.getParty(id)
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open })

const emit = defineEmits(['success'])
const submitForm = async () => {
  await formRef.value.validate()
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
    emit('success')
  } finally {
    formLoading.value = false
  }
}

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

<style lang="scss" scoped>
.pf-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.pf-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 82px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.pf-form__value {
  flex: 1;
  min-width: 0;
}

.pf-form__item {
  margin-bottom: 6px;
}

.pf-form__item--block {
  margin-bottom: 8px;
}

/* 老版：字段轴收起，恢复普通上下堆叠 */
html[data-ui-edition='classic'] .pf-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .pf-form__label {
  display: none;
}
</style>
