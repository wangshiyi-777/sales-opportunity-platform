import { readFile } from 'node:fs/promises'
import path from 'node:path'

export async function adaptChannelCodegen(outputDirectory, repositoryRoot) {
  const manifest = JSON.parse(await readFile(path.join(outputDirectory, 'manifest.json'), 'utf8'))
  const files = new Map()
  const editable = new Set(['channel_party', 'channel_party_contact', 'channel_reminder_rule'])
  const manifestRecords = []
  const numericTypes = new Set(['Long', 'Integer', 'BigDecimal', 'Double'])
  const dictionaries = new Set()
  let errors = 'package com.company.sales.module.channel.enums;\n\nimport com.company.sales.framework.common.exception.ErrorCode;\n\npublic interface ErrorCodeConstants {\n'
  for (const entry of manifest) {
    const table = entry.table
    const className = table.className
    const writable = editable.has(table.tableName)
    const columns = entry.columns
    const metadata = new Map(entry.databaseColumns.map(column => [column.name, column]))
    const errorName = table.tableName.slice(8).toUpperCase() + '_NOT_EXISTS'
    const errorCode = 1020000000 + table.id * 1000
    errors += `    ErrorCode ${errorName} = new ErrorCode(${errorCode}, "${table.classComment}不存在");\n`
    const integrated = []
    for (const relative of entry.files) {
      if (relative.includes('ErrorCodeConstants_') || relative === 'sql/sql.sql') continue
      if (!writable && relative.endsWith('Form.vue')) continue
      let content = await readFile(path.join(outputDirectory, table.tableName, relative), 'utf8')
      let destination
      if (relative.startsWith('sales-module-channel/')) destination = path.join(repositoryRoot, 'backend', relative)
      else if (relative.startsWith('sales-ui-admin-vue3/')) destination = path.join(repositoryRoot, 'web-admin', relative.slice('sales-ui-admin-vue3/'.length))
      else throw new Error(`Unexpected generated path: ${relative}`)
      content = content.replace(/\s*\/\/ TODO[^\n]*/g, '')
      content = content.replace(/\s*\* 枚举 \{@link TODO[^\n]*/g, '')
      if (relative.endsWith('.java')) {
        if (/\bLocalDate\b/.test(content) && !content.includes('import java.time.LocalDate;')) content = content.replace(/(package [^;]+;)/, '$1\n\nimport java.time.LocalDate;')
        if (relative.endsWith('DO.java')) {
          content = content.replace('import com.company.sales.framework.mybatis.core.dataobject.BaseDO;', 'import com.company.sales.framework.tenant.core.db.TenantBaseDO;').replace('extends BaseDO', 'extends TenantBaseDO')
          content = content.replace(/^@KeySequence[^\n]*\n/m, '')
        }
        if (relative.endsWith('Controller.java')) {
          content = content.replace(/@PreAuthorize\("(@ss\.hasPermission\('[^']+'\))"\)/g, '@PreAuthorize("@ss.hasRole(\'super_admin\') and $1")')
          if (!writable) content = content.slice(0, content.indexOf('    @PostMapping')) + content.slice(content.indexOf('    @GetMapping("/get")'))
          else {
            const requestType = `${className}SaveReqVO`
            content = content.replace(`create${className}(@Valid @RequestBody ${requestType} createReqVO) {`, `create${className}(@Valid @RequestBody ${requestType} createReqVO) {\n        createReqVO.setId(null);`)
            content = content.replace(`update${className}(@Valid @RequestBody ${requestType} updateReqVO) {`, `update${className}(@Valid @RequestBody ${requestType} updateReqVO) {\n        if (updateReqVO.getId() == null) {\n            throw com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception(\n                    com.company.sales.module.channel.enums.ErrorCodeConstants.UPDATE_ID_REQUIRED);\n        }`)
          }
        }
        if (!writable && relative.endsWith('ServiceImpl.java')) {
          const start = content.indexOf('    @Override\n    public Long create')
          const end = content.indexOf(`    @Override\n    public ${className}DO get`)
          if (start < 0 || end < 0) throw new Error(`Unexpected service implementation ${relative}`)
          content = content.slice(0, start) + content.slice(end)
        }
        if (!writable && relative.endsWith('Service.java')) {
          const start = content.indexOf('    /**')
          const end = content.indexOf('    /**\n     * 获得')
          if (start < 0 || end < 0) throw new Error(`Unexpected service interface ${relative}`)
          content = content.slice(0, start) + content.slice(end)
        }
        if (relative.endsWith('SaveReqVO.java')) {
          for (const column of columns) {
            const raw = metadata.get(column.columnName)
            if (!column.createOperation && !column.updateOperation) continue
            let validation = ''
            if (column.javaType === 'String' && raw.maxLength && raw.maxLength <= 65535) validation += `    @Size(max = ${raw.maxLength}, message = "${column.columnComment}长度超限")\n`
            if (column.columnName === 'threshold_days') validation += '    @Min(value = 0, message = "提醒阈值不能为负数")\n'
            if (column.columnName === 'repeat_interval_days') validation += '    @Min(value = 1, message = "重复提醒间隔至少为一天")\n'
            if (column.columnName === 'email') validation += '    @Email(message = "邮箱格式不正确")\n'
            if (column.columnName === 'owner_user_id' || column.columnName === 'party_id') validation += '    @Positive(message = "关联编号必须大于零")\n'
            if (validation) content = content.replace(`    private ${column.javaType} ${column.javaField};`, validation + `    private ${column.javaType} ${column.javaField};`)
          }
        }
        const seenImports = new Set()
        content = content.split('\n').filter(line => {
          if (!line.startsWith('import ')) return true
          if (seenImports.has(line)) return false
          seenImports.add(line)
          return true
        }).join('\n')
      }
      if (relative.endsWith('index.ts')) {
        content = content.replace(/^import type \{ Dayjs \} from 'dayjs';\n/m, '')
        const declarationStart = content.indexOf(`export interface ${className} {`)
        const closing = /\n\s*}/.exec(content.slice(declarationStart))
        const declarationEnd = closing ? declarationStart + closing.index + closing[0].length : -1
        if (declarationStart < 0 || declarationEnd < 0) throw new Error(`Unexpected API interface ${relative}`)
        const fields = columns.filter(column => column.listOperationResult || column.createOperation || column.updateOperation).map(column => {
          let type = numericTypes.has(column.javaType) ? 'number' : column.javaType === 'Boolean' ? 'boolean' : 'string'
          if (column.nullable) type += ' | null'
          return `  ${column.javaField}?: ${type}`
        })
        content = content.slice(0, declarationStart) + `export interface ${className} {\n${fields.join('\n')}\n}` + content.slice(declarationEnd)
        if (!writable) content = content.slice(0, content.indexOf('  // 新增')) + content.slice(content.indexOf('  // 导出'))
      }
      if (relative.endsWith('index.vue')) {
        content = content.replace(`defineOptions({ name: '${className}' })`, `defineOptions({ name: 'Channel${className}' })`)
        content = content.replace(/^import \{ isEmpty \} from '@\/utils\/is'\n/m, '')
        if (!writable) {
          content = content.replace(/\s*<el-button\b[^>]*@click="openForm\('create'\)"[\s\S]*?<\/el-button>/, '')
          content = content.replace(/\s*<el-table-column label="操作"[\s\S]*?<\/el-table-column>/, '')
          content = content.replace(/\s*<!-- 表单弹窗：添加\/修改 -->\s*<[^>]+Form ref="formRef" @success="getList" \/>/, '')
          content = content.replace(/^import \w+Form from '\.\/\w+Form.vue'\n/m, '')
          content = content.replace(/^const \{ t \} = useI18n\(\).*\n/m, '')
          const start = content.indexOf('/** 添加/修改操作 */')
          const end = content.indexOf('/** 导出按钮操作 */')
          if (start < 0 || end < 0) throw new Error(`Unexpected readonly list ${relative}`)
          content = content.slice(0, start) + content.slice(end)
        }
        for (const column of columns) {
          if (!column.listOperation || !numericTypes.has(column.javaType)) continue
          content = content.replace(new RegExp(`<el-input\\s+v-model="queryParams\\.${column.javaField}"[\\s\\S]*?\\/>`), `<el-input-number v-model="queryParams.${column.javaField}" :controls="false" :min="1" class="!w-240px" />`)
        }
      }
      if (relative.endsWith('Form.vue')) {
        content = content.replace('label-width="100px"', 'label-width="160px"')
        const initial = []
        for (const column of columns.filter(column => column.createOperation || column.updateOperation)) {
          const raw = metadata.get(column.columnName)
          let value = 'undefined'
          if (raw.default !== null && raw.default !== undefined && !column.primaryKey) {
            if (column.javaType === 'Boolean') value = String(raw.default).includes('1') ? 'true' : 'false'
            else if (numericTypes.has(column.javaType)) value = raw.default
            else value = JSON.stringify(raw.default)
          }
          if (column.javaField === 'notifyChannels') value = `'["internal_task"]'`
          if (column.javaField === 'ownerUserId') value = 'useUserStore().getUser.id'
          initial.push(`  ${column.javaField}: ${value}`)
          if (numericTypes.has(column.javaType) && !column.primaryKey) {
            content = content.replace(new RegExp(`<el-input v-model="formData\\.${column.javaField}"[^>]*\\/>`), `<el-input-number v-model="formData.${column.javaField}" :min="${column.javaField === 'thresholdDays' ? 0 : 1}" :controls="false" />`)
          }
          if (column.javaType === 'Boolean') {
            content = content.replace(new RegExp(`<el-select v-model="formData\\.${column.javaField}"[\\s\\S]*?<\\/el-select>`), `<el-switch v-model="formData.${column.javaField}" />`)
          }
          if (column.javaField === 'notifyChannels' || column.javaField === 'parameters') {
            content = content.replace(new RegExp(`<el-input v-model="formData\\.${column.javaField}"[^>]*\\/>`), `<el-input v-model="formData.${column.javaField}" type="textarea" />`)
          }
        }
        content = content.replace(/const formData = ref\(\{[\s\S]*?\}\)/, `const formData = ref<${className}>({\n${initial.join(',\n')}\n})`)
        content = content.replace(/formData\.value = \{[\s\S]*?\n  \}/, `formData.value = {\n${initial.map(line => '  ' + line).join(',\n')}\n  }`)
        if (columns.some(column => column.javaField === 'ownerUserId')) content = content.replace('<script setup lang="ts">', '<script setup lang="ts">\nimport { useUserStore } from \'@/store/modules/user\'')
        content = content.replace(/import \{ ([^}]+) \} from '@\/utils\/dict'/, (line, imports) => {
          const used = imports.split(',').map(name => name.trim()).filter(name => name === 'DICT_TYPE' || content.split(name).length > 2)
          return used.length > 1 ? `import { ${used.join(', ')} } from '@/utils/dict'` : ''
        })
      }
      for (const column of columns) if (column.dictType) dictionaries.add(column.dictType)
      if (/\bTODO\b|\$\{table\.|请选择字典生成/.test(content)) throw new Error(`Unresolved generated placeholder ${relative}`)
      files.set(destination, content.trimEnd() + '\n')
      integrated.push(path.relative(repositoryRoot, destination))
    }
    manifestRecords.push({ table: table.tableName, className, businessName: table.businessName, access: writable ? 'admin-crud' : 'admin-readonly', nativeFiles: entry.files, integratedFiles: integrated })
  }
  errors += '    ErrorCode UPDATE_ID_REQUIRED = new ErrorCode(1020099000, "修改时必须提供编号");\n'
  errors += '    ErrorCode RECORD_REFERENCED = new ErrorCode(1020099001, "记录已被业务数据引用，请停用或解除关系后操作");\n'
  errors += '    ErrorCode INVALID_CONFIGURATION = new ErrorCode(1020099002, "配置内容或关联用户无效");\n}\n'
  files.set(path.join(repositoryRoot, 'backend/sales-module-channel/src/main/java/com/company/sales/module/channel/enums/ErrorCodeConstants.java'), errors)
  files.set(path.join(repositoryRoot, 'docs/development/channel-codegen-manifest.json'), JSON.stringify({ engine: 'CodegenBuilder + CodegenEngine', frontType: 20, voType: 10, tables: manifestRecords }, null, 2) + '\n')
  return { files, dictionaries: [...dictionaries], manifest }
}
