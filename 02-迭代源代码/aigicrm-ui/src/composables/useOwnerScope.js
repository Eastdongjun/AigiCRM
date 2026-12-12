import { getCurrentInstance } from 'vue'

/**
 * 把「用着这个组件的那层模板」的 scoped 样式标记取出来，给组件里面替页面画的元素用
 * （PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA-20261212，ProTable 和 CrudDialog 共用）。
 *
 * 页面写着 scoped 样式时，页面模板里的元素都带着页面自己的 data-v-… 属性，页面的样式规则（.my-table { … }）靠它才生效。
 * Vue 会把这个标记传给子组件的根元素——但只传给「一个根」的组件。ProTable 是并排的几个根，CrudDialog 的底栏在根的里面，
 * 都传不到。组件把这里取出来的对象 v-bind 到替页面画的元素上，它们身上的属性就和页面里直接写时一模一样
 * （仓库里有 7 个页面的 scoped 规则直接选中表格或分页条的根元素，靠的就是这个属性）。
 *
 * 返回的是给 v-bind 用的对象；页面没有 scoped 样式时是空对象。
 */
export function useOwnerScope() {
  // slotScopeIds 是「写在别的组件插槽里」时 Vue 给的插槽那一层的标记（属性名带 -s）：运行时有，类型定义里没写，所以按 any 取
  const own = /** @type {any} */ (getCurrentInstance()?.vnode)
  const attrs = {}
  for (const id of [own?.scopeId, ...(own?.slotScopeIds || [])]) if (id) attrs[id] = ''
  return attrs
}
