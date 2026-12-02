# 火纹个人助手 · Fire Emblem Companion

<p align="center">
  <b>面向 Android 手机与平板的《火焰纹章》离线伴侣应用</b><br />
  支持 <b>《万缕千丝》</b> · <b>《风花雪月》</b> · <b>《Engage（结合）》</b> 三部作品的资料查阅与养成辅助
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(Phone%20%26%20Tablet)-3DDC84?logo=android&logoColor=white" />
  <img alt="Version" src="https://img.shields.io/badge/Version-v0.3.5.1-B3472B" />
  <img alt="Offline" src="https://img.shields.io/badge/Offline%20Wiki-7%2C937%20Entries%20%7C%202%2C592%20Images-1F4E79" />
  <img alt="OCR" src="https://img.shields.io/badge/On--Device%20OCR-PP--OCRv4%20(14.9%20MB)-5B4B8A" />
  <img alt="CI" src="https://img.shields.io/badge/CI-GitHub%20Actions%20Auto%20Release-2088FF?logo=githubactions&logoColor=white" />
  <a href="https://github.com/renyumeng1/fireemblem-wiki-app/releases"><img alt="Release Downloads" src="https://img.shields.io/github/downloads/renyumeng1/fireemblem-wiki-app/total?label=Release%20Downloads&amp;logo=github&amp;color=2088FF" /></a>
</p>

**火纹个人助手** 是一款面向个人游玩的原生 Android（Jetpack Compose）伴侣应用，自适应**手机竖屏底部导航栏**与**平板横屏侧边导航栏 + 双栏工作台**。应用内置三作离线 SQLite 资料库、全应用原版头像与游戏式对话剧场，重点围绕《万缕千丝》的多线养成、乱数反推与转职规划构建闭环，同时提供《风花雪月》期望转职规划、《Engage》固定成长推算器、三作 N 人并排对比以及应用内安全更新。

---

## 核心功能概览

| 模块 | 当前已实现能力 | 状态说明 |
| :--- | :--- | :--- |
| **多线融合 × Switch 截屏 OCR** | 按需下载 14.9 MB 本地 PP-OCRv4 模型，离线批量识别 NS 状态截图（自动识别角色、篇章纹章、等级、职业、九维属性并做总和校验），一键写入多线融合面板横向对比同一可挖角角色在四条路线的峰值与路线子集损益 | 已完成 |
| **战策参谋（AI + 离线三作规划）** | 支持多模型配置（主对话 / 记忆压缩分轨路由）、自动记忆与上下文压缩、Markdown 表格与图鉴引用，**内置三作离线成长规划器**（配置 API Key 后开启对话参谋）。《万缕千丝》转职分档方案支持**一键导入角色个人培养计划**逐步打卡 | 已完成 |
| **乱数反推与 99 级养成工作台** | 录入 4 次升级即可通过 GPU Compute Shader / 多核 CPU 定位种子，预览至 Lv.99 的每次跳点与考试门槛、同种子换职对比、手动编排/导入个人培养计划并逐步打卡 | 已完成 |
| **三作离线图鉴与模糊搜索** | 内置《万缕千丝》《风花雪月》《Engage》合计 62 分类 7,937 条离线词条与 2,592 张图鉴配图，全站模糊联想下拉搜索、头部优先原版角色头像筛选与阅读位置记忆 | 已完成 |
| **角色页自定义排序与游戏式对话剧场** | 三作角色详情支持按作品拖动调整页签和区块顺序并即时保存；全应用统一 `ActorAvatar` 四档头部优先原版头像与男女主角错位双头像；补齐三作餐桌/赠礼中文台词（含《万缕千丝》866 句）并接入长项折叠；支援剧场默认展开，逐句演播在已验证选项处暂停等待选择并仅播放对应分支，图文全文按所选路线阅读、其他回应折叠可查 | 已完成 |
| **三作任意人数角色并排对比** | 三部作品全面接入同作任意人数（N ≥ 2）并排对比，拆分为「属性 / 特技与资质 / 可学技能」三个子视图；固定左列搭配同步横滑表头、带头像差异速览（并列双头像）、星标关注、百分点差值与类别筛选可学技能矩阵 | 已完成 |
| **攻略百科、成长模拟与私人梯度榜** | 四线任务清单、时间轴、用餐三人搭配、礼物/支援/逗鸟/种植/复兴/剧场/防剧透结局、多阶段成长模拟器、私人梯度榜（含多人头像簇） | 已完成 |
| **应用内安全更新与双链路校验** | 基于 GitHub Releases 的离线感知自动/手动检查、可忽略版本提示、4 档直连/代理模式（含版本直连 + 仅 APK 走代理）与双通道连通诊断、3× 空间预检、计费网络确认及 SHA-256 / Asset Digest / 同证书同包名双重核验 | 已完成 |
| **多存档与加密 WebDAV 同步** | 多周目存档隔离、DAG 修订历史与冲突提示、口令加密本地备份、端到端加密 WebDAV 同步 | 已完成 |
| **《万缕千丝》离线世界地图** | 支持 5 篇章地形底图缩放浏览、点位分类筛选与文字搜索、探索进度打卡、基于当前路网的起终点路线估算与 PNG 导出 | 持续迭代 |

---

## 全功能实机与模拟器界面一览

以下 **69 张截图** 均为真实运行画面，均已按最新 **v0.3.5** 界面就地更新（撤除旧版纯文本逗鸟、旧版无头像/折叠支援与旧版首页/好感图），涵盖 **30 张核心功能截图**、**5 张自定义排序与原版图标实机截图**、**14 张三作 N 人并排对比实机截图**，以及 **20 张 v0.3.5 全应用头像、游戏式对话剧场与应用内安全更新实机截图**（按对应功能直接融入首页、4.1–4.3 与第六节展示）。

### 一、多线培养对比 × Switch 截屏本地 OCR 批量识别

