// 【FABUSHI-DELTA-20261212 C16 · R7c · D12】系统名称里的「{生肖}」按当天换成当年的生肖。
//
// 反馈：「系统名字 有必要修改成运筹羊年了。PC 端和微信小程序都改」。名称存成「运筹{生肖}年」，显示时按当天换——
// 每年公历 1 月 1 日自己换，以后不用为了改名字发版本。按公历换年、不看农历（D12），哪一天换年才是确定的。
//
// PC 那边名称在「基础设置」里，由后端读出来时换（ZodiacNameResolver）；小程序显示的名字写在本包里（config.env.appName），
// 所以在这里换。两边是同一个算法，改一边要一起改。
// 法务三页（关于系统 / 用户协议 / 隐私政策）不跟：那里的名称是全称，不按年换。
const config = require('../config/env')

/** 名称模板里的占位符 */
const PLACEHOLDER = '{生肖}'

// 子鼠、丑牛、寅虎、卯兔、辰龙、巳蛇、午马、未羊、申猴、酉鸡、戌狗、亥猪
const ZODIAC = ['鼠', '牛', '虎', '兔', '龙', '蛇', '马', '羊', '猴', '鸡', '狗', '猪']

/** 这一天的生肖，按这一天的公历年份算（没给日期、或日期无效时按今天） */
function zodiacOf(date) {
  const d = date instanceof Date && !Number.isNaN(date.getTime()) ? date : new Date()
  const year = d.getFullYear()
  return ZODIAC[((year - 4) % 12 + 12) % 12]
}

/** 把 text 里的占位符全部换成这一天的生肖。没有占位符的原样返回；空值原样返回，不抛错 */
function resolveName(text, date) {
  if (typeof text !== 'string' || !text.includes(PLACEHOLDER)) return text
  return text.split(PLACEHOLDER).join(zodiacOf(date))
}

/** 现在应该显示的系统名称（config.env.appName 当模板；模板是空的就用通称） */
function brandName(date) {
  return resolveName(config.appName, date) || '市场资源管理系统'
}

module.exports = { PLACEHOLDER, ZODIAC, zodiacOf, resolveName, brandName }
