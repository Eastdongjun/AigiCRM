<template>
  <!-- 【2026-12-29 按模块看板】统计分析 = 按模块命名的看板集合（客户/文件/四项激励/法布施/人员/学分/公海/审批/任务/提醒），
       每个看板按对应模块查看权限显隐、按对应模块数据范围取数 -->
  <div v-loading="pageLoading" class="statistics-page">
    <div class="stat-head">
      <div>
        <div class="stat-head-title">统计分析</div>
        <div class="stat-head-sub">按业务模块查看对应看板</div>
      </div>
      <div class="head-filters">
        <template v-if="showYearFilter">
          <span class="head-flbl">年份</span>
          <el-select v-model="filterYear" size="small" class="head-select narrow">
            <el-option v-for="y in yearOptions" :key="y" :label="y + '年'" :value="y" />
          </el-select>
        </template>
        <template v-if="showDeptFilter">
          <span class="head-flbl">部门</span>
          <OrgTreeSelect v-model="filterOffice" :data="officeList" placeholder="选择部门（含全部子部门）" size="small" class="head-select" />
        </template>
        <template v-if="activeTab === 'fabushi'">
          <span class="head-flbl">周期</span>
          <el-select v-model="fabushiPeriod" size="small" class="head-select narrow">
            <el-option value="week" label="本周" />
            <el-option value="month" label="本月" />
          </el-select>
        </template>
        <el-button size="small" @click="loadActive">刷新</el-button>
      </div>
    </div>

    <div v-if="noModuleAccess" class="card no-perm-card">
      <div class="no-perm-title">当前账号未开通任何统计看板的查看权限</div>
      <div class="no-perm-sub">请在权限中心按模块勾选查看权限（客户 / 文件 / 四项激励 / 法布施 / 人员 / 学分 / 公海 / 审批 / 任务 / 提醒）</div>
    </div>

    <template v-else>
      <div class="dash-tabs" role="tablist">
        <button v-for="d in dashboards" :key="d.key" class="dash-tab" :class="{ active: activeTab === d.key }" role="tab" @click="activeTab = d.key">{{ d.label }}</button>
      </div>

      <!-- ==================== 客户看板 ==================== -->
      <template v-if="activeTab === 'customer'">
        <div class="ana-hero">
          <div class="ah-top">
            <span class="ah-title">客户看板</span>
            <span class="ah-subtitle">客户规模 / 保护期 / 行业与办事处分布</span>
          </div>
          <div class="ah-metrics">
            <div class="ah-metric">
              <div class="ah-label">客户总数</div>
              <div class="ah-num">{{ analysis.totalCustomers || 0 }}</div>
              <div class="ah-sub">{{ filterYear }}年新增 <b class="ah-up">↑{{ analysis.yearNew || 0 }}</b></div>
            </div>
            <div class="ah-divider"></div>
            <div class="ah-metric">
              <div class="ah-label">保护期内</div>
              <div class="ah-num">{{ analysis.inProtection || 0 }}</div>
              <div class="ah-track"><div class="ah-fill" :style="{ width: protectionRate + '%' }"></div></div>
              <div class="ah-sub">占比 {{ protectionRate }}%</div>
            </div>
            <div class="ah-divider"></div>
            <div class="ah-metric">
              <div class="ah-label">即将到期</div>
              <div class="ah-num">{{ analysis.expiring || 0 }}<span v-if="analysis.expiring" class="ah-chip chip-amber">30天内</span></div>
              <div class="ah-sub">按当前筛选范围</div>
            </div>
            <div class="ah-divider"></div>
            <div class="ah-metric">
              <div class="ah-label">已超期</div>
              <div class="ah-num">{{ analysis.expired || 0 }}<span v-if="analysis.expired" class="ah-chip chip-red">需关注</span></div>
              <div class="ah-sub">需重点跟进</div>
            </div>
            <div class="ah-divider"></div>
            <div class="ah-metric">
              <div class="ah-label">今日到期</div>
              <div class="ah-num">{{ analysis.todayExpiring || 0 }}</div>
              <div class="ah-sub">当日应处理</div>
            </div>
          </div>
        </div>

        <div class="twin-row">
          <div class="card chart-card">
            <div class="card-head">
              <span class="ch-title"><span class="ch-dot d-blue"></span>月度新增客户</span>
              <span class="card-unit">单位：个</span>
            </div>
            <div class="area-wrap">
              <svg viewBox="0 0 640 190" preserveAspectRatio="none" class="area-svg">
                <defs>
                  <linearGradient id="gCust" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stop-color="#6083e4" stop-opacity=".35" />
                    <stop offset="100%" stop-color="#6083e4" stop-opacity=".02" />
                  </linearGradient>
                </defs>
                <g class="grid-lines">
                  <line v-for="i in 4" :key="i" x1="0" :y1="i * 36" x2="640" :y2="i * 36" />
                </g>
                <path :d="areaPath(analysis.monthlyCustomers)" fill="url(#gCust)" />
                <polyline :points="linePoints(analysis.monthlyCustomers)" class="line-blue" />
                <circle v-for="(p, i) in pointCoords(analysis.monthlyCustomers)" :key="'c' + i"
                  :cx="p.x" :cy="p.y" r="3.2" :class="['pt', { 'pt-now': isCurrentMonth(i) }]" />
              </svg>
              <div class="x-labels"><span v-for="m in 12" :key="m">{{ m }}月</span></div>
            </div>
            <div class="chart-chips">
              <span class="cc">年累计 <b>{{ formatInt(arrSum(analysis.monthlyCustomers)) }}</b></span>
              <span class="cc">月均 <b>{{ formatInt(arrAvg(analysis.monthlyCustomers)) }}</b></span>
              <span class="cc">峰值 <b>{{ peakMonth(analysis.monthlyCustomers) }}</b></span>
            </div>
          </div>
          <div class="card chart-card">
            <div class="card-head">
              <span class="ch-title"><span class="ch-dot d-blue"></span>客户状态分布</span>
              <span class="card-unit">截至 {{ filterYear }}年{{ currentMonth }}月</span>
            </div>
            <div class="status-bar-row">
              <span class="sb-label">保护中</span>
              <div class="sb-track"><div class="sb-fill sb-blue" :style="{ width: statusPct('active') + '%' }"></div></div>
              <strong class="sb-count blue">{{ analysis.inProtection || 0 }}</strong>
            </div>
            <div class="status-bar-row">
              <span class="sb-label">预警</span>
              <div class="sb-track"><div class="sb-fill sb-amber" :style="{ width: statusPct('expiring') + '%' }"></div></div>
              <strong class="sb-count amber">{{ analysis.expiring || 0 }}</strong>
            </div>
            <div class="status-bar-row">
              <span class="sb-label">超期</span>
              <div class="sb-track"><div class="sb-fill sb-red" :style="{ width: statusPct('expired') + '%' }"></div></div>
              <strong class="sb-count red">{{ analysis.expired || 0 }}</strong>
            </div>
            <div class="biz-note">保护率 {{ protectionRate }}%，{{ protectionRate >= 60 ? '健康度良好' : '需关注' }}</div>
          </div>
        </div>

        <div class="twin-row">
          <div class="card chart-card">
            <div class="card-head">
              <span class="ch-title"><span class="ch-dot d-blue"></span>行业分布</span>
              <span class="card-unit">按客户数</span>
            </div>
            <div class="donut-layout">
              <div class="donut-box">
                <div class="donut" :style="donutStyle">
                  <div class="donut-center">
                    <b>{{ analysis.totalCustomers || 0 }}</b>
                    <span>客户总数</span>
                  </div>
                </div>
              </div>
              <div class="donut-legend">
                <div v-for="seg in donutSegs" :key="seg.name" class="dl-row" :class="{ drillable: !seg.synthetic }" :title="seg.synthetic ? '' : '点击查看该行业客户'" @click="!seg.synthetic && drillCustomer({ industry: seg.name })">
                  <span class="dl-dot" :style="{ background: seg.color }"></span>
                  <span class="dl-name">{{ seg.name }}</span>
                  <div class="dl-track"><div class="dl-fill" :style="{ width: seg.pct + '%', background: seg.color }"></div></div>
                  <span class="dl-count">{{ seg.count }}</span>
                  <span class="dl-pct">{{ seg.pctLabel }}%</span>
                </div>
              </div>
            </div>
          </div>

          <div class="card chart-card">
            <div class="card-head">
              <span class="ch-title"><span class="ch-dot d-blue"></span>办事处对比</span>
              <span class="card-unit">近5月新增走势</span>
            </div>
            <table class="office-table">
              <thead>
                <tr><th>办事处</th><th>客户数</th><th>本月新增</th><th>活跃率</th><th>近5月</th><th>趋势</th></tr>
              </thead>
              <tbody>
                <tr v-for="o in analysis.officeComparison || []" :key="o.officeName" class="drillable" title="点击查看该办事处客户" @click="drillCustomer({ office: o.officeName })">
                  <td class="office-name"><strong>{{ o.officeName }}</strong></td>
                  <td>{{ o.customerCount }}</td>
                  <td>{{ o.monthNew }}</td>
                  <td>{{ o.activeRate }}%</td>
                  <td>
                    <div class="spark">
                      <div v-for="(v, i) in (o.recent5 || [])" :key="i" class="spark-bar"
                        :style="{ height: Math.max(4, (v / Math.max(...(o.recent5 || [1]))) * 20) + 'px' }"></div>
                    </div>
                  </td>
                  <td><span :class="trendCls(o)">{{ trendText(o) }}</span></td>
                </tr>
                <tr v-if="!(analysis.officeComparison || []).length"><td colspan="6" class="biz-note">暂无办事处数据</td></tr>
              </tbody>
            </table>
          </div>
        </div>

        <div class="card biz-overview">
          <div class="card-head">
            <span class="ch-title"><span class="ch-dot d-blue"></span>待办 &amp; 预警</span>
            <span class="card-unit">截至 {{ filterYear }}年{{ currentMonth }}月</span>
          </div>
          <div class="dash-metrics">
            <div class="dash-metric">
              <div class="dash-metric-label">即将到期</div>
              <div class="dash-metric-num amber">{{ analysis.expiring || 0 }}</div>
              <div class="dash-metric-sub">30天内到期客户</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">已超期</div>
              <div class="dash-metric-num red">{{ analysis.expired || 0 }}</div>
              <div class="dash-metric-sub">需重点跟进</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">年度新增</div>
              <div class="dash-metric-num blue">{{ analysis.yearNew || 0 }}</div>
              <div class="dash-metric-sub">{{ filterYear }}年新增客户</div>
            </div>
          </div>
        </div>
      </template>

      <!-- ==================== 文件看板 ==================== -->
      <template v-if="activeTab === 'file'">
        <div class="dash-hero">
          <div class="dash-hero-title">文件看板</div>
          <div class="dash-hero-sub">文件规模 / 月度上传 / 空间分布 / 上传人排行</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric">
              <div class="dash-metric-label">文件总数</div>
              <div class="dash-metric-num">{{ fileData.totalFiles || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">文件总大小</div>
              <div class="dash-metric-num">{{ formatSize(fileData.totalSize) }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">{{ filterYear }}年上传</div>
              <div class="dash-metric-num">{{ fileData.yearUploaded || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">本月上传</div>
              <div class="dash-metric-num">{{ fileData.monthUploaded || 0 }}</div>
            </div>
          </div>
        </div>
        <div class="twin-row single">
          <div class="card chart-card">
            <div class="card-head">
              <span class="ch-title"><span class="ch-dot d-amber"></span>月度文件上传</span>
              <span class="card-unit">单位：份</span>
            </div>
            <div class="area-wrap">
              <svg viewBox="0 0 640 190" preserveAspectRatio="none" class="area-svg">
                <defs>
                  <linearGradient id="gFile" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stop-color="#fbbf24" stop-opacity=".32" />
                    <stop offset="100%" stop-color="#fbbf24" stop-opacity=".02" />
                  </linearGradient>
                </defs>
                <g class="grid-lines">
                  <line v-for="i in 4" :key="i" x1="0" :y1="i * 36" x2="640" :y2="i * 36" />
                </g>
                <path :d="areaPath(fileData.monthly)" fill="url(#gFile)" />
                <polyline :points="linePoints(fileData.monthly)" class="line-amber" />
                <circle v-for="(p, i) in pointCoords(fileData.monthly)" :key="'f' + i"
                  :cx="p.x" :cy="p.y" r="3.2" :class="['pt pt-amber', { 'pt-now pt-amber-now': isCurrentMonth(i) }]" />
              </svg>
              <div class="x-labels"><span v-for="m in 12" :key="m">{{ m }}月</span></div>
            </div>
            <div class="chart-chips">
              <span class="cc">年累计 <b>{{ formatInt(arrSum(fileData.monthly)) }}</b></span>
              <span class="cc">月均 <b>{{ formatInt(arrAvg(fileData.monthly)) }}</b></span>
              <span class="cc">峰值 <b>{{ peakMonth(fileData.monthly) }}</b></span>
            </div>
          </div>
        </div>
        <div class="twin-row">
          <div class="card">
            <div class="card-head"><span class="ch-title"><span class="ch-dot d-blue"></span>空间分布</span><span class="card-unit">按文件数</span></div>
            <div class="bar-list">
              <div v-for="s in fileData.spaceCounts || []" :key="s.key" class="bar-row">
                <span class="bar-label">{{ s.label }}</span>
                <div class="bar-track"><div class="bar-fill" :style="{ width: barPct(s.count, fileData.totalFiles) + '%' }"></div></div>
                <span class="bar-val">{{ s.count || 0 }}</span>
              </div>
            </div>
          </div>
          <div class="card">
            <div class="card-head"><span class="ch-title"><span class="ch-dot d-amber"></span>上传人 Top</span><span class="card-unit">按文件数</span></div>
            <div class="bar-list">
              <div v-for="(u, i) in fileData.topUploaders || []" :key="u.userId" class="bar-row">
                <span class="rank-idx">{{ i + 1 }}</span>
                <span class="bar-label">{{ u.realName }}</span>
                <div class="bar-track"><div class="bar-fill amber" :style="{ width: barPct(u.count, topUploaderMax) + '%' }"></div></div>
                <span class="bar-val">{{ u.count }}</span>
              </div>
              <div v-if="!(fileData.topUploaders || []).length" class="biz-note">暂无上传记录</div>
            </div>
          </div>
        </div>
      </template>

      <!-- ==================== 四项激励看板 ==================== -->
      <template v-if="activeTab === 'incentive'">
        <div class="dash-hero">
          <div class="dash-hero-title">四项激励看板</div>
          <div class="dash-hero-sub">{{ filterYear }}年 · 激励统计与个人排行</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric">
              <div class="dash-metric-label">文件总数</div>
              <div class="dash-metric-num">{{ incentiveStats.totalFiles || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">总学分</div>
              <div class="dash-metric-num">{{ incentiveStats.totalScore || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">安装前</div>
              <div class="dash-metric-num">{{ incentiveStats.totalPre || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">安装中</div>
              <div class="dash-metric-num">{{ incentiveStats.totalMid || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">安装后</div>
              <div class="dash-metric-num">{{ incentiveStats.totalPost || 0 }}</div>
            </div>
          </div>
        </div>
        <div class="card biz-overview">
          <div class="card-head">
            <span class="ch-title"><span class="ch-dot d-blue"></span>四项激励 · 个人排行 Top5</span>
            <span class="card-unit">{{ filterYear }}全年 · 共 {{ incentiveRanking.length }} 人</span>
          </div>
          <div class="rank-list">
            <div v-for="(r, i) in incentiveRankingTop" :key="r.userId || i" class="rank-row">
              <span class="rank-idx" :class="'r' + (i + 1)">{{ i + 1 }}</span>
              <span class="rank-name">{{ r.realName || ('用户#' + r.userId) }}</span>
              <span class="rank-office">{{ r.officeName || '' }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{ width: barPct(r.totalScore, incentiveRankingMax) + '%' }"></div></div>
              <span class="rank-score">{{ r.totalScore || 0 }} 分</span>
              <span class="rank-extra">{{ r.recordCount || 0 }} 条</span>
            </div>
            <div v-if="!incentiveRankingTop.length" class="biz-note">暂无激励排行数据</div>
          </div>
        </div>
      </template>

      <!-- ==================== 法布施看板 ==================== -->
      <template v-if="activeTab === 'fabushi'">
        <div class="dash-hero">
          <div class="dash-hero-title">法布施看板</div>
          <div class="dash-hero-sub">{{ fabushiPeriod === 'month' ? '本月' : '本周' }} · 阅读 / 发布 / 互动</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric">
              <div class="dash-metric-label">今日已读人数</div>
              <div class="dash-metric-num">{{ fabushi.todayReadUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">周期已读人数</div>
              <div class="dash-metric-num">{{ fabushi.periodReadUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">覆盖率</div>
              <div class="dash-metric-num">{{ fabushi.coveragePct == null ? '—' : fabushi.coveragePct + '%' }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">新增内容</div>
              <div class="dash-metric-num">{{ fabushi.periodPosts || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">木鱼</div>
              <div class="dash-metric-num">{{ fabushi.periodLikes || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">评论</div>
              <div class="dash-metric-num">{{ fabushi.periodComments || 0 }}</div>
            </div>
          </div>
        </div>
        <div class="card biz-overview">
          <div class="card-head">
            <span class="ch-title"><span class="ch-dot d-blue"></span>法布施 · 成员榜 Top5</span>
            <span class="card-unit">按阅读</span>
          </div>
          <div class="rank-list">
            <div v-for="(m, i) in fabushiTop" :key="m.userId || i" class="rank-row">
              <span class="rank-idx" :class="'r' + (i + 1)">{{ i + 1 }}</span>
              <span class="rank-name">{{ m.userName || ('成员#' + m.userId) }}</span>
              <span class="rank-office">{{ m.deptName || '' }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{ width: barPct(m.readCount, fabushiMax) + '%' }"></div></div>
              <span class="rank-score">{{ m.readCount || 0 }} 次</span>
              <span class="rank-extra">发布 {{ m.postCount || 0 }} · 木鱼 {{ m.likesReceived || 0 }}</span>
            </div>
            <div v-if="!fabushiTop.length" class="biz-note">本周期暂无成员阅读数据</div>
          </div>
        </div>
      </template>

      <!-- ==================== 人员看板 ==================== -->
      <template v-if="activeTab === 'personnel'">
        <div class="dash-hero">
          <div class="dash-hero-title">人员看板</div>
          <div class="dash-hero-sub">人员规模 / 在职状态 / 部门与角色分布</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric">
              <div class="dash-metric-label">人员总数</div>
              <div class="dash-metric-num">{{ personnel.totalUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">在职</div>
              <div class="dash-metric-num">{{ personnel.activeUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">停用</div>
              <div class="dash-metric-num">{{ personnel.disabledUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">本月新增</div>
              <div class="dash-metric-num">{{ personnel.monthNewUsers || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">部门数</div>
              <div class="dash-metric-num">{{ personnel.deptCount || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">岗位数</div>
              <div class="dash-metric-num">{{ personnel.positionCount || 0 }}</div>
            </div>
          </div>
        </div>
        <div class="twin-row">
          <div class="card">
            <div class="card-head"><span class="ch-title"><span class="ch-dot d-blue"></span>部门分布</span><span class="card-unit">Top 8</span></div>
            <div class="bar-list">
              <div v-for="d in personnel.deptDistribution || []" :key="d.deptId" class="bar-row">
                <span class="bar-label">{{ d.deptName }}</span>
                <div class="bar-track"><div class="bar-fill" :style="{ width: barPct(d.count, personnelMaxDept) + '%' }"></div></div>
                <span class="bar-val">{{ d.count }}</span>
              </div>
              <div v-if="!(personnel.deptDistribution || []).length" class="biz-note">暂无部门数据</div>
            </div>
          </div>
          <div class="card">
            <div class="card-head"><span class="ch-title"><span class="ch-dot d-amber"></span>角色分布</span><span class="card-unit">Top 10</span></div>
            <div class="bar-list">
              <div v-for="r in personnel.roleDistribution || []" :key="r.roleName" class="bar-row">
                <span class="bar-label">{{ r.roleName }}</span>
                <div class="bar-track"><div class="bar-fill amber" :style="{ width: barPct(r.count, personnelMaxRole) + '%' }"></div></div>
                <span class="bar-val">{{ r.count }}</span>
              </div>
              <div v-if="!(personnel.roleDistribution || []).length" class="biz-note">暂无角色数据</div>
            </div>
          </div>
        </div>
      </template>

      <!-- ==================== 学分看板 ==================== -->
      <template v-if="activeTab === 'score'">
        <div class="dash-hero">
          <div class="dash-hero-title">学分看板</div>
          <div class="dash-hero-sub">{{ filterYear }}全年 · 学分参与与个人排行</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric">
              <div class="dash-metric-label">参与人数</div>
              <div class="dash-metric-num">{{ scoreStats.participantCount || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">参与部门</div>
              <div class="dash-metric-num">{{ scoreStats.deptCount || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">最高学分</div>
              <div class="dash-metric-num">{{ scoreStats.topScore || 0 }}</div>
            </div>
            <div class="dash-metric">
              <div class="dash-metric-label">文件总数</div>
              <div class="dash-metric-num">{{ scoreStats.totalItemCount || 0 }}</div>
            </div>
          </div>
        </div>
        <div class="card biz-overview">
          <div class="card-head">
            <span class="ch-title"><span class="ch-dot d-blue"></span>学分 · 个人排行 Top5</span>
            <span class="card-unit">{{ scoreStats.topScoreName ? '最高 ' + scoreStats.topScoreName : '' }}</span>
          </div>
          <div class="rank-list">
            <div v-for="(r, i) in scoreTop" :key="r.userId || i" class="rank-row">
              <span class="rank-idx" :class="'r' + (i + 1)">{{ i + 1 }}</span>
              <span class="rank-name">{{ r.realName || ('人员#' + r.userId) }}</span>
              <span class="rank-office">{{ r.officeName || '' }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{ width: barPct(r.totalScore, scoreMax) + '%' }"></div></div>
              <span class="rank-score">{{ r.totalScore || 0 }} 分</span>
              <span class="rank-extra">{{ r.itemCount || 0 }} 个文件</span>
            </div>
            <div v-if="!scoreTop.length" class="biz-note">本周期暂无学分记录</div>
          </div>
        </div>
      </template>

      <!-- ==================== 公海看板 ==================== -->
      <template v-if="activeTab === 'sea'">
        <div class="dash-hero">
          <div class="dash-hero-title">公海看板</div>
          <div class="dash-hero-sub">公海池客户状态</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric"><div class="dash-metric-label">公海客户总数</div><div class="dash-metric-num">{{ sea.total || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">本月入池</div><div class="dash-metric-num">{{ sea.newThisMonth || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">待审批</div><div class="dash-metric-num">{{ sea.pendingApproval || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">本月捞取</div><div class="dash-metric-num">{{ sea.claimedThisMonth || 0 }}</div></div>
          </div>
        </div>
      </template>

      <!-- ==================== 审批看板 ==================== -->
      <template v-if="activeTab === 'approval'">
        <div class="dash-hero">
          <div class="dash-hero-title">审批看板</div>
          <div class="dash-hero-sub">审批流转概览</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric"><div class="dash-metric-label">待我审批</div><div class="dash-metric-num">{{ approval.pending || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">范围内进行中</div><div class="dash-metric-num">{{ approval.reviewing || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">我提交的</div><div class="dash-metric-num">{{ approval.mine || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">已通过</div><div class="dash-metric-num">{{ approval.approvedTotal || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">已驳回</div><div class="dash-metric-num">{{ approval.rejectedTotal || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">本月通过</div><div class="dash-metric-num">{{ approval.approvedThisMonth || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">本月驳回</div><div class="dash-metric-num">{{ approval.rejectedThisMonth || 0 }}</div></div>
          </div>
        </div>
      </template>

      <!-- ==================== 任务看板 ==================== -->
      <template v-if="activeTab === 'task'">
        <div class="dash-hero">
          <div class="dash-hero-title">任务看板</div>
          <div class="dash-hero-sub">我的任务待办概览</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric"><div class="dash-metric-label">待办任务</div><div class="dash-metric-num">{{ task.pending || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">今日到期</div><div class="dash-metric-num">{{ task.todayDue || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">已逾期</div><div class="dash-metric-num">{{ task.overdue || 0 }}</div></div>
            <div class="dash-metric"><div class="dash-metric-label">本月完成</div><div class="dash-metric-num">{{ task.completedThisMonth || 0 }}</div></div>
          </div>
        </div>
      </template>

      <!-- ==================== 提醒看板 ==================== -->
      <template v-if="activeTab === 'reminder'">
        <div class="dash-hero">
          <div class="dash-hero-title">提醒看板</div>
          <div class="dash-hero-sub">待处理提醒与即将到期客户</div>
          <div class="dash-metrics on-hero">
            <div class="dash-metric"><div class="dash-metric-label">待处理提醒</div><div class="dash-metric-num">{{ reminder.pending || 0 }}</div></div>
          </div>
        </div>
        <div class="card biz-overview">
          <div class="card-head"><span class="ch-title"><span class="ch-dot d-amber"></span>即将到期客户</span><span class="card-unit">最近 5 条</span></div>
          <div class="rank-list">
            <div v-for="(r, i) in reminder.rows" :key="r.id || r.customerId || i" class="rank-row">
              <span class="rank-idx">{{ i + 1 }}</span>
              <span class="rank-name">{{ r.customerName || '客户' }}</span>
              <span class="rank-extra">{{ r.remainingDays != null ? '剩余 ' + r.remainingDays + ' 天' : '' }}</span>
            </div>
            <div v-if="!reminder.rows.length" class="biz-note">暂无即将到期客户</div>
          </div>
        </div>
      </template>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import { getAnalysis, getFileDashboard, getPersonnelDashboard } from '@/api/statistics'
import { getScoreRanking, getScoreRankingStats } from '@/api/score'
import { getCategoryStats, getScoreboard } from '@/api/incentive'
import { getFabushiDashboard } from '@/api/fabushi'
import { getSeaStatistics } from '@/api/sea'
import { getApprovalStatistics } from '@/api/approval'
import { getTaskStatistics } from '@/api/task'
import { getPendingCount, getExpiringList } from '@/api/reminder'
import { getScopeDepts } from '@/api/system'
import { useLiveRefresh } from '@/composables/useLiveRefresh'
import { formatInt } from '@/utils/format'
import { useUserStore } from '@/store/user'
import OrgTreeSelect from '@/components/OrgTreeSelect.vue'

const router = useRouter()
const userStore = useUserStore()

// 【2026-12-29 按模块权限对应展示】每个看板各按对应模块的查看权限显隐
const canCustomerView = computed(() => userStore.hasPermission('customer:view'))
const canFileView = computed(() => userStore.hasPermission('file:view'))
const canIncentiveStats = computed(() => userStore.hasPermission('incentive:stats:view'))
const canIncentiveRank = computed(() => userStore.hasPermission('incentive:rank:view'))
const canFabushiStats = computed(() => userStore.hasPermission('fabushi:stats:view'))
const canPersonnelView = computed(() => userStore.hasPermission('system:user:view'))
const canScoreView = computed(() => userStore.hasPermission('score:view'))
const canSeaView = computed(() => userStore.hasPermission('sea:view'))
const canApprovalView = computed(() => userStore.hasPermission('approval:view'))
const canTaskView = computed(() => userStore.hasPermission('task:view'))
const canReminderView = computed(() => userStore.hasPermission('reminder:view'))

const dashboards = computed(() => [
  { key: 'customer', label: '客户看板', visible: canCustomerView.value },
  { key: 'file', label: '文件看板', visible: canFileView.value },
  { key: 'incentive', label: '四项激励看板', visible: canIncentiveStats.value || canIncentiveRank.value },
  { key: 'fabushi', label: '法布施看板', visible: canFabushiStats.value },
  { key: 'personnel', label: '人员看板', visible: canPersonnelView.value },
  { key: 'score', label: '学分看板', visible: canScoreView.value },
  { key: 'sea', label: '公海看板', visible: canSeaView.value },
  { key: 'approval', label: '审批看板', visible: canApprovalView.value },
  { key: 'task', label: '任务看板', visible: canTaskView.value },
  { key: 'reminder', label: '提醒看板', visible: canReminderView.value }
].filter((d) => d.visible))

const noModuleAccess = computed(() => dashboards.value.length === 0)
const activeTab = ref('')
watch(dashboards, (list) => {
  if (!list.some((d) => d.key === activeTab.value)) {
    activeTab.value = list[0] ? list[0].key : ''
  }
}, { immediate: true })

const currentYear = new Date().getFullYear()
const currentMonth = new Date().getMonth() + 1
const filterYear = ref(currentYear)
const filterOffice = ref(null)
const fabushiPeriod = ref('week')
const yearOptions = computed(() => { const a = []; for (let y = 2030; y >= 2024; y--) a.push(y); return a })

const showYearFilter = computed(() => ['customer', 'file', 'incentive', 'score'].includes(activeTab.value))
const showDeptFilter = computed(() => ['customer', 'file'].includes(activeTab.value))

// ---- 各看板状态 ----
const analysis = ref({})
const officeList = ref([])
const fileData = ref({})
const incentiveStats = ref({})
const incentiveRanking = ref([])
const fabushi = ref({})
const personnel = ref({})
const scoreStats = ref({})
const scoreTop = ref([])
const sea = ref({})
const approval = ref({})
const task = ref({})
const reminder = ref({ pending: 0, rows: [] })
const pageLoading = ref(false)

// ---- 客户看板派生 ----
const protectionRate = computed(() => {
  const t = analysis.value.totalCustomers || 0
  return t ? ((analysis.value.inProtection || 0) / t * 100).toFixed(1) : 0
})
const DONUT_COLORS = ['#1d4ed8', '#6083e4', '#93b0ec', '#c2d0f5', '#fbbf24', '#cbd5e1']
const donutSegs = computed(() => {
  const d = analysis.value.industryStats || {}
  const entries = Object.entries(d).sort((a, b) => b[1] - a[1])
  const filledTotal = entries.reduce((s, e) => s + e[1], 0) || 1
  const noIndustryPre = Math.max(0, (analysis.value.totalCustomers || 0) - filledTotal)
  const total = filledTotal + noIndustryPre
  const top = entries.slice(0, 5).map(([name, count]) => ({
    name, count, pct: (count / total) * 100,
    pctLabel: ((count / total) * 100).toFixed(1)
  }))
  const restCount = entries.slice(5).reduce((s, e) => s + e[1], 0)
  if (restCount > 0) {
    top.push({ name: '其他', count: restCount, pct: (restCount / total) * 100, pctLabel: ((restCount / total) * 100).toFixed(1) })
  }
  if (noIndustryPre > 0) {
    top.push({ name: '未填行业', count: noIndustryPre, pct: (noIndustryPre / total) * 100, pctLabel: ((noIndustryPre / total) * 100).toFixed(1) })
  }
  return top.map((s, i) => ({ ...s, color: DONUT_COLORS[i % DONUT_COLORS.length], synthetic: s.name === '其他' || s.name === '未填行业' }))
})
const donutStyle = computed(() => {
  const segs = donutSegs.value
  if (!segs.length) return { background: '#eef2f8' }
  let acc = 0
  const stops = segs.map((s) => {
    const from = acc
    acc += s.pct
    return `${s.color} ${from.toFixed(2)}% ${acc.toFixed(2)}%`
  })
  return { background: `conic-gradient(${stops.join(', ')})` }
})
const statusPct = (key) => {
  const t = analysis.value.totalCustomers || 1
  const map = { active: analysis.value.inProtection, expiring: analysis.value.expiring, expired: analysis.value.expired }
  return ((map[key] || 0) / t * 100).toFixed(0)
}
const drillCustomer = ({ industry, office }) => {
  const query = { tab: 'all' }
  if (industry) query.industry = industry
  if (office) query.office = office
  router.push({ path: '/customer', query })
}

// ---- 图表几何 ----
const CX = { w: 640, h: 190, padX: 14, top: 10, bottom: 26 }
const yOf = (v, max) => CX.top + (1 - v / max) * (CX.h - CX.top - CX.bottom)
const xOf = (i) => CX.padX + (i / 11) * (CX.w - CX.padX * 2)
const linePoints = (arr) => {
  const a = arr || []
  if (!a.length) return ''
  const max = Math.max(...a, 1)
  return a.map((v, i) => `${xOf(i).toFixed(1)},${yOf(v, max).toFixed(1)}`).join(' ')
}
const areaPath = (arr) => {
  const a = arr || []
  if (!a.length) return ''
  const max = Math.max(...a, 1)
  const pts = a.map((v, i) => `${xOf(i).toFixed(1)},${yOf(v, max).toFixed(1)}`)
  const base = CX.h - CX.bottom
  return `M ${xOf(0).toFixed(1)},${base} L ${pts.join(' L ')} L ${xOf(a.length - 1).toFixed(1)},${base} Z`
}
const pointCoords = (arr) => {
  const a = arr || []
  const max = Math.max(...a, 1)
  return a.map((v, i) => ({ x: +xOf(i).toFixed(1), y: +yOf(v, max).toFixed(1) }))
}
const isCurrentMonth = (i) => filterYear.value === currentYear && i + 1 === currentMonth
const arrSum = (arr) => (arr || []).reduce((s, v) => s + v, 0)
const arrAvg = (arr) => {
  if (!arr || !arr.length) return 0
  const months = filterYear.value === currentYear ? currentMonth : 12
  const filled = arr.filter((_, i) => i < months)
  return filled.length ? (filled.reduce((s, v) => s + v, 0) / filled.length).toFixed(1) : 0
}
const peakMonth = (arr) => {
  if (!arr || !arr.length) return '—'
  const max = Math.max(...arr)
  return `${arr.indexOf(max) + 1}月`
}
const trendText = (o) => {
  const r = o.recent5 || []
  if (r.length < 2) return '—'
  const diff = r[r.length - 1] - r[r.length - 2]
  if (diff > 0) return `↑ ${(diff / Math.max(r[r.length - 2], 1) * 100).toFixed(1)}%`
  if (diff < 0) return `↓ ${(Math.abs(diff) / Math.max(r[r.length - 2], 1) * 100).toFixed(1)}%`
  return '→ 0.0%'
}
const trendCls = (o) => {
  const r = o.recent5 || []
  if (r.length < 2) return ''
  const diff = r[r.length - 1] - r[r.length - 2]
  return diff > 0 ? 'trend-up' : diff < 0 ? 'trend-down' : 'trend-flat'
}
const formatSize = (bytes) => {
  const n = Number(bytes || 0)
  if (n >= 1024 * 1024 * 1024) return (n / 1024 / 1024 / 1024).toFixed(1) + ' GB'
  if (n >= 1024 * 1024) return (n / 1024 / 1024).toFixed(1) + ' MB'
  if (n >= 1024) return (n / 1024).toFixed(1) + ' KB'
  return n + ' B'
}
const barPct = (v, max) => {
  const m = Number(max || 0)
  if (m <= 0) return 0
  return Math.min(100, Math.round((Number(v || 0) / m) * 100))
}

// ---- 各看板派生排行 ----
const topUploaderMax = computed(() => Math.max(...(fileData.value.topUploaders || []).map((u) => Number(u.count) || 0), 1))
const incentiveRankingTop = computed(() => (incentiveRanking.value || []).slice(0, 5))
const incentiveRankingMax = computed(() => Math.max(...incentiveRankingTop.value.map((r) => Number(r.totalScore) || 0), 1))
const fabushiTop = computed(() => (fabushi.value.ranking || []).slice(0, 5))
const fabushiMax = computed(() => Math.max(...fabushiTop.value.map((m) => Number(m.readCount) || 0), 1))
const personnelMaxDept = computed(() => Math.max(...(personnel.value.deptDistribution || []).map((d) => Number(d.count) || 0), 1))
const personnelMaxRole = computed(() => Math.max(...(personnel.value.roleDistribution || []).map((r) => Number(r.count) || 0), 1))
const scoreMax = computed(() => Math.max(...scoreTop.value.map((r) => Number(r.totalScore) || 0), 1))

// ---- 加载 ----
const loadCustomer = async () => {
  try { const r = await getAnalysis({ year: filterYear.value, deptId: filterOffice.value, officeId: null }); analysis.value = r?.data || {} } catch { analysis.value = {} }
  try {
    const params = { module: 'customer' }
    const r = await getScopeDepts(params)
    officeList.value = r?.data || []
  } catch { /* 部门树失败不阻断 */ }
}
const loadFile = async () => {
  try { const r = await getFileDashboard({ year: filterYear.value, deptId: filterOffice.value, officeId: null }); fileData.value = r?.data || {} } catch { fileData.value = {} }
  if (!officeList.value.length) {
    try { const r = await getScopeDepts({}); officeList.value = r?.data || [] } catch { /* 忽略 */ }
  }
}
const loadIncentive = async () => {
  const period = `${filterYear.value}全年`
  const jobs = [
    getScoreboard({ period }).then((r) => { incentiveRanking.value = r?.data || [] }).catch(() => { incentiveRanking.value = [] })
  ]
  if (canIncentiveStats.value) {
    jobs.push(getCategoryStats({ period }).then((r) => { incentiveStats.value = r?.data || {} }).catch(() => { incentiveStats.value = {} }))
  } else {
    incentiveStats.value = {}
  }
  await Promise.all(jobs)
}
const loadFabushi = async () => {
  try { const r = await getFabushiDashboard(fabushiPeriod.value); fabushi.value = r?.data || {} } catch { fabushi.value = {} }
}
const loadPersonnel = async () => {
  try { const r = await getPersonnelDashboard(); personnel.value = r?.data || {} } catch { personnel.value = {} }
}
const loadScore = async () => {
  const period = `${filterYear.value}全年`
  const [sRes, rRes] = await Promise.allSettled([
    getScoreRankingStats({ period }),
    getScoreRanking({ type: 'personal', period })
  ])
  scoreStats.value = sRes.status === 'fulfilled' ? (sRes.value?.data || {}) : {}
  scoreTop.value = rRes.status === 'fulfilled' ? ((rRes.value?.data || []).slice(0, 5)) : []
}
const loadSea = async () => {
  try { const r = await getSeaStatistics(); sea.value = r?.data || {} } catch { sea.value = {} }
}
const loadApproval = async () => {
  try { const r = await getApprovalStatistics(); approval.value = r?.data || {} } catch { approval.value = {} }
}
const loadTask = async () => {
  try { const r = await getTaskStatistics(); task.value = r?.data || {} } catch { task.value = {} }
}
const loadReminder = async () => {
  const [pRes, lRes] = await Promise.allSettled([
    getPendingCount(),
    getExpiringList({ current: 1, size: 5 })
  ])
  const pending = pRes.status === 'fulfilled' ? (pRes.value?.data || 0) : 0
  let rows = []
  if (lRes.status === 'fulfilled') {
    const d = lRes.value?.data
    rows = Array.isArray(d) ? d : (d?.records || [])
  }
  reminder.value = { pending, rows: rows.slice(0, 5) }
}

const loadActive = async () => {
  const key = activeTab.value
  if (!key) return
  pageLoading.value = true
  try {
    if (key === 'customer') await loadCustomer()
    else if (key === 'file') await loadFile()
    else if (key === 'incentive') await loadIncentive()
    else if (key === 'fabushi') await loadFabushi()
    else if (key === 'personnel') await loadPersonnel()
    else if (key === 'score') await loadScore()
    else if (key === 'sea') await loadSea()
    else if (key === 'approval') await loadApproval()
    else if (key === 'task') await loadTask()
    else if (key === 'reminder') await loadReminder()
  } finally {
    pageLoading.value = false
  }
}

watch([activeTab, filterYear, filterOffice, fabushiPeriod], () => { loadActive() }, { immediate: true })
// 【非实时 A 方案】统计页聚焦重拉+30s 轮询(页面可见时)
useLiveRefresh(loadActive)
</script>

<style scoped>
.statistics-page { height: calc(100vh - 80px); display: flex; flex-direction: column; gap: 14px; overflow-y: auto }
.stat-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; background: #fff; border: 1px solid #ebeef5; border-radius: 10px; padding: 12px 18px }
.stat-head-title { font-size: 16px; font-weight: 700; color: #1f2329 }
.stat-head-sub { font-size: 12px; color: #6b7280; margin-top: 2px }
.head-filters { display: flex; align-items: center; gap: 8px; flex-wrap: wrap }
.head-flbl { font-size: 12px; color: #6b7280 }
.head-select.narrow { width: 96px }
.head-select { width: 190px }
.dash-tabs { display: flex; gap: 8px; flex-wrap: wrap }
.dash-tab { border: 1px solid #dcdfe6; background: #fff; color: #4e5969; border-radius: 8px; padding: 7px 16px; font-size: 13px; cursor: pointer; transition: all .15s }
.dash-tab:hover { border-color: #1d4ed8; color: #1d4ed8 }
.dash-tab.active { background: #1d4ed8; border-color: #1d4ed8; color: #fff; font-weight: 600 }
.no-perm-card { padding: 48px 24px; text-align: center; }
.no-perm-title { font-size: 15px; font-weight: 700; color: #303133; margin-bottom: 8px; }
.no-perm-sub { font-size: 13px; color: #909399; }

/* 深蓝主视觉带（客户看板沿用） */
.ana-hero, .dash-hero { background: var(--hero-gradient, linear-gradient(135deg, #1d4ed8, #2563eb)); border-radius: 12px; padding: 16px 24px 18px; box-shadow: var(--hero-shadow, 0 4px 14px rgba(29, 78, 216, .18)); flex-shrink: 0 }
.ah-top { display: flex; align-items: baseline; gap: 12px; margin-bottom: 14px }
.ah-title, .dash-hero-title { font-size: 15px; font-weight: 700; color: #fff; letter-spacing: .3px }
.ah-subtitle, .dash-hero-sub { font-size: 12px; color: rgba(255, 255, 255, .86) }
.ah-metrics { display: grid; grid-template-columns: 1fr auto 1fr auto 1fr auto 1fr auto 1fr; gap: 0 24px; align-items: stretch }
.ah-metric { min-width: 0 }
.ah-divider { width: 1px; background: rgba(255, 255, 255, .18); margin: 4px 0 }
.ah-label { font-size: 12px; color: rgba(255, 255, 255, .92); margin-bottom: 6px; letter-spacing: .3px }
.ah-num { font-size: var(--font-num-hero, 30px); font-weight: 700; line-height: 1.1; color: #fff; display: flex; align-items: center; gap: 8px }
.ah-sub { font-size: 12px; color: rgba(255, 255, 255, .92); margin-top: 6px }
.ah-up { color: #fcd34d; font-weight: 600 }
.ah-chip { font-size: 12px; font-weight: 600; padding: 2px 8px; border-radius: var(--radius-pill, 999px); white-space: nowrap }
.chip-amber { background: rgba(251, 191, 36, .22); color: #fcd34d; border: 1px solid rgba(251, 191, 36, .45) }
.chip-red { background: rgba(248, 113, 113, .2); color: #fca5a5; border: 1px solid rgba(248, 113, 113, .45) }
.ah-track { height: 4px; background: rgba(255, 255, 255, .18); border-radius: 2px; margin: 8px 0 0; overflow: hidden }
.ah-fill { height: 100%; background: #fcd34d; border-radius: 2px; transition: width .4s }

/* 通用白卡 + 指标砖 */
.twin-row { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.twin-row.single { grid-template-columns: 1fr; }
.card { background: #fff; border: 1px solid #ebeef5; border-radius: 12px; padding: 20px 22px; }
.card-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.ch-title { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 700; color: #1f2329 }
.ch-dot { width: 8px; height: 8px; border-radius: 2px; display: inline-block }
.d-blue { background: #1d4ed8 } .d-amber { background: var(--chart-amber, #fbbf24) }
.card-unit { font-size: 12px; color: #6b7280; font-weight: normal; }
.dash-metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px }
.dash-metrics.on-hero { margin-top: 14px; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); }
.dash-metric { background: #fff; border: 1px solid #ebeef5; border-radius: 10px; padding: 14px 16px }
.dash-metrics.on-hero .dash-metric { background: rgba(255, 255, 255, .14); border-color: rgba(255, 255, 255, .28) }
.dash-metric-label { font-size: 12px; color: #6b7280; margin-bottom: 6px }
.dash-metrics.on-hero .dash-metric-label { color: rgba(255, 255, 255, .92) }
.dash-metric-num { font-size: 24px; font-weight: 700; color: #1f2329; line-height: 1.15 }
.dash-metrics.on-hero .dash-metric-num { color: #fff }
.dash-metric-sub { font-size: 12px; color: #6b7280; margin-top: 4px }
.dash-metric-num.blue { color: #1d4ed8 } .dash-metric-num.amber { color: #d97706 } .dash-metric-num.red { color: var(--el-color-danger, #f56c6c) }
.biz-note { font-size: 12px; color: #6b7280; margin-top: 10px }
.biz-overview { margin-bottom: 0; }

/* 面积图 */
.chart-card { display: flex; flex-direction: column; }
.area-wrap { flex: 1; min-height: 0; }
.area-svg { width: 100%; height: 190px; display: block; }
.grid-lines line { stroke: #f0f3f8; stroke-width: 1; }
.line-blue { fill: none; stroke: #1d4ed8; stroke-width: 2.5; stroke-linejoin: round; stroke-linecap: round }
.line-amber { fill: none; stroke: var(--chart-amber, #fbbf24); stroke-width: 2.5; stroke-linejoin: round; stroke-linecap: round }
.pt { fill: #fff; stroke: #1d4ed8; stroke-width: 2 }
.pt.pt-amber { stroke: var(--chart-amber, #fbbf24) }
.pt-now { fill: #1d4ed8 }
.pt-amber-now { fill: var(--chart-amber, #fbbf24) }
.x-labels { display: flex; justify-content: space-between; padding: 6px 14px 0; font-size: 12px; color: #6b7280; }
.chart-chips { display: flex; gap: 10px; margin-top: 12px; padding-top: 12px; border-top: 1px solid #f2f4f8; }
.cc { font-size: 12px; color: var(--text-muted, #6b7280); background: #f7f9fc; border-radius: var(--radius-sm, 6px); padding: 4px 12px; }
.cc b { color: #1d4ed8; font-size: 13px; margin-left: 4px }

/* 环形 + 办事处表 */
.donut-layout { display: flex; gap: 24px; align-items: center; }
.donut-box { flex-shrink: 0; display: flex; align-items: center; justify-content: center; }
.donut { width: 168px; height: 168px; border-radius: 50%; display: flex; align-items: center; justify-content: center; box-shadow: inset 0 0 0 1px rgba(15, 23, 42, .04) }
.donut-center { width: 108px; height: 108px; border-radius: 50%; background: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; box-shadow: 0 2px 10px rgba(15, 23, 42, .08) }
.donut-center b { font-size: 26px; font-weight: 700; color: var(--brand-navy, #1d2129); line-height: 1.1 }
.donut-center span { font-size: 12px; color: #6b7280; margin-top: 3px }
.donut-legend { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 10px; }
.dl-row { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.drillable { cursor: pointer; border-radius: var(--radius-sm, 6px); transition: background .15s; }
.dl-row.drillable:hover { background: #f5f8ff; }
.office-table tr.drillable:hover td { background: #f5f8ff; }
.dl-dot { width: 9px; height: 9px; border-radius: 3px; flex-shrink: 0 }
.dl-name { width: 64px; color: #4e5969; white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.dl-track { flex: 1; height: 6px; background: #f2f4f8; border-radius: 3px; overflow: hidden }
.dl-fill { height: 100%; border-radius: 3px; }
.dl-count { width: 30px; text-align: right; font-weight: 700; color: #1f2329 }
.dl-pct { width: 44px; text-align: right; color: #6b7280; font-size: 12px }
.office-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.office-table th { text-align: left; padding: 8px 6px; color: var(--text-muted, #6b7280); font-weight: 500; border-bottom: 1px solid #ebeef5; }
.office-table td { padding: 10px 6px; border-bottom: 1px solid #f5f5f5; }
.office-name { font-weight: 600; }
.spark { display: flex; align-items: flex-end; gap: 3px; height: 22px; }
.spark-bar { width: 8px; background: #6083e4; border-radius: 2px; min-height: 3px; }
.trend-up { color: #16a34a; font-weight: 500; } .trend-down { color: var(--el-color-danger, #f56c6c); font-weight: 500; } .trend-flat { color: var(--text-muted, #6b7280); }
.status-bar-row { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.sb-label { width: 40px; font-size: 13px; color: #666; flex-shrink: 0; }
.sb-track { flex: 1; height: 8px; background: #f0f2f5; border-radius: 4px; overflow: hidden; }
.sb-fill { height: 100%; border-radius: 4px; transition: width .4s; }
.sb-blue { background: #1d4ed8; } .sb-amber { background: var(--chart-amber, #fbbf24); } .sb-red { background: var(--el-color-danger, #f56c6c); }
.sb-count { width: 28px; text-align: right; font-size: 14px; }
.blue { color: #1d4ed8; } .amber { color: #d97706; } .red { color: var(--el-color-danger, #f56c6c); }

/* 条形列表 + 排行 */
.bar-list { display: flex; flex-direction: column; gap: 10px; }
.bar-row { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.bar-label { width: 100px; flex-shrink: 0; color: #4e5969; white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.bar-track { flex: 1; height: 8px; background: #f2f4f8; border-radius: 4px; overflow: hidden }
.bar-fill { height: 100%; border-radius: 4px; background: linear-gradient(90deg, #6083e4, #1d4ed8); transition: width .3s }
.bar-fill.amber { background: linear-gradient(90deg, #fcd34d, #f59e0b) }
.bar-val { width: 48px; text-align: right; font-weight: 600; color: #1f2329 }
.rank-list { display: flex; flex-direction: column; gap: 8px }
.rank-row { display: flex; align-items: center; gap: 10px; font-size: 13px; padding: 5px 0; border-bottom: 1px solid #f5f5f5 }
.rank-row:last-child { border-bottom: none }
.rank-idx { width: 22px; height: 22px; border-radius: 50%; background: #e5e7eb; color: #4b5563; font-size: 12px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0 }
.rank-idx.r1 { background: #1d4ed8; color: #fff } .rank-idx.r2 { background: #4a6ee0; color: #fff } .rank-idx.r3 { background: #7a94e9; color: #fff }
.rank-name { width: 100px; flex-shrink: 0; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.rank-office { width: 90px; flex-shrink: 0; color: #6b7280; font-size: 12px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.rank-score { width: 70px; text-align: right; font-weight: 600; color: #1d4ed8; flex-shrink: 0 }
.rank-extra { width: 110px; text-align: right; font-size: 12px; color: #6b7280; flex-shrink: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis }

@media (max-width: 1280px) {
  .ah-metrics { grid-template-columns: repeat(2, 1fr auto); }
  .ah-metrics .ah-divider:nth-of-type(2n) { display: none }
  .twin-row { grid-template-columns: 1fr; }
}
</style>