针对《万缕千丝》中可跨多条路线挖角培养的角色（如亚历珊德拉、皮特鲁、媞雅拉、伊欧、米迦艾拉等），支持直接导入 Switch 状态截图离线批量识别九维属性，免去手抄，在多线融合面板中直接对比四线峰值并决定保留哪几条线。

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/10c_ocr_batch_review_tablet.png" alt="NS 截图本地 OCR 批量识别与审核" width="480" /><br />
      <b>Switch 截图本地 OCR 批量识别审核</b><br />
      <sub>本地 PP-OCRv4 离线识图，自动识别角色/篇章纹章/九维属性并做能力总和校验，确认后一键批量写入</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/10a_route_merge_overview_tablet.png" alt="四线多路线融合总览矩阵" width="480" /><br />
      <b>多线融合总览矩阵（真实四线可挖角角色）</b><br />
      <sub>一屏汇总亚历珊德拉、伊欧、米迦艾拉、皮特鲁等跨线角色在各线的峰值属性来源、自选总和与损益差值</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/10b_route_merge_detail_tablet.png" alt="单人四线属性横向对比" width="760" /><br />
      <b>单人四线横向对比（亚历珊德拉）</b><br />
      <sub>表头可自由勾选参与融合的路线，绿色星标自动标注各项峰值与融合上限，右上角直达图鉴</sub>
    </td>
  </tr>
</table>

### 二、战策参谋（AI 对话 + 三作规划 → 一键导入角色个人培养计划）

支持「离线快捷」与「对话参谋」双模式。在对话或离线模式下算出的《万缕千丝》**转职分档方案**，可直接在卡片中切换档位、展开查看逐级收益，并点击 **「一键导入成长工作台」** 直接落盘为该角色的个人培养计划，在工作台中按步打卡推进。

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/11b_agent_chat_markdown_import_tablet.png" alt="战策参谋 AI 对话模式与 Markdown 表格引用" width="480" /><br />
      <b>战策参谋 · 对话模式</b><br />
      <sub>工具调用轨迹、Markdown 表格渲染、可点击图鉴引用徽标，以及新建会话 / 压缩上下文 / 记入记忆 / 分叉</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/11_agent_fw_tiered_tablet.png" alt="万缕千丝转职分档方案" width="480" /><br />
      <b>《万缕千丝》转职分档方案</b><br />
      <sub>支持前期未解锁职业门控（默认 Lv.10 起）、路线限定过滤、<code>需考试解锁</code> 门槛明细与加权跳过</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/09b_workbench_plan_tab_tablet.png" alt="从战策参谋一键导入后的角色个人培养计划" width="760" /><br />
      <b>一键导入直通「角色个人培养计划」</b><br />
      <sub>点选方案卡片导入后，自动生成皮特鲁 <code>Lv.5 → Lv.25</code> 完整 24 步个人计划，支持逐步打卡「完成当前步」、回退、临时插入考试/转职与保存方案</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/12_agent_3h_planner_tablet.png" alt="风花雪月期望转职规划" width="310" /><br />
      <b>《风花雪月》期望转职规划</b><br />
      <sub>9 维 2 点保底重抽精确期望 + <code>Lv.10 重骑士</code> 考证蹭保底</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/13_agent_engage_planner_tablet.png" alt="Engage固定成长精确推算" width="310" /><br />
      <b>《Engage》固定成长推算</b><br />
      <sub>满 100 进 1 确定性推算、大师证晋升差值、9 维含体格与余数</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/14_agent_engage_expanded_tablet.png" alt="三作规划可展开逐级预览表" width="310" /><br />
      <b>可展开逐级跳点明细</b><br />
      <sub>提前预览每一级跳点（+1/+2）或当前面板与剩余积分</sub>
    </td>
  </tr>
</table>

### 三、乱数种子反推、99 级养成工作台、成长模拟与私人梯度榜

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/05_tools_hub_phone.png" alt="工具中心手机视图" width="240" /><br />
      <b>工具中心（手机竖屏）</b><br />
      <sub>战策参谋、已定位种子的快捷角色卡与常用实用工具</sub>
    </td>
    <td align="center" width="67%">
      <img src="docs/screenshots/09a_seed_search_tablet.png" alt="乱数种子反推录入界面" width="500" /><br />
      <b>乱数种子反推（手动录入 / 记录册 / Buddy 备份）</b><br />
      <sub>录满 4 次实测升级即可定位种子（支持移动端 GPU Compute Shader 与多核无除法 CPU 自动回退）</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/09_seed_workbench_tablet.png" alt="99 级乱数逐级预览工作台" width="480" /><br />
      <b>99 级乱数预览与换职对比</b><br />
      <sub>展示后续至 Lv.99 每一级九维跳点、考试最低概率门槛、跳过/考试与同种子换职对比</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/09c_growth_sim_tablet.png" alt="多阶段成长模拟与导出" width="480" /><br />
      <b>成长模拟与试算</b><br />
      <sub>自由配置多阶段职业与升级数，查看随机期望 / 固定成长余数，支持基准锁定对比与 JSON/PNG 导出</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/09d_tier_list_tablet.png" alt="私人角色梯度榜" width="760" /><br />
      <b>私人梯度榜</b><br />
      <sub>支持新建多份个人梯度榜、自定义档位、调整角色顺位、写培养评语并导入/导出 JSON</sub>
    </td>
  </tr>
</table>

### 四、三作全离线图鉴、角色详情与游戏式对话剧场

三部作品的角色详情页均提供**初始属性 / 成长率 / 上限修正分位评级、结构化可学技能矩阵（支持筛选角色专属 / 隐藏通用或纹章士传授 / 搜索）、按作品拖动自定义页签与区块顺序、原版礼物/特技/武器资质图标、多造型立绘切换**，以及**同作任意人数（N ≥ 2）并排对比三大子视图矩阵**。

全应用人物卡片与三作支援、逗鸟、课堂问答、烦恼信箱、茶会及餐桌/赠礼台词均已统一升级为**头部优先 `ActorAvatar` 原版头像 + 男女主角双头像选项 + 游戏式对话框**；三作当前支援等级默认展开进入**逐句演播 / 图文全文双模式阅读器**（仍可手动收起），已验证分歧支持在选项处暂停并按所选路线演播，图文全文同步折叠其他回应。

