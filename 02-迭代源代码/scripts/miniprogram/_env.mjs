// 小程序自动化脚本公用环境解析（2026-12-29）：被测地址 / 开发者工具 CLI / 工程路径 一律从环境变量读取，不写死本机地址与路径
//   AIGI_BASE_URL             被测环境地址（如 http://<测试服host>）；缺省回退 ~/.aigicrm-deploy.env 的 TEST_HOST
//   AIGICRM_MP_DEVTOOLS_CLI   微信开发者工具 cli 可执行文件路径（launch 脚本必需）
//   AIGICRM_MP_PROJECT_PATH   小程序工程路径（缺省 = 仓库内 aigicrm-miniprogram）
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const REPO_ROOT = path.resolve(HERE, '..', '..')

function loadEnvFile(p) {
  if (!fs.existsSync(p)) return {}
  const out = {}
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/)
    if (m) out[m[1]] = m[2].replace(/^["']|["']$/g, '')
  }
  return out
}

export const deployEnv = loadEnvFile(path.join(os.homedir(), '.aigicrm-deploy.env'))

export function baseUrl() {
  const fromEnv = (process.env.AIGI_BASE_URL || '').trim()
  if (fromEnv) return fromEnv.replace(/\/$/, '')
  if (deployEnv.TEST_HOST) return ('http://' + deployEnv.TEST_HOST).replace(/\/$/, '')
  console.error('BLOCKED: 缺少 AIGI_BASE_URL（被测环境地址，如 http://<测试服host>）或 ~/.aigicrm-deploy.env 的 TEST_HOST')
  process.exit(2)
}

export function devtoolsCli() {
  const v = (process.env.AIGICRM_MP_DEVTOOLS_CLI || '').trim()
  if (!v) {
    console.error('BLOCKED: 缺少环境变量 AIGICRM_MP_DEVTOOLS_CLI（微信开发者工具 cli 可执行文件路径）')
    process.exit(2)
  }
  return v
}

export function mpProjectPath() {
  return (process.env.AIGICRM_MP_PROJECT_PATH || path.join(REPO_ROOT, 'aigicrm-miniprogram')).trim()
}

export function tokenKey() {
  return 'AIGICRM_TOKEN::' + baseUrl()
}
