<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-12px"
      title="这里配的是员工真实日成本，只有管理总控能看到和修改。没单独配的员工，按项目立项时快照的标准单价算。"
    />

    <div class="cost-head ch-group-title">
      <span>员工日成本档位</span>
      <el-button class="ml-auto" size="small" type="primary" @click="openForm()"
        >新增 / 修改</el-button
      >
    </div>

    <el-table v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="员工" min-width="140">
        <template #default="{ row }">{{ row.nickname || `用户 ${row.user_id}` }}</template>
      </el-table-column>
      <el-table-column label="岗位" width="110" align="center">
        <template #default="{ row }">{{ ROLE_LABELS[row.role_type] ?? row.role_type }}</template>
      </el-table-column>
      <el-table-column label="日成本" width="140" align="right">
        <template #default="{ row }">
          <span class="ch-num">{{ formatMoneyExact(row.daily_cost) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip />
      <template #empty
        ><el-empty description="还没配置员工日成本，结项时按立项快照单价算" :image-size="80"
      /></template>
    </el-table>
    <!-- 改价只管之后：已结项按冻结快照、在建项目按最新单价，两种口径说清楚免得对不上账 -->
    <div v-if="list.length" class="cost-hint">
      已配置
      {{
        list.length
      }}
      人。日成本改动：已结项的项目按结项时冻结的单价，在建项目按这里的当前单价，之后新建的也按当前单价。
    </div>

    <el-dialog v-model="visible" title="员工日成本" width="420px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="员工" required>
          <UserSelect v-model="form.userId" placeholder="选择员工" />
        </el-form-item>
        <el-form-item label="岗位">
          <el-radio-group v-model="form.roleType">
            <el-radio value="dev">研发</el-radio>
            <el-radio value="pm">项目经理</el-radio>
            <el-radio value="impl">实施</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="日成本" required>
          <el-input v-model="form.dailyCost" class="!w-200px"
            ><template #append>元/人天</template></el-input
          >
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import { MemberShareApi, CostProfile } from '@/api/channel/membershare'
import UserSelect from '../components/UserSelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

/**
 * 员工内部日成本档位（二期 §2.4），仅总控可见（菜单权限 channel:member-cost:manage）。
 */
defineOptions({ name: 'ChannelMemberCost' })

const ROLE_LABELS: Record<string, string> = { dev: '研发', pm: '项目经理', impl: '实施' }

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const list = ref<CostProfile[]>([])
const visible = ref(false)
const form = reactive<{
  userId?: number
  roleType: 'dev' | 'pm' | 'impl'
  dailyCost: string | number
  remark: string
}>({
  userId: undefined,
  roleType: 'dev',
  dailyCost: '',
  remark: ''
})

const load = async () => {
  loading.value = true
  try {
    list.value = await MemberShareApi.costProfiles()
  } finally {
    loading.value = false
  }
}

const openForm = () => {
  Object.assign(form, { userId: undefined, roleType: 'dev', dailyCost: '', remark: '' })
  visible.value = true
}

const submit = async () => {
  if (!form.userId) {
    message.warning('请选择员工')
    return
  }
  const cost = Number(String(form.dailyCost).replace(/,/g, ''))
  if (Number.isNaN(cost) || cost <= 0) {
    message.warning('请填写大于 0 的日成本')
    return
  }
  saving.value = true
  try {
    await MemberShareApi.saveCostProfile({
      userId: form.userId,
      roleType: form.roleType,
      dailyCost: cost,
      remark: form.remark || null
    })
    message.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.cost-head {
  margin-bottom: 10px;
}
</style>

<style lang="scss" scoped>
.cost-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