#### 4.1 首页更新横幅、全站模糊搜索与《万缕千丝》角色详情 & 游戏式剧场

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/51_v035_home_updater_banner_badge_tablet.png" alt="首页总览、发现新版本横幅与我的红点提示" width="250" /><br />
      <b>首页总览 × 应用更新横幅</b><br />
      <sub>三作切换栏、工作台进度、顶部可忽略更新横幅与底部「我的」红点提示</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/02b_fuzzy_search_dropdown_phone.png" alt="全站模糊联想下拉搜索" width="250" /><br />
      <b>全站模糊联想下拉</b><br />
      <sub>输入子序列（如 <code>皮鲁</code>）实时弹出带头像候选条目，点选直达详情</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/02_atlas_fw_characters_phone.png" alt="万缕千丝头像视觉筛选" width="250" /><br />
      <b>《万缕千丝》视觉头像筛选</b><br />
      <sub>按主角路线与势力阵营头像卡片快速筛选 76 名角色</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/02c_fw_character_detail_tablet.png" alt="万缕千丝角色总览与成长率分位" width="480" /><br />
      <b>《万缕千丝》角色详情 · 基础与成长率</b><br />
      <sub>全角色成长率四分位色卡、收藏、笔记、加入比较与四大专题页签</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/02d_fw_char_skills_tablet.png" alt="万缕千丝角色可学技能矩阵" width="480" /><br />
      <b>《万缕千丝》角色 · 可学技能矩阵</b><br />
      <sub>按武器/熟练度分类展示 60 项可学特技与战技，支持「角色专属/隐藏通用技能」筛选与搜索</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/37_v035_fw_chinese_quotes_tablet.png" alt="万缕千丝中文食堂台词、前4条折叠与全部展开控制栏" width="360" /><br />
      <b>《万缕千丝》好感与支援 · 866 条简体中文台词与折叠</b><br />
      <sub>866 条食堂/赠礼台词默认优先显示中文译文并支持一键切换日/英，长列表前 4 条预览可按需展开</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/40_v035_fw_bird_protagonist_duo_tablet.png" alt="万缕千丝逗鸟问答与主角男女双头像最优反应" width="360" /><br />
      <b>《万缕千丝》逗鸟问答 · 游戏式对话 × 主角双头像</b><br />
      <sub>角色台词与推荐「最优反应」全面升级为游戏式对白框架与独立男/女主错位双头像，下方同步收录防剧透结局</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/38_v035_fw_support_stage_tablet.png" alt="万缕千丝逐句演播双立绘舞台模式" width="360" /><br />
      <b>《万缕千丝》支援剧场 · 逐句演播双立绘舞台</b><br />
      <sub>发言角色高清立绘配倾听搭档锚点、风格化对话框及顶部进度与中/英/日切换栏，支持点按继续与进度持久化</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/39_v035_fw_fulltext_protagonist_duo_tablet.png" alt="万缕千丝图文全文与男女伊修玛尔独立双头像选项" width="360" /><br />
      <b>《万缕千丝》支援剧场 · 图文全文 × 伊修玛尔双头像</b><br />
      <sub>同角色连续台词分组归并，选项卡片展示独立男/女主伊修玛尔错位双头像，支持「从此句演播 ▶」</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/49_v035_fw_branch_choice_tablet.png" alt="万缕千丝支援演播选项分歧与路线选择" width="360" /><br />
      <b>《万缕千丝》支援演播 · 分支选择与改选</b><br />
      <sub>在已验证分支点暂停等待选择，选定后仅播放该路线并在汇合点继续，退回选择点可随时改选其他回应</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/50_v035_fw_branch_fulltext_tablet.png" alt="万缕千丝图文全文显示所选回应并收起其他回应" width="360" /><br />
      <b>《万缕千丝》图文全文 · 按路线阅读与折叠其他回应</b><br />
      <sub>正文跟随所选回应展开，其他分支收纳在「查看其他回应」中，点开后可对照查看或直接切入该分支演播</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/25_v034_fw_4char_stats_tablet.png" alt="万缕千丝 4 人属性并排对比与带头像差异速览" width="360" /><br />
      <b>《万缕千丝》角色并排对比 · 属性与头像速览</b><br />
      <sub>点击「加入比较」或顶栏入口可任选 N 名角色并排对比初始属性、成长率与上限，差异速览展示领先者头像与相对基准差值</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/28_v034_fw_4char_skills_matrix_tablet.png" alt="万缕千丝 4 人可学技能类别筛选与矩阵表" width="360" /><br />
      <b>《万缕千丝》角色并排对比 · 可学技能矩阵</b><br />
      <sub>在「可学技能」页签按学习类别筛选、隐藏通用或搜索技能，横向对齐对照多名角色的习得条件、射程与差异，点击直达技能详情</sub>
    </td>
  </tr>
</table>

#### 4.2 《风花雪月》角色详情、学院问答与游戏式支援剧场

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/07_atlas_3h_detail_tablet.png" alt="风花雪月角色初始面板" width="480" /><br />
      <b>《风花雪月》角色 · 初始属性与个人特技</b><br />
      <sub>学级筛选、纹章标签、默认/五年后立绘切换、个人特技与 40 角色分位评级</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/07d_3h_char_timeskip_growth_tablet.png" alt="风花雪月角色成长率与入队挖角条件" width="480" /><br />
      <b>《风花雪月》角色 · 成长率与四线挖角门槛</b><br />
      <sub>成长率分位与合计值（如 370%）、可用路线标签、挖角属性/技能门槛与入队武装</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/07b_3h_char_skills_tablet.png" alt="风花雪月角色可学技能矩阵" width="480" /><br />
      <b>《风花雪月》角色 · 可学技能矩阵（含五年后造型）</b><br />
      <sub>展示 75 项可学特技/战技/魔法、武器初始等级与「★ 擅长 / 才能绽放」，支持隐藏通用技能与搜索</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/41_v035_th_folding_and_quotes_tablet.png" alt="风花雪月角色页一键展开收起与食堂台词" width="360" /><br />
      <b>《风花雪月》好感与支援 · 一键展开/收起与 507 条中文台词</b><br />
      <sub>提供「全部展开 / 收起长项」控制栏与各卡片独立折叠，507 条官方中文餐桌/送礼/失物台词即点即查</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/42_v035_th_lecture_protagonist_duo_tablet.png" alt="风花雪月课堂问答贝雷特贝雷丝双头像选择" width="360" /><br />
      <b>《风花雪月》课堂教导问答 × 贝雷特/贝雷丝双头像</b><br />
      <sub>学生提问框配头部优先头像，「你的回答 · 主角选择」横幅直观并列男女贝雷特头像及同学反应头像</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/53_v035_th_advice_box_duo_tablet.png" alt="风花雪月烦恼信箱游戏式对话框与男女贝雷特双头像建议" width="360" /><br />
      <b>《风花雪月》烦恼信箱 × 贝雷特/贝雷丝双头像</b><br />
      <sub>学生投书统一接入羊皮纸游戏式对话框与头部优先头像，主角建议标明男女贝雷特双头像与绿色最佳答案</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/56_v035_th_support_stage_tablet.png" alt="风花雪月支援角色头像快捷入口与逐句演播舞台" width="360" /><br />
      <b>《风花雪月》支援剧场 · 头像快捷入口与逐句演播舞台</b><br />
      <sub>顶部支援角色快捷入口补齐原版人物头像，当前支援等级默认展开进入高清立绘逐句演播舞台</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/43_v035_th_rhea_choice_stage_tablet.png" alt="风花雪月蕾雅支援逐句演播双主角选项舞台" width="360" /><br />
      <b>《风花雪月》支援剧场 · 选项双立绘舞台（贝雷特 · 贝雷丝）</b><br />
      <sub>推进至选项回合时，舞台主立绘卡片并列展示男/女贝雷特半身像与「你的选择 · 主角回应」</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/17_v033_three_houses_meal_tiles_tablet.png" alt="风花雪月料理偏好等宽排列与长名称显示" width="360" /><br />
      <b>《风花雪月》料理偏好对齐排版</b><br />
      <sub>菜名等宽网格对齐，长名称完整换行展示</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/15_v033_character_order_tablet.png" alt="三作通用角色页拖动排序与保存" width="360" /><br />
      <b>三作通用 · 角色页拖动自定义排序</b><br />
      <sub>拖动调整「栏目顺序」与「内容顺序」，按当前作品独立保存并即时生效，支持取消与恢复默认</sub>
    </td>
  </tr>
