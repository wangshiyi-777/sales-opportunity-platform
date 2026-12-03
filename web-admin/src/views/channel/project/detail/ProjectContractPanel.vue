<template>
  <section v-if="isGroupTab('contract')" id="opp-section-contract" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">合同 {{ contracts.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:create']"
          @click="emit('add', 'upstream')"
        >
          <Icon icon="ep:document" class="mr-4px" /> 登记渠道/客户合同
        </el-button>
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:create']"
          @click="emit('add', 'own')"
        >
          <Icon icon="ep:document-add" class="mr-4px" /> 新建本方合同
        </el-button>
        <el-button
          v-if="showArchive"
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:update']"
          @click="emit('archive')"
        >
          <Icon icon="ep:upload-filled" class="mr-4px" /> 上传盖章合同
        </el-button>
      </span>
    </div>
    <el-table v-if="contracts.length" :data="contracts" :stripe="true" size="small">
      <el-table-column label="名称" align="left" prop="name" min-width="180" />
      <el-table-column label="类型" align="center" prop="kind">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="基础金额" align="right" prop="amount" min-width="120">
        <template #default="scope">{{ formatWan(scope.row.amount) }}</template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="260" fixed="right">
        <template #default="scope">
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            v-hasPermi="['channel:contract:update']"
            @click="emit('edit', scope.row.id)"
          >
            编辑
          </el-button>
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            v-hasPermi="['channel:contract:update']"
            @click="emit('party', scope.row)"
          >
            签署主体
          </el-button>
          <el-button
            v-if="['draft', 'pending_sign'].includes(scope.row.status)"
            link
            type="primary"
            v-hasPermi="['channel:contract:change-status']"
            @click="emit('status', scope.row)"
          >
            {{ contractActionLabel(scope.row.status) }}
          </el-button>
          <el-button
            v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
            link
            type="primary"
            v-hasPermi="['channel:receivable-plan:create']"
            @click="emit('addPlan', scope.row.id)"
          >
            加应收
          </el-button>
          <!-- 18. 按年合同：已签的也能补标，到期前提醒续签与开票 -->
          <el-button
            v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
            link
            :type="scope.row.annual ? 'success' : 'info'"
            v-hasPermi="['channel:contract:update']"
            @click="emit('annual', scope.row)"
          >
            {{ scope.row.annual ? '按年合同' : '设为按年' }}
          </el-button>
          <el-dropdown
            v-if="scope.row.status === 'signed'"
            v-hasPermi="['channel:contract:change-status']"
            trigger="click"
            @command="emit('command', $event, scope.row)"
          >
            <el-button link type="primary">
              更多<Icon icon="ep:arrow-down" class="ml-2px" />
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  command="terminate"
                  v-hasPermi="['channel:contract:change-status']"
                >
                  终止
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { Contract } from '@/api/channel/contract'
import { DICT_TYPE } from '@/utils/dict'
import { formatWan } from '../../components/useChannelFormat'

/** 「签」组：合同列表（上传盖章入口只在「签」组出现，与旧逻辑一致） */
defineOptions({ name: 'ProjectContractPanel' })

defineProps<{
  contracts: Contract[]
  isGroupTab: (tab: string) => boolean
  showArchive?: boolean
}>()
const emit = defineEmits<{
  add: [kind: 'own' | 'upstream']
  edit: [id: number]
  party: [row: Contract]
  status: [row: Contract]
  addPlan: [contractId: number]
  annual: [row: Contract]
  command: [command: string, row: Contract]
  archive: []
}>()

const CONTRACT_ACTION: Record<string, string> = {
  draft: '提交签署',
  pending_sign: '标记签署',
  signed: '终止'
}
const contractActionLabel = (status?: string) => CONTRACT_ACTION[status ?? ''] ?? '状态'
</script>

<style scoped src="./section.css"></style>
