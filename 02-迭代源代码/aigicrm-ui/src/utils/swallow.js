// 有意吞掉一个错误时用它，别再写空的 catch（优化执行计划 S5-1，2026-12-09 先建后用）。
//
// 页面里有一百多处 catch (e) {}。绝大多数是「请求层已经弹过提示，这里没事可做」，空着不算错；
// 但看代码的人分不清「有意吞掉」和「忘了处理」，排查时也看不到被吞掉的是什么。
//
// 用法：在 catch 里调用，写明是在哪一步吞的，别的一行都不用动：
//   try {
//     const res = await getPositionList()
//   } catch (e) {
//     swallow(e, '加载岗位下拉')
//   }
//
// 开发环境（npm run dev、跑测试）会打一条 console.warn，带上这一步的名字和错误本身；
// 生产构建里这段会被整个去掉，不输出、不上报。
// 「生产环境可选上报」没有做；要做的时候只改这一个文件。

/**
 * @param {unknown} error 被吞掉的错误
 * @param {string} [step] 在哪一步吞的，写给人看的短语（如「加载岗位下拉」）
 * @returns {undefined}
 */
export function swallow(error, step) {
  if (import.meta.env.DEV) {
    console.warn(`[swallow] ${step || '（没写是哪一步）'}`, error)
  }
}
