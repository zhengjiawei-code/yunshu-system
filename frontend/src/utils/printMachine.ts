/** 本机打印配置标识：localStorage 持久化，cookie 丢失/重开浏览器后仍能找回同一台机器的绑定。 */
const STORAGE_KEY = 'yunshu_print_machine_key'

function newKey(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0
    const v = c === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

export function printMachineKey(): string {
  let key = localStorage.getItem(STORAGE_KEY)
  if (!key) {
    key = newKey()
    localStorage.setItem(STORAGE_KEY, key)
  }
  return key
}
