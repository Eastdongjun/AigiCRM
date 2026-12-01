// 【D3 登记 2026-12-01】阅读器冒烟以真实工号账号(TY004)为主语, 待专用夹具账号建立后更换
// (人员契约路径豁免中, 见 check-no-hardcoded-persons.py; token 经 /tmp 文件注入不入库)
import automator from 'miniprogram-automator'
import fs from 'node:fs'
const u=JSON.parse(fs.readFileSync('/tmp/mp_ty004_token.json','utf8')); const meta=JSON.parse(fs.readFileSync('/tmp/mp-ty004-book.json','utf8'))
const KEY='AIGICRM_TOKEN::http://111.229.37.220'; const sleep=ms=>new Promise(r=>setTimeout(r,ms))
const mini=await automator.launch({cliPath:'/Applications/wechatwebdevtools.app/Contents/MacOS/cli',projectPath:'/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm/source/02-迭代源代码/aigicrm-miniprogram',port:9438,timeout:180000,trustProject:true})
try{
 await mini.evaluate(({key,token})=>{wx.setStorageSync(key,token);const a=getApp();a.globalData.currentUser=null;a.globalData.permissions=[];a.globalData.permissionRefreshPromise=null;a.onShow()},{key:KEY,token:u.token}); await sleep(2500)
 const g=await mini.evaluate(()=>{const a=getApp().globalData;return {user:a.currentUser&&a.currentUser.username,roles:a.currentUser&&a.currentUser.roles,scope:a.dataScope,perms:(a.permissions||[]).length,base:a.apiBaseUrl}})
 await mini.reLaunch(`/pages/fabushi/reader/index?bookId=${meta.bookId}&pdfFileId=${meta.fileId}&title=TY004-MP`); await sleep(4500)
 const p=await mini.currentPage(); const d=await p.data().catch(()=>null)||{}
 console.log(JSON.stringify({global:g,route:p.path,src:(d.src||'').slice(0,500),hasTicket:(d.src||'').includes('ticket='),hasReader:(d.src||'').includes('mp-fabushi-reader')},null,1))
 await mini.screenshot({path:'/tmp/ty004-mp-reader-20261122.png'}).catch(()=>{})
}finally{try{await mini.evaluate(({key})=>{try{wx.removeStorageSync(key)}catch(e){}},{key:KEY})}catch(e){};try{await mini.disconnect()}catch(e){}}
