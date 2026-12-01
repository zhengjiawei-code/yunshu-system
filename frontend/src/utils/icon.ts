import {
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  Check,
  Close,
  Cloudy,
  Document,
  DocumentChecked,
  Download,
  Edit,
  Expand,
  Filter,
  Finished,
  Fold,
  HomeFilled,
  InfoFilled,
  Loading,
  Location,
  Lock,
  Menu as FallbackIcon,
  Money,
  OfficeBuilding,
  Printer,
  Rank,
  Refresh,
  Search,
  Select,
  Setting,
  ShoppingCart,
  Switch,
  SwitchButton,
  TakeawayBox,
  Tickets,
  Upload,
  UploadFilled,
  User,
  Van,
  Warning
} from '@element-plus/icons-vue'
import type { Component } from 'vue'

/**
 * 图标解析：后端只存 Element Plus 图标组件名（如 Setting）。
 *
 * 首屏只内置「现有菜单 + 代码静态引用」的图标，避免把整套 290+ 图标打进首屏包；
 * 菜单管理页打开图标选择器时再动态加载全量图标并注册进来。
 * 未注册的图标回退为 Menu 并在控制台告警，避免整块菜单渲染失败。
 */
const iconMap: Record<string, Component> = {
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  Check,
  Close,
  Cloudy,
  Document,
  DocumentChecked,
  Download,
  Edit,
  Expand,
  Filter,
  Finished,
  Fold,
  HomeFilled,
  InfoFilled,
  Loading,
  Location,
  Lock,
  Menu: FallbackIcon,
  Money,
  OfficeBuilding,
  Printer,
  Rank,
  Refresh,
  Search,
  Select,
  Setting,
  ShoppingCart,
  Switch,
  SwitchButton,
  TakeawayBox,
  Tickets,
  Upload,
  UploadFilled,
  User,
  Van,
  Warning
}

/** 可选择图标白名单：与首屏静态引用保持一致，避免把全量 290+ 图标打进包 */
export const ICON_NAMES = Object.keys(iconMap).sort()

export function resolveIcon(name?: string): Component {
  if (!name) return FallbackIcon
  const icon = iconMap[name]
  if (!icon) {
    console.warn(`[icon] 未找到图标 "${name}"，已回退为 Menu`)
    return FallbackIcon
  }
  return icon
}
