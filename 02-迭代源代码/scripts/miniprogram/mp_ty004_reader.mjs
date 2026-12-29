// 阅读器冒烟（小程序开发者工具）：token 与书目元数据从环境变量指定的文件注入，脚本内不写死账号（人员契约 check-no-hardcoded-persons.py）
// 用法：MP_SMOKE_TOKEN_FILE=/tmp/mp_smoke_token.json MP_SMOKE_BOOK_FILE=/tmp/mp_smoke_book.json \
//       [MP_SMOKE_TITLE=reader-smoke] [MP_SMOKE_SHOT=/tmp/mp-smoke-reader.png] node scripts/miniprogram/mp_ty004_reader.mjs
// 账号主语由外部登录后写入 TOKEN_FILE（不入库）。
import automator from 'miniprogram-automator'
import fs from 'node:fs'
import { baseUrl, devtoolsCli, mpProjectPath } from './_env.mjs'
const TOKEN_FILE=process.env.MP_SMOKE_TOKEN_FILE||'/tmp/mp_smoke_token.json'
const BOOK_FILE=process.env.MP_SMOKE_BOOK_FILE||'/tmp/mp_smoke_book.json'
const TITLE=process.env.MP_SMOKE_TITLE||'reader-smoke'
const SHOT=process.env.MP_SMOKE_SHOT||'/tmp/mp-smoke-reader.png'
const u=JSON.parse(fs.readFileSync(TOKEN_FILE,'utf8')); const meta=JSON.parse(fs.readFileSync(BOOK_FILE,'utf8'))
const KEY='AIGICRM_TOKEN::' + baseUrl(); const sleep=ms=>new Promise(r=>setTimeout(r,ms))
const mini=await automator.launch({cliPath: devtoolsCli(), projectPath: mpProjectPath(),port:9438,timeout:180000,trustProject:true})
try{
 await mini.evaluate(({key,token})=>{wx.setStorageSync(key,token);const a=getApp();a.globalData.currentUser=null;a.globalData.permissions=[];a.globalData.permissionRefreshPromise=null;a.onShow()},{key:KEY,token:u.token}); await sleep(2500)
 const g=await mini.evaluate(()=>{const a=getApp().globalData;return {user:a.currentUser&&a.currentUser.username,roles:a.currentUser&&a.currentUser.roles,scope:a.dataScope,perms:(a.permissions||[]).length,base:a.apiBaseUrl}})
 await mini.reLaunch(`/pages/fabushi/reader/index?bookId=${meta.bookId}&pdfFileId=${meta.fileId}&title=${encodeURIComponent(TITLE)}`); await sleep(4500)
 const p=await mini.currentPage(); const d=await p.data().catch(()=>null)||{}
 console.log(JSON.stringify({global:g,route:p.path,src:(d.src||'').slice(0,500),hasTicket:(d.src||'').includes('ticket='),hasReader:(d.src||'').includes('mp-fabushi-reader')},null,1))
 await mini.screenshot({path:SHOT}).catch(()=>{})
}finally{try{await mini.evaluate(({key})=>{try{wx.removeStorageSync(key)}catch(e){}},{key:KEY})}catch(e){};try{await mini.disconnect()}catch(e){}}
