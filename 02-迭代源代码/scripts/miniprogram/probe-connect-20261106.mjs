import { mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
const automator = require('miniprogram-automator')
import { devtoolsCli, mpProjectPath } from './_env.mjs'

mkdirSync('/tmp/mp-debug-shots', { recursive: true })
const mini = await automator.launch({
  cliPath: devtoolsCli(),
  projectPath: mpProjectPath(),
  port: 9424,
  timeout: 120000
})
console.log('connected')
const page = await mini.currentPage()
console.log('current:', page && page.path)
await mini.screenshot({ path: '/tmp/mp-debug-shots/0-probe.png' })
console.log('PROBE_OK')
mini.disconnect()
