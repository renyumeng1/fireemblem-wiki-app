# 更新日志（Changelog）

## [0.3.6] - 2026-12-05

### 《万缕千丝》世界地图交互大重构与全应用联动
- **原生图标、云层地形与 SVG 贝塞尔路网（Schema v2）**：升级离线地图库至 Schema v2，接入云层版世界地图底图（`terrain.webp`）、全部 `18` 种游戏原生据点图标（`type-0.png`–`type-17.png`）、`4,770` 条贝塞尔道路轮廓与 `10` 处王都城内快传缩略图锚点，以清晰层级视觉取代旧版红点折线视图。
- **分级显示与防重叠采集生态**：总览缩放层级保持界面整洁（`< 1.45×`）；放大（`>= 2.0×` 显露路网节点，`>= 2.5×` 或开启筛选/搜索/素材 PIN）自动避让重叠并展露可采集素材胶囊。同步支持 `21` 项 4 分组筛选面板、素材 PIN 轮巡、名声关所/救济免门禁评估与单事务批量探索标记/撤销。
- **完整地点生态卡片与采集巡游规划**：据点详情弹窗整合探索权重池（`598` 项）、迷宫（`411` 项）与宝箱（`133` 项）、据点设施、招募（`435` 项）、任务（`177` 项）、驿站确认（`28` 个）与笔记书签；路线规划器统一支持 A→B 最短路及多素材贪心集合覆盖 + 2-opt 采集巡游（自动混排步行与已确认驿站换乘）。
- **Wiki / 复兴 / 战役攻略双向跳转**：Wiki 词条（`147/163` 种地图素材已精确关联 `content.db`）新增「世界地图分布」与「地图采集高亮」，据点详情支持一键跳回 Wiki 词条；复兴指南支持将全部缺口素材一键导入地图采集路线，战役攻略支持卡片内一键「地图定位」。

## [0.3.5.1] - 2026-12-03

### 支援对话与台词本地化质量全面校对
- **《万缕千丝》全量支援与餐桌/赠礼台词精校**：对照日文原音台词（`jp`）与官方英文（`en`）及全库术语表，借助本地 `codex` 完成全部 `238` 组支援对话（累计校验并保留 `12,477` 条哈希绑定精校台词）与全部 `866` 条食堂共餐/赠礼反应台词（累计 `753` 条精校）的语义纠偏、人称口吻统一及“去机翻味”润色（例如统一 `大斗技场 / 斗技场`、`鞑古扎`、`天冠`、`戏曲`、`封笔` 等用词并修复误译）。
- **《Engage》邪龙之章 DLC 支援台词全面校对**：围绕《Engage》官中角色性格与神龙/邪龙/索拉涅尔/约定戒指/异形兵等官方定名，对全部 `23` 组 DLC 支援对话（累计 `1,542` 条精校，合计三项共 `14,772` 条哈希绑定复核记录，仍如实保留机器翻译来源标注）完成语感润色。

### 《风花雪月》支援条件分支清洗与 4 段式热修版号支持
- **修复《风花雪月》支援对话混入英文条件文本与误判玩家选项问题**：将 `If battle ... not completed/completed`、`Else`、`Unknown`、`... is alive & recruited`、`... support level ...` 及 `第一部/第二部/路线章节/男女贝雷特` 分支从 `选项`（`choice`）剥离并本地化为纯中文 `剧情条件`（`stage_direction`），避免条件文本触发主角双头像选项卡片，同时全面保留真玩家对话选项的 `choice` 交互。
- **4 段式热修版本号兼容**：扩展 GitHub Actions 自动发版脚本（[release-apk.yml](.github/workflows/release-apk.yml)、[refresh-latest.sh](tools/ci/refresh-latest.sh)、[release-changelog.py](tools/ci/release-changelog.py)）及应用内 `ReleaseVersion` 解析器以支持 `vX.Y.Z.W` 四段式热修版本（提示：已发布的 `v0.3.5` 旧包体仅解析三段式版本号，升级至本版请从 GitHub Releases 下载覆盖安装；自 `0.3.5.1` 起应用内更新可直接识别后续四段式热修版）。

## [0.3.5] - 2026-12-02

