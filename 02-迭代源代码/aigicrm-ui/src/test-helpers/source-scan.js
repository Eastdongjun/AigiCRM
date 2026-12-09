// 给「扫源码找某种写法」的防复发钉用的小工具（utils/role-codes.spec.js、components/OrgTreeSelectSourcePin.spec.js 里各有一颗）。
// 做四件事：列出要扫的文件、在一段源码里按行跑规则、把一组文件的命中汇总起来、数某个写法出现了几处。
import { readdirSync, readFileSync } from 'node:fs'
import { join, relative } from 'node:path'

/**
 * 列出一棵目录树里的源码文件（.vue / .js / .ts / .jsx / .tsx，不含 .spec.js）
 * @param {string} root 目录的绝对路径
 * @param {{ exclude?: (rel: string, name: string) => boolean }} [options] 不扫的文件，回调收到相对 root 的路径和文件名
 * @returns {string[]} 相对 root 的路径，已排序
 */
export function listSourceFiles(root, options = {}) {
  const skip = options.exclude || (() => false)
  return readdirSync(root, { recursive: true, withFileTypes: true })
    .filter((entry) => entry.isFile())
    .map((entry) => relative(root, join(entry.parentPath, entry.name)))
    .filter((rel) => !rel.endsWith('.spec.js') && !skip(rel, rel.split('/').pop() || ''))
    .filter((rel) => /\.(vue|js|ts|jsx|tsx)$/.test(rel))
    .sort((a, b) => a.localeCompare(b))
}

/**
 * 一段源码里命中规则的地方
 * @param {string} source 一段源码
 * @param {Array<{ name: string, re: RegExp }>} rules 规则：名字给人看，正则按行去匹配
 * @returns {string[]} 每个命中写成「规则名 @行号」，行号从 1 起
 */
export function findInSource(source, rules) {
  return source.split('\n').flatMap((line, index) =>
    rules.filter((rule) => rule.re.test(line)).map((rule) => `${rule.name} @${index + 1}`))
}

/**
 * 扫一组文件，只留下有命中的
 * @param {string} root 目录的绝对路径
 * @param {string[]} files 相对 root 的路径
 * @param {Array<{ name: string, re: RegExp }>} rules
 * @returns {Record<string, string[]>} 文件的相对路径 → 命中
 */
export function findInFiles(root, files, rules) {
  /** @type {Record<string, string[]>} */
  const found = {}
  for (const file of files) {
    const hits = findInSource(readFileSync(join(root, file), 'utf8'), rules)
    if (hits.length > 0) found[file] = hits
  }
  return found
}

/**
 * 一段源码里某个写法出现了几次（整段里数，一行里出现两次也算两次）
 * @param {string} source 一段源码
 * @param {{ re: RegExp }} rule 只用它的写法
 * @returns {number}
 */
export function countInSource(source, rule) {
  return [...source.matchAll(new RegExp(rule.re.source, 'g'))].length
}

/**
 * 一组文件里某个写法一共几处、出现在几个文件里
 * @param {string} root 目录的绝对路径
 * @param {string[]} files 相对 root 的路径
 * @param {{ re: RegExp }} rule
 * @returns {{ tags: number, files: number }}
 */
export function countInFiles(root, files, rule) {
  let tags = 0
  let withTag = 0
  for (const file of files) {
    const found = countInSource(readFileSync(join(root, file), 'utf8'), rule)
    tags += found
    if (found > 0) withTag += 1
  }
  return { tags, files: withTag }
}
