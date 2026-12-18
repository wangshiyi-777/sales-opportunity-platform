<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >合作底线规则只提示、不拦截。渠道为空的规则对所有渠道生效。</span
      >
      <el-button
        type="primary"
        plain
        @click="openForm()"
        v-hasPermi="['channel:party-rule:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" /> 新增规则
      </el-button>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="渠道" min-width="150">
        <template #default="{ row }">{{ row.channelName || '全部渠道' }}</template>
      </el-table-column>
      <el-table-column label="规则" min-width="180">
        <template #default="{ row }">{{ row.ruleLabel || partyRuleLabel(row.ruleType) }}</template>
      </el-table-column>
      <el-table-column label="阈值" min-width="140">
        <template #default="{ row }">{{ thresholdText(row) }}</template>
      </el-table-column>
      <el-table-column label="启用" width="90" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled ? 'success' : 'info'">{{
            row.enabled ? '启用' : '停用'
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="说明" prop="remark" min-width="200" show-overflow-tooltip />
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="openForm(row)"
            v-hasPermi="['channel:party-rule:update']"
            >编辑</el-button
          >
          <el-button
            link
            type="danger"
            @click="remove(row)"
            v-hasPermi="['channel:party-rule:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有合作底线规则" :image-size="80" />
      </template>
    </el-table>
    <!-- 有渠道配了专属规则、其余走全局规则：说清楚各管多少家，免得以为全局规则没生效 -->
    <div v-if="list.length && channelRuleCount > 0 && globalRuleCount > 0" class="rule-scope">
      当前 {{ globalRuleCount }} 条全局规则、{{
        channelRuleCount
      }}
      条渠道专属规则；全局规则对所有渠道都生效，渠道专属规则只在该渠道接单时追加检查。
    </div>
  </ContentWrap>

  <Drawer v-model="visible" title="合作底线规则" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="渠道">
        <ChannelPartySelect v-model="form.channelPartyId" placeholder="留空即全局规则" />
      </el-form-item>
      <el-form-item label="规则" required>
        <el-select v-model="form.ruleType" class="!w-full">
          <el-option
            v-for="item in PARTY_RULE_TYPES"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item :label="unitLabel" required>
        <el-input v-model="form.threshold">
          <template #append>{{ unitSuffix }}</template>
        </el-input>
        <div class="rule-hint">{{ currentHint }}</div>
      </el-form-item>
      <el-form-item label="启用">
        <el-switch v-model="form.enabled" />
      </el-form-item>
      <el-form-item label="说明">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { PartyRule, PartyRuleApi, PARTY_RULE_TYPES, partyRuleLabel } from '@/api/channel/partyrule'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPartyRule' })

/** 从欠款页打开时传入当前渠道：只看该渠道和全局规则，新增时默认该渠道 */
const props = defineProps<{ channelPartyId?: number | null }>()

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<PartyRule[]>([])
// 全局规则与渠道专属规则各几条（用于在表格下方说明生效顺序）
const globalRuleCount = computed(() => list.value.filter((rule) => !rule.channelPartyId).length)
const channelRuleCount = computed(() => list.value.filter((rule) => !!rule.channelPartyId).length)

const visible = ref(false)
const form = reactive<PartyRule>({
  channelPartyId: null,
  ruleType: 'agreed_cost_floor',
  threshold: '',
  enabled: true,
  remark: ''
})

const currentType = computed(() => PARTY_RULE_TYPES.find((item) => item.value === form.ruleType))
const unitLabel = computed(() =>
  currentType.value?.unit === 'ratio' ? '阈值（%）' : '阈值（元）'
)
const unitSuffix = computed(() => (currentType.value?.unit === 'ratio' ? '%' : '元'))
const currentHint = computed(() => currentType.value?.hint ?? '')

const thresholdText = (row: PartyRule) => {
  const type = PARTY_RULE_TYPES.find((item) => item.value === row.ruleType)
  const value = Number(row.threshold)
  if (type?.unit === 'ratio') return (value * 100).toFixed(1) + '%'
  return formatMoneyExact(value)
}

const getList = async () => {
  loading.value = true
  try {
    const all = await PartyRuleApi.list()
    list.value = props.channelPartyId
      ? all.filter((item) => !item.channelPartyId || item.channelPartyId === props.channelPartyId)
      : all
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = (row?: PartyRule) => {
  Object.assign(form, {
    id: row?.id,
    channelPartyId: row ? (row.channelPartyId ?? null) : (props.channelPartyId ?? null),
    ruleType: row?.ruleType ?? 'agreed_cost_floor',
    threshold: row ? ratioToInput(row) : '',
    enabled: row?.enabled ?? true,
    remark: row?.remark ?? ''
  })
  visible.value = true
}

const ratioToInput = (row: PartyRule) => {
  const type = PARTY_RULE_TYPES.find((item) => item.value === row.ruleType)
  const value = Number(row.threshold)
  return type?.unit === 'ratio' ? String(+(value * 100).toFixed(4)) : String(value)
}

const submit = async () => {
  const raw = Number(String(form.threshold).replace(/,/g, ''))
  if (!raw || raw < 0) {
    message.warning('请填写大于等于 0 的阈值')
    return
  }
  const threshold = currentType.value?.unit === 'ratio' ? raw / 100 : raw
  saving.value = true
  try {
    const data: PartyRule = { ...form, threshold }
    if (form.id) await PartyRuleApi.update(data)
    else await PartyRuleApi.create(data)
    message.success('已保存')
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

const remove = async (row: PartyRule) => {
  await message.dangerConfirm('删除后这条规则不再生效，且不能恢复。', {
    title: `删除规则「${row.ruleLabel || partyRuleLabel(row.ruleType)}」？`,
    action: '删除'
  })
  await PartyRuleApi.remove(row.id!)
  message.success('已删除')
  await getList()
}

onMounted(getList)
</script>

<style scoped>
.rule-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<style lang="scss" scoped>
.rule-scope {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
