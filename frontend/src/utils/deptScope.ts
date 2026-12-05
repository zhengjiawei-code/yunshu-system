/**
 * 全项目统一的「使用范围」四档枚举。
 * 任何带使用范围/适用范围/可见范围的配置都必须复用本文件，不得自定义。
 */
export const DEPT_SCOPE_ALL = 1
export const DEPT_SCOPE_SELF = 2
export const DEPT_SCOPE_SELF_AND_CHILDREN = 3
export const DEPT_SCOPE_SPECIFIED = 4

export const DEPT_SCOPE_OPTIONS = [
  { value: DEPT_SCOPE_ALL, label: '全部机构' },
  { value: DEPT_SCOPE_SELF, label: '本机构' },
  { value: DEPT_SCOPE_SELF_AND_CHILDREN, label: '本机构及下级' },
  { value: DEPT_SCOPE_SPECIFIED, label: '指定机构' }
] as const

/** 新建配置的默认范围 */
export const DEFAULT_DEPT_SCOPE = DEPT_SCOPE_SELF_AND_CHILDREN

export function deptScopeLabel(scope?: number | null): string {
  const matched = DEPT_SCOPE_OPTIONS.find((item) => item.value === scope)
  // 存量数据没有范围配置时按「全部机构」展示，保证历史行为不变坏
  return matched?.label || '全部机构'
}

export function deptScopeText(scope?: number | null, deptNames?: string[] | null): string {
  if (scope === DEPT_SCOPE_SPECIFIED) {
    return deptNames && deptNames.length ? deptNames.join('、') : '指定机构（未配置）'
  }
  return deptScopeLabel(scope)
}