### 全应用角色头像统一与主角双头像
- 全应用人物相关卡片统一升级为头部优先裁切的 `ActorAvatar` 四档组件（`XS / SM / MD / Stage`），低分辨率立绘自动保留清晰边框不强行放大。
- 修复「我的」页面中《万缕千丝》四线融合记录、种子工作台、升级记录、养成计划与个人收藏梯度榜的头像匹配逻辑，支持按角色记录与别名匹配还原对应头像，个人梯度榜支持至多 3 枚错位头像簇 + `+N` 溢出标识。
- 全面补全三作非可操控与支援对话人物头像：接入《风花雪月》47 份、`《Engage》` 42 份人物头像，并以《万缕千丝》独立男/女伊修玛尔单人头像替换双人合照裁切。
- 玩家选择统一引入**主角男 + 女错位双头像**（`贝雷特 · 贝雷丝` / `琉尔（男 · 女）` / `伊修玛尔（男 · 女）`），在三作支援对话分歧、逐句演播选项舞台、《风花雪月》课堂问答/烦恼信箱建议，以及《万缕千丝》逗鸟问答最优反应中清晰区分「玩家回应」与 NPC 发言。

### 游戏式对话阅读器、分支路由与三作餐桌/赠礼台词中文化
- 全新 `UnifiedDialogueReader` 支持**逐句演播**（高分辨率立绘舞台、倾听搭档锚点、风格化对话框与点按继续）与**图文全文**（头像分级边框、同角色连续发言归并、防误触 `从此句演播 ▶` 跳转）双模式切换，并在设备本地持久化阅读进度、分支选择与阅读模式；三作当前支援等级默认展开剧场（仍可手动收起），显式点击「剧场演播」或「图文全文」时优先按所选模式打开。
- 为已验证来源的支援选项引入**分支按选择演播与路线折叠**：逐句演播在分支点暂停等待选择，选定后仅播放该选项回应并在汇合点继续，退回选择点可改选；图文全文默认按当前/首选路线展示（主角选择项保留男女双头像），其他回应收纳在「查看其他回应」中并支持直接切入演播；语言切换在对齐时保持进度与已选分支。
- 对《万缕千丝》（328 条）与《Engage》DLC（27 条）合计 355 条机器翻译支援台词进行人工对照原文复核与哈希绑定校对（仍如实保留机器翻译来源标注）。
- 为《万缕千丝》866 条食堂料理（482 条）与赠礼反应（384 条）实录台词补齐本地简体中文翻译，默认优先展示中文并保留中 / 日 / 英一键对照切换；同步清理《Engage》餐桌与赠礼台词中的 146 处 `[角色] Emotion` 元数据标签。
- 为《风花雪月》与《Engage》角色详情页统一补齐独立卡片折叠、`全部展开 / 收起长项` 一键控制栏，以及茶会终轮台词与三作餐桌/赠礼台词的前 4 条默认折叠预览（并在食堂与礼物图鉴内默认折叠台词以免遮挡偏好列表）。

### 应用内安全更新与传输校验
- 内置 GitHub Releases 应用内安全更新系统：「我的」导航红点提示、可忽略版本的首页/个人页更新卡片、清理构建标记后的 Markdown 更新日志、可展开「版本与安全校验信息」（预期 SHA-256、GitHub Asset Digest 与同证书同包名双重核验），以及 `3×` 包体可用空间与计费网络确认。
- 支持**自动（直连优先，失败走代理）** / **仅官方直连** / **版本直连 · 代理下载 APK** / **优先使用代理** 与自定义 HTTPS 代理前缀，提供「测试连通性」独立诊断版本接口与 APK 代理通道，并通过显式 JSON 模型替代反射序列化保障持久化稳定。