</table>

#### 4.3 《Engage（结合）》角色、原版图标、纹章士与支援剧场

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/03_atlas_engage_home_phone.png" alt="Engage 首页与专题入口" width="240" /><br />
      <b>《Engage》资料首页</b><br />
      <sub>25 类 2,846 条离线资料，含 42 角色、20 纹章士与 483 牵绊戒指</sub>
    </td>
    <td align="center" width="67%">
      <img src="docs/screenshots/03c_engage_char_overview_tablet.png" alt="Engage 角色按国家筛选与初始属性" width="500" /><br />
      <b>《Engage》角色 · 国家筛选、多造型与初始面板</b><br />
      <sub>按里特司/费列聂/布罗帝亚/索尔姆/伊尔席翁筛选，支持多造型切换、个人特技与含初始 SP / 体格的分位面板</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/03d_engage_char_growth_caps_tablet.png" alt="Engage 角色成长率与能力上限修正" width="480" /><br />
      <b>《Engage》角色 · 成长率与能力上限修正</b><br />
      <sub>个人成长率分位（含体格）、角色专属能力上限正负修正色卡与入队章节/武装</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/54_v035_engage_dlc_portraits_tablet.png" alt="Engage邪龙之章DLC角色拉法尔与爱尔原版头像补全" width="360" /><br />
      <b>《Engage》DLC 角色拉法尔 / 爱尔原版头像补全</b><br />
      <sub>补齐邪龙之章 DLC 角色原版高清头像并按头部优先对齐裁切，消除人物列表与检索结果空白头像</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/19_v033_engage_personal_class_skills_tablet.png" alt="Engage 安娜个人特技与兵种特技的原版游戏图标" width="360" /><br />
      <b>《Engage》原版特技图标与技能矩阵</b><br />
      <sub>个人特技与兵种特技接入游戏原版图标，支持「角色专属 / 隐藏纹章士传授」筛选、搜索与自定义排序</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/20_v033_engage_proficiency_icons_tablet.png" alt="Engage 武器资质的原版图标与天性擅长标记" width="360" /><br />
      <b>《Engage》原版武器资质图标与天性擅长</b><br />
      <sub>剑、枪、斧、弓、短剑、魔法、杖、体术配齐原版图标，同步标记「天生 / 天性擅长」与牵绊等级</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/16_v033_engage_gift_icons_tablet.png" alt="Engage 原版共用礼物图标与对齐排版" width="360" /><br />
      <b>《Engage》原版礼物图标与对齐排版</b><br />
      <sub>按喜欢 / 不喜欢分组对齐展示礼物偏好，并接入《Engage》原版共用礼物图标</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/44_v035_engage_quotes_cleaned_tablet.png" alt="Engage清理元数据后的中文食堂台词与一键收起" width="360" /><br />
      <b>《Engage》好感与支援 · 净版中文餐桌台词与折叠</b><br />
      <sub>彻底清理 146 处英文情绪/站位元数据标签，同步接入全部展开/收起长项栏与前 4 条台词预览折叠</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/45_v035_engage_support_stage_tablet.png" alt="Engage逐句演播双角色立绘与风格化对话窗" width="360" /><br />
      <b>《Engage》支援剧场 · 逐句演播舞台与对话框架</b><br />
      <sub>索拉涅尔蓝色徽章调性对话窗配合双人高清半身立绘与倾听搭档，支持逐句与全文切换</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/55_v035_engage_fulltext_avatars_tablet.png" alt="Engage图文全文A-B-A头像边框区分与从此句演播" width="360" /><br />
      <b>《Engage》支援剧场 · 图文全文 A→B→A 头像与回合色阶</b><br />
      <sub>每次发言组均保留对应原版头像、姓名牌、克制微色阶边框区分与防误触「从此句演播 ▶」跳转</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/03b_engage_detail_tablet.png" alt="Engage 纹章士双栏详情" width="480" /><br />
      <b>《Engage》纹章士双栏详情</b><br />
      <sub>20 位纹章士完整登场章节、入队条件、满级牵绊属性加成与声优/技能档案</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/48_v035_narrow_dark_reader_phone.png" alt="360dp 1.3x大字深色模式阅读器" width="360" /><br />
      <b>360dp / 1.3× 大字深色图文阅读</b><br />
      <sub>手机窄屏与 1.3 倍系统字体下操作栏自动折行且不挤压正文，独立男/女主双头像选项依旧清晰可辨</sub>
    </td>
  </tr>
</table>

