import { defineStore } from 'pinia'

export interface TagView {
  key: string
  path: string
  fullPath: string
  title: string
}

const STORAGE_KEY = 'yunshu_tags_view'
const HOME_PATH = '/dashboard'

/** 不写标签栏的路由：首页只保留面包屑，作业页等只借道路由；旧版本可能已缓存，读取时直接丢弃 */
const HIDDEN_TAG_PATHS = [HOME_PATH, '/transport/loading/unload']

/** 关闭最后一个业务标签后回到首页（不作为标签展示） */
const HOME_VIEW: TagView = {
  key: HOME_PATH,
  path: HOME_PATH,
  fullPath: HOME_PATH,
  title: '首页'
}

function semanticKey(path: string) {
  return path.split('?')[0].split('#')[0]
}

function readCache(): TagView[] {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return []
    const list = JSON.parse(raw)
    if (!Array.isArray(list)) return []
    const seen = new Set<string>()
    const valid = list.filter((tag: TagView) => {
      const key = semanticKey(tag.key)
      if (!key || key === HOME_PATH || seen.has(key)) return false
      if (HIDDEN_TAG_PATHS.includes(tag.path)) return false
      seen.add(key)
      return true
    })
    // 历史缓存里的首页/作业页标签直接回写清掉，避免老用户刷新后仍残留
    if (valid.length !== list.length) {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(valid))
    }
    return valid
  } catch {
    return []
  }
}

export const useTagsStore = defineStore('tags', {
  state: () => ({
    visitedViews: readCache()
  }),
  actions: {
    persist() {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(this.visitedViews))
    },
    addView(view: { path: string; fullPath: string; title: string }) {
      if (!view.path || view.path === '/login' || view.path === HOME_PATH) return
      const skeleton = semanticKey(view.fullPath)
      const existing = this.visitedViews.find((tag) => semanticKey(tag.key) === skeleton)
      if (existing) {
        existing.key = view.fullPath
        existing.fullPath = view.fullPath
        existing.path = view.path
        existing.title = view.title || existing.title
        this.persist()
        return
      }
      this.visitedViews.push({
        key: view.fullPath,
        path: view.path,
        fullPath: view.fullPath,
        title: view.title
      })
      this.persist()
    },
    /** 删除指定路径的所有标签（作业页等不写标签栏的路由进入时清理残留） */
    dropViewByPath(path: string) {
      const before = this.visitedViews.length
      this.visitedViews = this.visitedViews.filter((tag) => tag.path !== path)
      if (this.visitedViews.length !== before) this.persist()
    },
    /** 删除标签，返回删除后应该跳转的标签（不需要跳转时返回 null） */
    delView(key: string): TagView | null {
      const index = this.visitedViews.findIndex((tag) => tag.key === key)
      if (index === -1) return null
      this.visitedViews.splice(index, 1)
      this.persist()
      return this.visitedViews[index] || this.visitedViews[index - 1] || HOME_VIEW
    },
    delOthers(key: string) {
      this.visitedViews = this.visitedViews.filter((tag) => tag.key === key)
      this.persist()
    },
    delAll() {
      this.visitedViews = []
      sessionStorage.removeItem(STORAGE_KEY)
    },
    reset() {
      this.visitedViews = []
      sessionStorage.removeItem(STORAGE_KEY)
    }
  }
})