### 实机界面预览
<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/37_v035_fw_chinese_quotes_tablet.png" alt="万缕千丝中文食堂台词、前4条预览折叠与一键展开栏" width="360" /><br />
      <b>《万缕千丝》简体中文餐桌台词与长项折叠</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/38_v035_fw_support_stage_tablet.png" alt="万缕千丝支援逐句演播舞台模式" width="360" /><br />
      <b>《万缕千丝》逐句演播双立绘舞台与中/英/日切换</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/39_v035_fw_fulltext_protagonist_duo_tablet.png" alt="万缕千丝图文全文与男女伊修玛尔独立双头像选项" width="360" /><br />
      <b>《万缕千丝》图文全文与男/女主伊修玛尔选项</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/40_v035_fw_bird_protagonist_duo_tablet.png" alt="万缕千丝逗鸟问答与主角男女双头像最优反应" width="360" /><br />
      <b>《万缕千丝》逗鸟问答 × 主角双头像最优反应</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/41_v035_th_folding_and_quotes_tablet.png" alt="风花雪月角色页一键展开收起长项与食堂台词" width="360" /><br />
      <b>《风花雪月》分栏独立折叠与长项控制栏</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/42_v035_th_lecture_protagonist_duo_tablet.png" alt="风花雪月课堂问答贝雷特贝雷丝双头像选择" width="360" /><br />
      <b>《风花雪月》课堂问答 · 贝雷特/贝雷丝双头像</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/43_v035_th_rhea_choice_stage_tablet.png" alt="风花雪月蕾雅支援逐句演播双主角选项舞台" width="360" /><br />
      <b>逐句演播舞台 · 主角回应（贝雷特·贝雷丝）</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/44_v035_engage_quotes_cleaned_tablet.png" alt="Engage清理元数据后的中文食堂台词与一键收起" width="360" /><br />
      <b>《Engage》净版中文餐桌台词与折叠预览</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/45_v035_engage_support_stage_tablet.png" alt="Engage逐句演播双角色立绘与风格化对话窗" width="360" /><br />
      <b>《Engage》逐句演播舞台与风格化对话框架</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/46_v035_personal_avatars_updater_tablet.png" alt="我的页面四线融合亚历珊德拉头像与梯度榜头像簇" width="360" /><br />
      <b>「我的」四线融合角色头像、梯度榜头像簇与收藏</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/47_v035_updater_proxy_integrity_tablet.png" alt="应用内更新双链路连通性诊断与SHA-256安全校验" width="360" /><br />
      <b>应用更新 · SHA-256 校验与双链路代理预览</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/48_v035_narrow_dark_reader_phone.png" alt="360dp 1.3x大字深色模式阅读器" width="360" /><br />
      <b>360dp / 1.3× 大字深色图文阅读与双头像选项</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/49_v035_fw_branch_choice_tablet.png" alt="万缕千丝支援演播选项分歧与路线选择" width="360" /><br />
      <b>支援演播按选择播放与改选</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/50_v035_fw_branch_fulltext_tablet.png" alt="万缕千丝图文全文显示所选回应并收起其他回应" width="360" /><br />
      <b>图文全文按路线阅读与折叠其他回应</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/51_v035_home_updater_banner_badge_tablet.png" alt="首页发现新版本更新横幅与底部我的红点提示" width="360" /><br />
      <b>首页更新横幅与「我的」红点提示</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/52_v035_updater_panel_dark_phone.png" alt="深色窄屏应用更新面板、Markdown更新日志与传输模式" width="360" /><br />
      <b>深色窄屏应用更新面板与 Markdown 日志</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/53_v035_th_advice_box_duo_tablet.png" alt="风花雪月烦恼信箱游戏式对话框与男女贝雷特双头像建议" width="360" /><br />
      <b>《风花雪月》烦恼信箱 × 贝雷特/贝雷丝双头像</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/56_v035_th_support_stage_tablet.png" alt="风花雪月支援角色头像快捷入口与逐句演播舞台" width="360" /><br />
      <b>《风花雪月》支援入口头像与逐句演播舞台</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/54_v035_engage_dlc_portraits_tablet.png" alt="Engage邪龙之章DLC角色拉法尔与爱尔原版头像补全" width="360" /><br />
      <b>《Engage》DLC 角色拉法尔 / 爱尔头像补全</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/55_v035_engage_fulltext_avatars_tablet.png" alt="Engage图文全文A-B-A头像边框区分与从此句演播" width="360" /><br />
      <b>《Engage》图文全文 A→B→A 头像与回合色阶</b>
    </td>
  </tr>
</table>

## [0.3.4] - 2026-12-01

### 三作角色并排对比
- 三部作品（《万缕千丝》《风花雪月》《Engage》）全面接入同作角色并排对比，解除 3 人上限，支持任意人数同时对比；选人弹窗支持连续多选与即时增删。
- 对比页拆分为「属性」「特技与资质」「可学技能」三个子视图，采用固定左列与同步横滑表头设计，置顶角色栏点击头像切换基准，底部独立提供「详情」与移除操作，并保留原版详情返回栈。
- 「差异速览」横向芯片直接展示领先角色头像（并列显示双头像）与差值，点击即可定位并高亮对应属性行；支持星标关注（每组最多 3 项）、只看差异、百分点差值（`pt`）、合计行与未收录项显式标注。
- 「可学技能」改用类别筛选芯片与 N 人对齐矩阵表，左列展示技能图标与名称（点击直达技能详情），右侧逐列对照 `✓` / 习得条件与射程 / `—`，支持「只看差异」「隐藏通用/纹章士」与关键词搜索。