#### 4.4 三作 N 人角色并排对比、头像速览与技能矩阵（v0.3.4 实机）

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/23_v034_catalog_entry_strip_tablet.png" alt="角色图鉴入口与底部已选 N 人快捷条" width="360" /><br />
      <b>全作统一入口与已选快捷条</b><br />
      <sub>角色列表右上角提供「角色对比」入口，详情页与图鉴共享「已选 N 人」头像栏与状态保存</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/24_v034_picker_multiselect_tablet.png" alt="连续多选对比角色弹窗" width="360" /><br />
      <b>无上限连续多选选人器</b><br />
      <sub>支持同一作品内连续勾选或移除任意多名角色，即时高亮已加入状态并点击「完成」进入对照</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/26_v034_fw_focused_diff_only_tablet.png" alt="重点关注星标与只看差异模式" width="360" /><br />
      <b>星标「重点关注」与「只看差异」</b><br />
      <sub>星标锁定每组最多 3 项关注指标置顶速览并点击定位跳转，可一键过滤全等属性与清除关注</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/27_v034_fw_growth_pp_tablet.png" alt="个人成长率百分点差值与合计行" width="360" /><br />
      <b>个人成长百分点差值与合计</b><br />
      <sub>成长率差值按百分点（<code>pt</code>）计算，差异速览并列时自动叠放双头像，底部对齐汇总合计</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/36_v034_fw_4char_traits_tablet.png" alt="万缕千丝 4 人个人特技与血印资质同步横滑对照" width="360" /><br />
      <b>《万缕千丝》特技与资质对照</b><br />
      <sub>同步横滑并排展示固有特技、血印纹章加成与解锁特技，底部可展开入队条件、可用路线与初始武装</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/29_v034_th_4char_traits_tablet.png" alt="风花雪月 4 人个人特技与武器资质同步横滑对照" width="360" /><br />
      <b>《风花雪月》特技与武器资质矩阵</b><br />
      <sub>固有特技、纹章与 11 项武器资质及才能绽放随表头同步横滑并排展示，保留次要背景折叠查验</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/35_v034_th_4char_skills_matrix_tablet.png" alt="风花雪月 4 人可学技能类别筛选与矩阵表" width="360" /><br />
      <b>《风花雪月》4 人可学技能矩阵</b><br />
      <sub>按剑/枪/斧/弓/理学/信仰分类筛选并高亮差异，直观对照各角色习得等级门槛、战技射程与 <code>—</code></sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/30_v034_th_missing_caps_tablet.png" alt="风花雪月能力上限未收录显式缺口提示" width="360" /><br />
      <b>组级资料缺口显式标注</b><br />
      <sub>《风花雪月》当前离线包未收录能力上限时禁用误导性排行并弹出「未收录」说明</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/31_v034_engage_caps_gap_tablet.png" alt="Engage 能力上限修正含 DLC 角色拉法尔未收录" width="360" /><br />
      <b>《Engage》上限与单角未收录</b><br />
      <sub>《Engage》部分角色缺失上限时保留完整占位为「未收录」并诚实标注「已录最高」，不填 0 误导比较</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/32_v034_engage_4char_dark_tablet.png" alt="深色主题 Engage 4 人属性并排对比" width="360" /><br />
      <b>《Engage》深色主题 4 人属性对比</b><br />
      <sub>《Engage》4 人九维面板（含体格）、基准列底纹与红陶/钢蓝双轨高亮在深色主题下清晰可读</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/33_v034_engage_4char_skills_dark_tablet.png" alt="深色主题 Engage 4 人可学技能矩阵" width="360" /><br />
      <b>《Engage》深色主题可学技能矩阵</b><br />
      <sub>可按个人/兵种/武器分类对照或隐藏纹章士传授技能，直观识别天生擅长与初始熟练度差异</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/34_v034_narrow_phone_4char_stats.png" alt="窄屏大字模式下 4 人属性对比同步横滑" width="360" /><br />
      <b>360dp / 1.3× 大字自适应横滑</b><br />
      <sub>手机窄屏配合 1.3 倍系统字号仍保持左列固定与首屏可见属性行，并提示横向滑动查看更多角色</sub>
    </td>
  </tr>
</table>

### 五、攻略百科与《万缕千丝》世界地图

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/04_guides_hub_phone.png" alt="攻略百科中心" width="240" /><br />
      <b>攻略百科中心</b><br />
      <sub>四线任务清单、时间轴、挑战书、机制公式及全套日常社交攻略</sub>
    </td>
    <td align="center" width="67%">
      <img src="docs/screenshots/04b_guide_dining_tablet.png" alt="用餐三人搭配攻略" width="500" /><br />
      <b>用餐三人搭配查询</b><br />
      <sub>按角色/菜品反查或自由组合三位角色，自动匹配共同偏好料理与关系等级</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/08_world_map_tablet.png" alt="《万缕千丝》离线世界地图" width="760" /><br />
      <b>《万缕千丝》离线世界地图</b><br />
      <sub>支持 5 篇章地形底图缩放、点位分类筛选与搜索、探索进度打卡，以及起终点路线参考与 PNG 导出</sub>
    </td>
  </tr>
</table>

### 六、我的：个人头像记录、应用内安全更新、端侧 OCR、同步与资料来源

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/46_v035_personal_avatars_updater_tablet.png" alt="我的页面四线融合亚历珊德拉头像与梯度榜头像簇" width="360" /><br />
      <b>「我的」四线融合记录头像与梯度榜头像簇</b><br />
      <sub>跨记录头像解析（四线融合亚历珊德拉、收藏夹），梯度榜展示 3 枚错位头像簇 + <code>+N</code> 溢出角标</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/52_v035_updater_panel_dark_phone.png" alt="深色窄屏应用更新面板、Markdown更新日志与传输模式" width="360" /><br />
      <b>应用内安全更新面板与 Markdown 日志</b><br />
      <sub>清理版 Markdown 更新日志、可折叠「版本与安全校验信息」、手动检查 / 连通性测试与四档传输模式</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/47_v035_updater_proxy_integrity_tablet.png" alt="应用内更新双链路连通性诊断与SHA-256安全校验界面示例" width="360" /><br />
      <b>应用内更新校验与双链路代理预览（测试示例）</b><br />
      <sub>展示 SHA-256 与 Asset Digest 校验、同证书签名提示、API/APK 双通道连通诊断及代理前缀路由预览（图中哈希与代理域名为本地验证示例）</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/06_personal_sync_phone.png" alt="我的设置与端侧 OCR 模型管理" width="270" /><br />
      <b>偏好设置、本地 OCR 与同步入口</b><br />
      <sub>浅色/深色主题、阅读位置记忆、14.9 MB 本地 PP-OCRv4 模型按需下载/删除、战策参谋配置、多存档与加密 WebDAV 同步</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/06b_personal_sources_phone.png" alt="App 内来源与权利完整可点击链接" width="270" /><br />
      <b>App 内「来源与权利」</b><br />
      <sub>完整列出本项目所引用的所有资料网站、参考仓库、端侧模型与开源组件链接，点击可直接跳转查看</sub>
    </td>
  </tr>
