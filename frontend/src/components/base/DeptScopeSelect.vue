<template>
  <div class="dept-scope-select">
    <el-radio-group
      :model-value="modelValue ?? DEFAULT_DEPT_SCOPE"
      :disabled="disabled"
      @update:model-value="onTypeChange"
    >
      <el-radio v-for="item in DEPT_SCOPE_OPTIONS" :key="item.value" :value="item.value"
        :disabled="disabled || (!isHq && item.value === DEPT_SCOPE_ALL)"
        :title="!isHq && item.value === DEPT_SCOPE_ALL ? '仅总部可配置「全部机构」' : ''">
        {{ item.label }}
      </el-radio>
    </el-radio-group>

    <div v-if="modelValue === DEPT_SCOPE_SPECIFIED" class="dept-scope-select__depts">      <el-tree-select
        :model-value="deptIds"
        :data="deptTree"
        :props="treeProps"
        node-key="value"
        multiple
        show-checkbox
        check-strictly
        clearable
        default-expand-all
        :render-after-expand="false"
        placeholder="请选择适用机构"
        style="width: 100%"
        @update:model-value="onDeptChange"
      />
    </div>

    <p class="dept-scope-select__hint">{{ hintText }}</p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getManageScope } from '@/api/system/dept'
import {
  DEFAULT_DEPT_SCOPE,
  DEPT_SCOPE_ALL,
  DEPT_SCOPE_OPTIONS,
  DEPT_SCOPE_SELF,
  DEPT_SCOPE_SELF_AND_CHILDREN,
  DEPT_SCOPE_SPECIFIED
} from '@/utils/deptScope'

defineOptions({ name: 'DeptScopeSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    deptIds?: number[]
    disabled?: boolean
  }>(),
  {
    modelValue: DEFAULT_DEPT_SCOPE,
    deptIds: () => [],
    disabled: false
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: number]
  'update:deptIds': [value: number[]]
}>()

interface DeptNode {
  id: number
  deptName: string
  children?: DeptNode[]
}

interface ManageScopeNode {
  id: number
  deptName: string
  children?: ManageScopeNode[]
}

interface TreeOption {
  value: number
  label: string
  children?: TreeOption[]
}

const treeProps = { value: 'value', label: 'label', children: 'children' }
const deptTree = ref<TreeOption[]>([])
/** 仅总部可选「全部机构」；指定机构范围由登录人管理范围接口下发 */
const isHq = ref(false)

const hintText = computed(() => {
  switch (props.modelValue) {
    case DEPT_SCOPE_ALL:
      return isHq.value ? '全部机构：全公司所有机构均可使用，请谨慎配置。' : '全部机构：仅总部可配置。'
    case DEPT_SCOPE_SELF:
      return '本机构：仅配置人或当前登录人所属机构可用。'
    case DEPT_SCOPE_SELF_AND_CHILDREN:
      return '本机构及下级：当前机构及其所有下级机构可用（新建默认）。'
    case DEPT_SCOPE_SPECIFIED:
      return '指定机构：仅在勾选的机构内可用，至少选择 1 个机构。'
    default:
      return ''
  }
})

function toTree(nodes: DeptNode[]): TreeOption[] {
  return nodes.map((node) => ({
    value: node.id,
    label: node.deptName,
    children: node.children?.length ? toTree(node.children) : undefined
  }))
}

/** 管理范围树 + 共享末端网点，按 id 去重后合并 */
function buildManageTree(tree: ManageScopeNode[], sharedLeaves: ManageScopeNode[]): TreeOption[] {
  const result = toTree(tree || [])
  const existing = new Set<number>()
  const collect = (nodes: TreeOption[]) => {
    nodes.forEach((node) => {
      existing.add(node.value)
      if (node.children) collect(node.children)
    })
  }
  collect(result)
  const extras = (sharedLeaves || []).filter((node) => !existing.has(node.id))
  if (extras.length) {
    result.push(...toTree(extras))
  }
  return result
}

function onTypeChange(value: string | number | boolean | undefined) {
  emit('update:modelValue', Number(value))
}

function onDeptChange(value: number[] | undefined) {
  emit('update:deptIds', value || [])
}

onMounted(async () => {
  try {
    const scope = await getManageScope()
    isHq.value = scope.scopeType === 'HQ'
    deptTree.value = buildManageTree(
      (scope.tree || []) as unknown as ManageScopeNode[],
      (scope.sharedLeaves || []) as unknown as ManageScopeNode[]
    )
  } catch {
    deptTree.value = []
    isHq.value = false
  }
})
</script>

<style scoped>
.dept-scope-select {
  width: 100%;
}

.dept-scope-select :deep(.el-radio) {
  margin-right: 18px;
}

.dept-scope-select :deep(.el-radio:last-child) {
  margin-right: 0;
}

.dept-scope-select__depts {
  margin-top: 8px;
}

.dept-scope-select__hint {
  margin: 6px 0 0;
  color: var(--color-text-secondary, #8a94a6);
  font-size: 12px;
  line-height: 1.5;
}
</style>