### 实机界面预览
<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/23_v034_catalog_entry_strip_tablet.png" alt="角色图鉴入口与底部已选 N 人快捷条" width="360" /><br />
      <b>全作统一入口与「已选 N 人」快捷条</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/24_v034_picker_multiselect_tablet.png" alt="连续多选对比角色弹窗" width="360" /><br />
      <b>无人数上限的连续多选选人器</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/25_v034_fw_4char_stats_tablet.png" alt="万缕千丝 4 人属性并排对比与带头像差异速览" width="360" /><br />
      <b>《万缕千丝》4 人并排对比 · 属性表与头像速览</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/26_v034_fw_focused_diff_only_tablet.png" alt="重点关注星标与只看差异模式" width="360" /><br />
      <b>星标「重点关注（2/3）」与「只看差异」过滤</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/27_v034_fw_growth_pp_tablet.png" alt="个人成长率百分点差值与合计行" width="360" /><br />
      <b>个人成长百分点差值（pt）与合计行</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/28_v034_fw_4char_skills_matrix_tablet.png" alt="可学技能类别筛选与 N 人对齐矩阵表" width="360" /><br />
      <b>可学技能差异 · 类别筛选与 N 人矩阵对照</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/29_v034_th_4char_traits_tablet.png" alt="风花雪月 4 人个人特技与武器资质同步横滑对照" width="360" /><br />
      <b>《风花雪月》4 人特技与武器资质矩阵</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/30_v034_th_missing_caps_tablet.png" alt="风花雪月能力上限未收录显式缺口提示" width="360" /><br />
      <b>《风花雪月》「上限修正 · 未收录」诚实缺口提示</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/31_v034_engage_caps_gap_tablet.png" alt="Engage 能力上限修正含 DLC 角色拉法尔未收录" width="360" /><br />
      <b>《Engage》能力上限与单角缺口（「已录最高」）</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/32_v034_engage_4char_dark_tablet.png" alt="深色主题 Engage 4 人属性并排对比" width="360" /><br />
      <b>深色主题 · 《Engage》4 人同屏对比</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/33_v034_engage_4char_skills_dark_tablet.png" alt="深色主题 Engage 4 人可学技能矩阵" width="360" /><br />
      <b>深色主题 · 《Engage》可学技能矩阵</b>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/34_v034_narrow_phone_4char_stats.png" alt="窄屏大字模式下 4 人属性对比同步横滑" width="360" /><br />
      <b>360dp / 1.3× 大字自适应同步横滑表</b>
    </td>
  </tr>
</table>

## [0.3.3] - 2026-11-30

### 角色查阅与支援体验
- 三作角色详情支持拖动调整分栏及内容顺序，按游戏保存，支持取消与恢复默认；保存后立即展示调整结果，「全部总览」也会采用保存的顺序。
- 礼物与料理偏好改为对齐的图片与名称布局，长名称完整换行；保留《万缕千丝》离线物品原图，并为《风花雪月》和《Engage》接入游戏原版礼物图标。
- 支援对话默认显示中文，正文初始收起，按等级展开阅读；保留选项与分支。已有官方中文直接使用，缺少官方中文的已补充资料提供标明来源的中文机器译文，并保留原文查阅。
- 《Engage》角色技能与资质使用对应游戏原版图标，完善技能身份、离线资源与页面展示的匹配。
- 支援加成与解锁条件可展开查阅，另设查看对方角色的入口；新增资料随应用离线提供，并保留原文来源。
- 修复排序草稿在屏幕旋转后丢失、Engage 支援加成对应角色错误的问题；支援读取失败支持重试，尚未收录的解锁条件会明确标注。

## [0.3.2] - 2026-11-30