</table>

---

## 离线数据包实测规模

| 离线资料包 | 内置数据库 | 分类数 | 词条与核心内容 | 图鉴配图 |
| :--- | :--- | :---: | :--- | :---: |
| **《万缕千丝》图鉴与攻略** | `wiki/content.db` | 23 | **3,244 词条** / 6,021 关联（76 角色、63 职业、577 特技、435 战技、478 武器、2,016 支援对、463 机制、485 逗鸟、206 结局、866 句三语食堂与赠礼台词） | 915 张 |
| **《风花雪月》资料包** | `games/three-houses/pack.db` | 14 | **1,847 词条** / 2,047 关联（40 角色全中文面板、成长、课堂问答与烦恼信箱、全 40 角色茶会含 DLC 与蕾雅、507 句中文餐桌/送礼/失物台词、47 份人物头像、92 职业、367 技能战技、353 装备、84 章节、304 支援） | 572 张 |
| **《Engage》资料包** | `games/engage/pack.db` | 25 | **2,846 词条**（42 主角团与 42 份头像、383 句中文食堂/下厨/赠礼台词、299 段双语支援全文、68 职业含 59 完整上下限、20 纹章士三段详情、483 牵绊戒指四阶切换、21 外传、6 邪龙之章、40 主厨 + 47 品质前缀料理、531 特技、405 武器、108 井掉落、765 成就） | 1,105 张 |
| **《万缕千丝》世界地图** | `world-map/maps.db` | 5 篇章 | **1,242 点位**（18 类型）、**163 素材**（2,839 采集点）、**61,438 路网节点**、60,753 道路边 | 离线地形底图 |

---

## 技术架构与目录

采用 **`:core-domain`（纯 Kotlin 领域与算法引擎）+ `:android-app`（Jetpack Compose Material 3 客户端）** 双模块结构：

```text
fireemblem/
├── core-domain/          # 纯 JVM Kotlin：乱数/期望/固定成长规划引擎、对话阅读与分支路由、
│                         # 模糊匹配、OCR 文本解析、地图路网、更新策略、Agent 协议与 DAG 同步
├── android-app/          # Android Jetpack Compose 客户端：双端自适应 UI、游戏式对话剧场、
│                         # 统一头像缓存、GPU 反推、PP-OCRv4、SQLite 离线库、应用内更新与 WebDAV
├── tools/                # Python 离线资料构建管线（SQLite / WebP / 译文校对 / 规则基线与校验）
├── .github/workflows/    # GitHub Actions 自动测试、构建与 Release 发布工作流
└── docs/screenshots/     # 手机与平板端最新实机与模拟器展示截图
```

---

## 本地构建与 GitHub Actions 自动发布

### 本地构建

- **环境要求**：JDK 21、Android SDK（`compileSdk 37` / `targetSdk 36`）；如需从本地原始 `data/` 重建资料包，还需 Python 3 + Pillow。
- **使用预制离线资源包构建**（无需本地 `data/`）：
  1. 从 Releases 的 [`assets-v1`](https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/assets-v1) 下载 `offline-assets-pack.zip`，解压到任意目录（例如 `./prebuilt-assets`）。
  2. 执行测试、Lint 并构建 Debug APK：
     ```bash
     ./gradlew :core-domain:test :android-app:lintDebug :android-app:assembleDebug -PprebuiltAssetsDir=./prebuilt-assets
     ```

### GitHub Actions 工作流

仓库将持续集成、正式发布、离线资源同步和 `latest` 入口刷新拆分为 4 个工作流：

| 工作流 | 触发时机 | 主要职责 |
| --- | --- | --- |
| [Android CI](.github/workflows/ci.yml) | 开发分支推送、指向 `main` 的 PR、`main` 上测试/工具变更，或手动触发 | 运行单元测试、Lint 和 Debug APK 构建，上传临时构建产物。 |
| [Build and Release Android APK](.github/workflows/release-apk.yml) | `main` 源码/构建配置/`VERSION` 变更、推送 `vX.Y.Z` 标签，或手动触发 | 校验并签名构建 Release APK，创建独立版本 Release、生成更新日志与 SHA-256，并同步 `latest` 入口。 |
| [Update Offline Assets](.github/workflows/update-assets.yml) | 向 `assets-pack` 分支推送离线资源包，或在 `main` 手动触发 | 校验资源包并更新 `assets-v1`；资源更新后默认触发新版 APK 发布。 |
| [Repair Latest Release Alias](.github/workflows/repair-latest.yml) | 手动触发（或发布同步脚本变更时自动运行） | 刷新 `latest` 下载入口指向最新正式版。 |

### 发布与离线资源更新

- **文档提交跳过发版**：仅修改 README、文档、截图、`CHANGELOG.md`、测试或数据脚本时，推送到 `main` 会自动跳过 APK 构建与发版。
- **版本管理**：正式版默认自动递增 patch 版本，也可通过 `VERSION` 文件或手动触发输入指定版本号；各版本 Release 独立保留，最新版本可从 [GitHub Releases](https://github.com/renyumeng1/fireemblem-wiki-app/releases/latest) 获取。
- **离线资源更新**：在本地运行 Gradle 资源生成任务及 `tools/game-data/build_offline_assets_pack.py` 生成 ZIP 与 SHA-256 后，推送至 `assets-pack` 分支根目录即可同步到 `assets-v1`（若推送到无 workflow 的分支，可在 Actions 手动执行 **Update Offline Assets**）。

### Actions Secrets 配置

在仓库 **Settings → Secrets and variables → Actions** 中配置以下 Secrets：

#### 1. 正式发布固定签名（必填）

GitHub Actions 构建机每次运行都是全新临时环境，正式发布需配置固定签名证书，使新版本可直接覆盖安装并保留本地存档：

| Secret 名称 | 说明 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Keystore 文件的 Base64 字符串 |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore 密码 |
| `ANDROID_KEY_ALIAS` | 密钥别名（Alias） |
| `ANDROID_KEY_PASSWORD` | 密钥密码 |

#### 2. 进阶与可选配置

| Secret 名称 | 说明 |
| --- | --- |
| `RELEASE_PAT` | 仅授权本仓库的 fine-grained PAT（需 `Contents` / `Workflows` 读写权限），用于同步 `latest` Tag 与维护历史版本归档；常规 CI 与发布默认使用 `GITHUB_TOKEN`。 |
| `ASSETS_PACK_URL` | 自定义离线资源包下载地址；配置后优先于 `assets-pack` 分支使用。 |
| `ASSETS_PACK_SHA256` | 与 `ASSETS_PACK_URL` 配套的 SHA-256 校验值。 |

---

## 功能规划（Roadmap）

### 已完成里程碑

- [x] **v0.1**：《万缕千丝》离线图鉴、基础离线世界地图、四线任务清单与日常攻略、多存档与端到端加密 WebDAV 同步。
- [x] **v0.15**：GPU Compute Shader 乱数种子反推、99 级养成工作台、多线融合面板、端侧 PP-OCRv4 Switch 截图批量识别、接入《风花雪月》与《Engage》离线资料包。
- [x] **v0.2**：战策参谋多模型分轨路由与自动记忆/压缩、全站模糊搜索与视觉头像筛选、阅读滚动位置还原、《万缕千丝》转职分档方案（前期门控 + `需考试解锁` + 一键导入角色个人培养计划）、《风花雪月》精确 2 点保底重抽与考证蹭保底规划、《Engage》固定成长推算器。
- [x] **v0.3**：《风花雪月》课堂教导问答 + 烦恼信箱 + 全 40 名角色（含灰狼 DLC / 锥里察 / 安娜 / 蕾雅）茶会指南；《Engage》25 分类图鉴与 9 大详情 Hub 全面重构（纹章士 3 分栏、牵绊戒指 S/A/B/C 切换、外传与邪龙之章、40 主厨 + 47 前缀料理、刻印/投资/井掉落），以及 GitHub Actions 版本化 Release 与自动功能更新日志。
- [x] **v0.3.2**：调整《万缕千丝》角色详情「好感与支援」为礼物偏好 → 料理偏好 → 支援对象（默认收起）并支持各子栏独立折叠，补全实机回归测试与版号同步。
- [x] **v0.3.3**：三作角色详情支持按作品拖动排序并即时保存；礼物与料理偏好对齐排版并接入原版礼物图标（两作料理配图待补）；《Engage》补齐个人特技、兵种特技与 8 类武器资质原版图标；支援对话默认显示中文并按等级折叠，优先采用官方中文，其余段落附带来源标注的机器译文并保留原文切换、选项与分支。
- [x] **v0.3.4**：三部作品全面接入同作任意人数（N ≥ 2）角色并排对比与连续多选选人器，拆分为「属性 / 特技与资质 / 可学技能」三大子视图，采用固定左列与同步横滑表头、带头像差异速览（并列双头像）、星标重点关注、百分点差值、合计行与类别筛选可学技能矩阵，并显式标注组级及单角未收录资料缺口。
- [x] **v0.3.5**：全应用人物卡片、攻略列表与个人多线融合/梯度榜/收藏记录统一升级为头部优先 `ActorAvatar` 四档组件与 89 份三作角色头像；玩家选项统一采用男 + 女主角错位双头像与舞台并列双立绘；三作支援剧场默认展开当前等级（可手动收起），接入游戏式逐句演播 / 带头像图文全文双模式阅读器（已验证分歧支持在选项处暂停并仅播放所选路线、图文全文按路线阅读并折叠其他回应、人工对照原文校对 355 条机翻台词），同步覆盖逗鸟、课堂/烦恼/茶会及三作食堂赠礼台词（补齐《万缕千丝》866 条中文餐桌与赠礼台词，清理《Engage》146 处元数据标签，并为《风花雪月》《Engage》补齐长项与分栏折叠）；集成基于 GitHub Releases 的应用内安全更新（双链路连通诊断、代理加速、清理版更新日志与 SHA-256 / 证书核验）。
- [x] **v0.3.5.1**：本地 `codex` 对照日/英双语原文与官方术语表完成《万缕千丝》全量支援对话与餐桌赠礼台词、《Engage》邪龙之章全部 23 组 DLC 支援对话的去机翻味润色与误译纠偏（累计 14,772 条哈希绑定校对记录）；全面清洗《风花雪月》支援中混入的 `If battle ...` / `Else` / `Unknown` 等英文与剧情条件标签并剥离为纯中文 `剧情条件`；扩展 CI 发版规则与应用内更新解析器以支持 `X.Y.Z.W` 四段式热修版本。

### 长期方向

- [ ] **完善世界地图功能**：补全剧情阶段封锁条件、点位与图鉴/任务/种植采集的双向联动、更直观的路线步骤列表与标记管理。
- [ ] **《Engage》纹章士 & 继承技能配装联动**：结合内置 20 纹章士与 531 特技，规划 SP 预算、牵绊解锁顺序与武器刻印并接入战策参谋。
- [ ] **《风花雪月》熟练度与周常教学排程**：联动每阶段职业技能门槛（如斧 A / 飞行 A），辅助规划指导进度与才能绽放。
- [ ] **跨作 OCR 批量识图扩展**：将 Switch 端侧 OCR 批量识别扩展至《风花雪月》与《Engage》角色状态截图，直接导入对应规划器。
- [ ] **WebDAV 增量同步与大屏体验增强**：优化多设备日常同步速度，新增双角色养成路线并排对比视图。

---

## 资料来源与第三方组件

本项目离线资料、算法规则与端侧能力整理或引用自以下网站、开源项目与公开模型（详见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)）：

### 游戏资料与算法参考来源