### 修复与交互优化
- **调整《万缕千丝》角色详情「好感与支援」展示顺序与独立折叠**
  - 将区块内三张子卡片调整为 **「礼物偏好（默认展开）→ 料理偏好（默认展开）→ 支援对象（默认收起）」**，解决支援对象头像列表过长导致礼物与餐饮偏好被挤出首屏的问题。
  - 沿用现有卡片配色与视觉风格，点击三个子卡片标题均可独立展开/收起；顶部「全部展开」联动展开三栏，「收起长项」同步收起支援对象列表。
  - 在 `WikiCatalogScreenTest` 补充 `characterSocialSectionsToggleIndependentlyWithSupportsLastAndCollapsed` 回归用例，并在平板 `iPA2693` 实机完成全套 28 项界面测试与截图验收。

## [0.3.1] - 2026-11-29

### 构建与发布体系优化
- **固定下载入口与历史版本归档**
  - 新增滚动 `latest` 发布入口（自动同步最高语义化版本的 APK、SHA-256 校验文件与版本发布说明），保留各正式版本独立的 GitHub Release，避免旧版本发布时回退最新下载入口。
  - 新增旧版 `v0.2.0` 归档迁移流程（保留原始签名 APK、校验文件及发布说明，并关联原始提交），避免刷新 `latest` 时丢失历史版本。
- 本版仅调整 GitHub Actions 发布流程，三作离线资料库与应用功能沿用 v0.3.0。

## [0.3.0] - 2026-11-28

### 新增与重构亮点
- **《火焰纹章 Engage》25 分类图鉴与 9 大详情 Hub 全面重构**
  - **纹章士三段式 Wiki Hub**：`结合实战`（结合指令技 / 结合特技 / 结合武器 + 战斗风格特化高亮）、`继承与牵绊`（内置 SP/效果搜索与牵绊解锁资质）、`刻印与关联`（关联纹章刻印六维对比、对应外传攻略及 S 阶牵绊戒指直达）。
  - **牵绊戒指重构与四阶切换**：剔除 9 条无数据 `-` 占位符（保留 483 枚真实戒指），属性补正键名与列表副标题全部中文化（如 `HP +2`、`魔力 +1`），详情支持 **S / A / B / C 阶同角色即时切换对照** 与 S 阶专属特技高亮。
  - **外传与邪龙之章对齐**：修复 21 关外传因列键排序错位导致的报酬错乱问题，全部 21 关配齐纹章士/角色立绘与分类筛选，邪龙之章 DLC 关卡去重合并为 6 关，并完善了通关关键收益、宝箱/掉落明细与暂借出战单位展示卡片。
  - **料理系统重构**：拆分为 **40 位主厨指南**（40/40 配齐头像、4 档熟练度色阶与拿手/翻车菜品）与 **47 种品质前缀**（全员加成/触发条件加成与可触发主厨联动），彻底清理 `"一般"` 无效刷屏项。
  - **国家投资、纹章刻印、兵器/井掉落与好感矩阵**：为国家投资（Lv.1–Lv.5 分档切换）、纹章刻印（六维增减色彩网格）、武器资质、礼物/支援矩阵、DLC 角色初期装备与不知之井掉落（108 条）打造专属结构化卡片并消除多份重复 JSON 文本墙。
- **《风花雪月》课堂问答、烦恼信箱与全员茶会指南**
  - 补全 38 名角色 76 题课堂教导问答与 144 条烦恼信箱建议；覆盖全部 40 名角色（含灰狼学级 4 名 DLC 角色、锥里察、安娜与蕾雅；康丝坦洁室内外共 18 条终局评价）完整茶会选答攻略。
- **构建、检索与 CI 发布体系升级**
  - 跨作战策 RAG 检索同步支持 Engage 全部结构化详情档案；新增 Engage UI 实机回归验证套件与 `-PdebugAppIdSuffix` 隔离调试构建支持。
  - GitHub Actions 升级为按语义化版本号独立发布 GitHub Release（不再反复覆盖单一 `latest`），并自动结合 `CHANGELOG.md`、提交记录与离线库实测规模生成版本发布说明。

## [0.2.0] - 2026-11-27

- 战策参谋 V2：多模型分轨路由、自动记忆与上下文压缩、离线三作成长规划器与《万缕千丝》转职分档方案一键导入。
- 端侧 PP-OCRv4 Switch 状态截图批量识图与四线多路线融合总览矩阵。
- 全站模糊联想下拉搜索、三作头像视觉筛选与阅读滚动位置记忆还原。