| 作品 / 模块 | 来源名称 | 网址 / 仓库 | 用途说明 |
| :--- | :--- | :--- | :--- |
| **《万缕千丝》图鉴与攻略** | 《火焰之纹章 万紫千红》社区在线数据表 | https://docs.qq.com/sheet/DV0N0VUZLSXRmUWFq?tab=lnafol | 角色、职业、血印、特技、战技、魔法、武器、饰品、道具、外传、支线、坐骑、军团、礼物、料理、时间轴、挑战书等图鉴数据 |
| **《万缕千丝》地图与专题** | fireemblem.top | https://fireemblem.top/ | 世界地图地形与路网点位（`/api/world-map`）、结局后日谈（`/topics/endings`）、种植（`/database/planting`）、支援（`/archive/supports`）、系统机制与成长公式（`/archive/mechanics`、`/topics/growth-mechanics`）、成长模拟参考（`/tools/growth-simulator`） |
| **《万缕千丝》逗鸟问答** | KeenGamer / RaiderKing（经社区在线表校对） | https://www.keengamer.com/ · https://raiderking.com/ | Perfect Bird Time 全角色逗鸟问答参考 |
| **《万缕千丝》乱数算法参考** | FE_Rigging_Buddy | https://github.com/kskdmcph58-lgtm/FE_Rigging_Buddy | 乱数种子反推、成长预测规则基线（参考提交 `016f048b5c636035ac0b56b0c4b9d89a742fba4a`）与角色头像索引；当前规则基线按「凯伊篇」与「其它路线」区分 |
| **《万缕千丝》支援与餐桌赠礼原文** | Fire-Emblem-Fortune-Weave-Unburger | https://github.com/rsc-pl/Fire-Emblem-Fortune-Weave-Unburger | 官方日文与英文支援对话、食堂料理与赠礼反应原文（固定修订 `994d4560`；中文译文由开发期本地 `HY-MT1.5-1.8B` 翻译并经 13,230 条对照日/英原文复核校对，明确标示来源） |
| **《风花雪月》基础图鉴与头像** | Fire Emblem Wiki (fireemblemwiki.org) | https://fireemblemwiki.org/ | 角色、职业、初始属性与成长率、技能、战技、魔法、武器、道具、纹章、骑士团、章节、支援、礼物、餐厅、茶会数据及非可操控人物头像/原版礼物图标 |
| **《风花雪月》部分素材** | Fire Emblem Wiki (Fandom) | https://fireemblem.fandom.com/ | 部分角色立绘与图标素材 |
| **《风花雪月》数值交叉核对** | Serenes Forest | https://serenesforest.net/three-houses/ | 职业成长率与骑士团数值交叉参考 |
| **《风花雪月》中文支援与学院台词** | Fedatamine | https://houses.fedatamine.com/zh-cn/ | 简体中文支援对话、课堂问答、烦恼信箱、茶会话题及 507 句食堂/赠礼/失物台词 |
| **《风花雪月》中文译名对照** | 萌娘百科 (Moegirlpedia) | https://zh.moegirl.org.cn/火焰之纹章_风花雪月 | 部分角色与词条简体中文译名对照 |
| **《Engage》核心资料** | 《火焰之纹章 ENGAGE结合》社区在线数据表 | 社区整理 Excel 表格 | 角色、职业基础值/成长率/上限、纹章士、牵绊戒指、特技、武器装备、索拉涅尔活动与成就资料 |
| **《Engage》中文支援与餐桌台词** | FE17-DOC / Serenes Forest | https://github.com/laqieer/FE17-DOC · https://serenesforest.net/engage/script/support-conversations/ | 本体 208 组官方简体中文支援与 383 句食堂/下厨/赠礼台词（固定修订 `99677e4c`），及邪龙之章 23 组 DLC 英文支援原文（中文附开发期机翻与人工校对） |
| **《Engage》章节、技能图标与 DLC 头像** | Fire Emblem Wiki / TriangleAttack | https://fireemblemwiki.org/wiki/List_of_chapters_in_Fire_Emblem_Engage · https://fe17.triangleattack.com/items/pretty_pebble | 章节索引、70 枚原版个人/兵种特技图标、共用礼物图标及 DLC 角色拉法尔/爱尔头像 |

### 端侧模型与开源依赖

- **端侧中文 OCR 模型**：**RapidOCR / PaddleOCR PP-OCRv4（Mobile ONNX）**，由用户按需从公开仓库下载，不随 APK 预装：
  - ModelScope：https://www.modelscope.cn/models/RapidAI/RapidOCR
  - Hugging Face：https://huggingface.co/RapidAI/RapidOCR （镜像：https://hf-mirror.com/RapidAI/RapidOCR ）
- **核心开源库**：Jetpack Compose & Material 3 · AndroidX WorkManager · [ONNX Runtime Android](https://github.com/microsoft/onnxruntime) · [OkHttp](https://github.com/square/okhttp) · [Anthropic Java SDK](https://github.com/anthropics/anthropic-sdk-java) · Kotlinx Serialization & Coroutines。

---

## 免责声明

请在使用、构建或参考本项目前仔细阅读以下声明：

1. **非官方个人伴侣工具**：本项目为个人学习、研究与游玩辅助用途开发的非商业、非官方工具，与 **Nintendo（任天堂）**、**Intelligent Systems** 或任何游戏发行方、资料站点无任何隶属、合作或官方背书关系。
2. **知识产权与侵权联系**：《火焰纹章（Fire Emblem）》系列名称、角色设定、数值、图标、立绘、世界地图、游戏文本及各社区攻略站整理内容的相关权益均归其原版权方与原始作者/社区贡献者所有。本仓库不包含游戏本体程序、ROM 或破解内容，且严禁用于任何商业用途。**如任何版权方、网站或作者认为本项目引用的资料、链接或预制资源包侵犯了您的合法权益，请通过 GitHub Issue 联系，我们将在核实后第一时间删除相关内容。**
3. **数值与规划仅供参考**：应用内的图鉴数据、机制公式、乱数预测、期望成长及固定成长推算均基于社区公开资料与特定版本实测整理，不保证在游戏后续官方补丁更新后始终 100% 一致；因版本变动、录入误差、OCR 误识别或 AI 回复偏差导致的养成结果差异，请以游戏内实际显示为准，建议导入重要规划前核对确认并做好存档备份。
4. **AI 接口与隐私责任（BYOK）**：应用本身不提供、不代理、不内置任何商业大模型服务或免费额度。对话参谋所需的 API Key 与接口地址均由用户自行配置并仅使用 `AndroidKeyStore` 加密存储于本机，由此产生的第三方 API 调用费用、速率限制、内容合规性与服务商隐私条款均由用户自行承担并遵守对应服务商协议。
5. **无担保声明（AS-IS）**：本项目按「现状（AS-IS）」提供，不附带任何明示或暗示的适销性、特定用途适用性或不侵权担保。因使用本软件（包括但不限于本地存储、加密备份口令遗忘、第三方 WebDAV 服务异常等）造成的任何直接或间接数据损失，开发者不承担赔偿责任；请妥善保管加密备份口令并定期备份个人数据。
