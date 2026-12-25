# 合规模块 AI 开发规范

本文件适用于 `etd-business-compliance` 及其子目录，与仓库根目录的 `AGENTS.md` 一起执行。修改规则、采集器、评估器、报告、统计或复扫逻辑前，先核对下列约定。涉及公共 SQL 和管理平台时，同步核对两端契约。

## 单条规则只允许六种检测结果

**必须复用 `org.etd.compliance.engine.constant.CheckStatus`。未经用户明确要求变更六态契约，禁止新增、改名、删除、合并状态或改变已有含义。** 新增规则、平台、数据来源或评估器均沿用此约定。

先读 `src/main/java/org/etd/compliance/engine/` 下的 `constant/CheckStatus.java`、`core/CheckReason.java` 和 `core/ComplianceRuleEngine.java`。Java 统一引用枚举，接口使用 `CheckStatus.getCode()` 定义的编码。禁止另建等价枚举、字符串常量、数字状态码、布尔结论或别名。禁止恢复 `SKIPPED`。

| 唯一编码 | 字典标签 | 判定依据 |
|---|---|---|
| `PASSED` | 已通过 | 已确认适用，必要证据完整且符合要求 |
| `FAILED` | 未通过 | 已确认适用，证据足以证明存在问题 |
| `UNKNOWN` | 证据不足 | 缺少必要输入、主动跳过采集、证据冲突或适用性尚未确定 |
| `NOT_APPLICABLE` | 不适用 | 已有事实证明平台、市场或业务场景不在规则范围内 |
| `MANUAL_REVIEW` | 需人工确认 | 已有相关线索，自动化无法可靠裁定，需要人工核实 |
| `ERROR` | 检测异常 | 采集、解析、探测或执行发生异常，或缺少对应评估实现 |

## 遇到新场景怎么处理

1. 先判断适用性。明确排除才用 `NOT_APPLICABLE`。地区限定规则缺少发行市场时用 `UNKNOWN`。
2. 区分未采集、采集失败和已完整采集。禁止把缺失输入默认成 `false`、零或空集合。显式否和已核实的空集合是有效证据，结论由规则决定。
3. 区分探测动作和被检对象。未发起探测用 `UNKNOWN`，探测超时用 `ERROR`。若规则要求页面可访问，已确认的 HTTP 404 可判 `FAILED`。HTTP 200 但未取得正文时，依赖正文的检查仍为 `UNKNOWN`。
4. 评估器必须明确返回 `RuleDecision`。返回 `null` 一律按执行异常处理。必须核实证据完整性才可判通过。单条规则执行异常应隔离，继续评估其余规则。
5. **新增解释优先复用 `CheckReason`。** 确需细分原因时，在该枚举中补充原因、中英文说明和对应的已有 `CheckStatus`。禁止把原因、证据采集进度、任务运行状态、风险等级或复扫结果塞进 `CheckStatus`。
6. 若六态确实无法表达需求，先说明具体场景、现有状态为何不足和受影响的接口、数据与页面。取得用户明确授权后再修改契约，禁止先自行定义临时状态。

## 报告、历史和复扫必须一致

- 每次扫描的规则快照中，每条规则在 `ScanReportVO.checks` 中恰好出现一次，`ComplianceFindingVO.status` 必填。不得丢弃不适用或未完成的项目。
- `statusCounts` 必须包含六个编码，零项也要返回。每项计数必须与明细一致，总和等于本次快照规则数。禁止写死规则总数或恢复分组结果数组。
- 仅 `FAILED` 计入原始未通过数与失败编码。原始检查与整改事项允许多对多。不得丢弃关联规则、条款、整改文案和证据。待核实项不能当作已确认违规或通过。
- 评分和整改归并统一在 `core/ScanSummary`、`core/RemediationGrouper` 完成。评估器不得扣分或修改计数，禁止恢复 `complianceScore`、按严重程度加减分、将两个百分比合成总分或预测过审概率。
- `verifiedRuleCount` 为 PASSED + FAILED。`automaticRuleCount` 为已判定数 + UNKNOWN + ERROR。`completionRate` 为已判定数除以自动检查数。`verifiedComplianceRate` 为 PASSED 除以已判定数。均按原始规则统计，百分比取两位小数，分母为零返回 null。MANUAL_REVIEW 单列，NOT_APPLICABLE 排除。
- `pendingRuleCount` 为 UNKNOWN + ERROR + MANUAL_REVIEW。`criticalUnknownRuleCount` 仅统计快照中阻断级且为 UNKNOWN 的子集，不重复累加。阻断项存在或关键检查未完成时禁止给出可直接提交的结论。
- `remediations` 按当前构建内的整改对象和动作归并，`remediationCount` 等于归并后阻断、警告和提示之和。关联规则取最高等级。版本升级按实际匹配的 SDK、依赖坐标和证据相对位置定位，保留受影响版本、升级门槛与全部规则。禁止解析文案、仅按相同字段归并或合并不同模块与构建。新增可共享的整改动作时提供独立的结构化定位依据，未证明共用动作的规则各自保留。
- 历史通过 `ScanHistoryConverter` 与 `ComplianceScanService` 投影原报告。同步核对 `../etd-business-common/sql/compliance.sql`，`failed_rule_count` 保留原始未通过数，`remediation_count` 记录整改数。禁止从三档风险反推失败数，历史不保存原始依赖明细。
- 管理平台 `etd-admin-ui` 复用 `src/apis/compliance/type.ts` 的 `CheckStatus`。展示标签读取系统字典 `compliance_check_status`，初始化定义在 `../etd-business-common/sql/init.sql`。禁止按中文标签判断或在页面另建一套状态定义。
- 复扫按平台、应用和服务端事项键比较。仅 `verifiedRemediations` 明确包含同一对象全部原关联规则时计为修复。规则缺失、证据不足、对象位置变化及部分通过保持待复核，同一对象仍未通过计一次。测试至少覆盖空证据、零分母、原始六态、Billing 通用与专项规则、多个依赖和位置、共享问卷但独立整改、复扫及历史一致性。

## 统一证据模型

修改采集、问卷、探测、评估或报告前，先读 `EvidenceProtocol`、`EvidenceScope`、`CollectionIssue`、`EvidenceInputDTO`、`EvidenceCode`、`EvidenceKind`、`EvidenceResolver`、`EvidenceIndex`、`OnlineEvidence` 和 `RuleEvidence`。未经明确授权禁止另建证据协议、状态或别名。

- 扫描只接受 `ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION` 定义的 `evidenceProtocolVersion`（当前 `1.0`）。与 `collectorVersion`、执行器版本、发布版本及应用版本分别管理。请求、报告、历史列和脱敏快照的协议版本应一致。禁止推断、自动补版本或回填没有证据的历史。
- 扫描使用 `ScanRequestDTO.buildIdentifier` 和 `evidence[]`。每条观测记录字段编码、来源、实际采集范围 `collectionScope`、采集状态、非完整原因 `collectionIssue`、实际值、相对位置、采集时间、采集器版本、构建标识及已知的应用版本。新增字段在 `EvidenceCode` 登记编码和类型，核对 `EvidenceKind`、`EvidenceConverter`、`ScanFacts`、管理端类型及采集范围。禁止恢复平铺请求字段或由评估器直接解析请求。
- 客户端只提交 `BINARY`、`PROJECT_CONFIG`、`QUESTIONNAIRE`。服务端产生 `WEB_PROBE`、`STORE_API`、`PUBLIC_STORE` 并计算可信度 `OBSERVED`、`DECLARED`、`LIMITED`。来源和可信度只描述取证方式，不能替代规则结论。
- `CollectionStatus` 只有 `COMPLETE`、`PARTIAL`、`NOT_COLLECTED`、`COLLECTION_FAILED`、`CONFLICT`。客户端前两种必须有类型正确的值，未采集、失败不得带值，冲突仅由服务端计算。完整的空集合、零、显式否必须保留。部分采集不能证明不存在，禁止默认补全。
- 在归并、在线探测和写入历史前按 `EvidenceProtocol` 校验整批，其他构建也要验证。来源、平台、字段和范围必须匹配。拒绝未声明属性、越界位置、异常原文及伪造可信度。完整不传原因。客户端部分、未采集、失败分别用 `LIMITED_SCOPE`、`MISSING_INPUT`、`PARSE_FAILED`。`INCOMPLETE_RESPONSE`、`NO_RESULT`、`PROBE_FAILED` 仅服务端在线采集使用。
- SDK 识别渠道由范围决定，不靠文件名或采集器版本猜测。单个工程依赖文件完整只能证明该文件内的事实。允许使用明确命中，禁止凭未命中排除整包风险。独立 Android 清单不能提供完整依赖。`inputMode` 不能代替检查结果，16 KB 提醒仅在二进制模式且本次构建有完整无冲突的二进制对齐结果时允许按条件跳过。
- 先隔离构建，再核对已提供的应用版本。仅本次构建的完整无冲突观测进入 `ScanFacts`。同字段的完整值不一致时保留各来源并标记冲突，集合忽略顺序与重复。禁止问卷静默覆盖文件、用已发布商店资料填补待审构建或只保留最高 SDK 版本。
- 新评估器或条件必须在 `RuleEvidence` 核对依赖，含未采集字段。报告通过 `checks[].evidenceCodes` 关联 `evidenceStates` 和 `evidence`。明确不适用的规则保持原判。必要证据不足或冲突用 `UNKNOWN`，采集异常用 `ERROR`。禁止把采集状态并入六态。
- 商店凭据、原始文件及网页正文不得进入证据。新增字段须检查 `EvidenceIndex` 对报告和历史的脱敏投影。历史按构建写入脱敏快照，列表不加载大字段。字典统一维护在 `../etd-business-common/sql/init.sql`，与管理端同步。

## 评估器注册与执行

修改前先读 `core/ComplianceRuleEngine`、`core/RuleEvaluatorRegistry`、`core/RuleEvidence`、`evaluator/RulePrerequisites` 和对应领域实现。

1. 扫描通过 `ComplianceRuleEngine.evaluate` 统一执行固定快照。入口负责逐条执行、隔离异常、保序和统计。禁止在引擎、Controller、Service 或前端重新堆叠按类型分派的业务分支。
2. 优先复用已有 `evaluator_type` 和条件。新增类型在 `ComplianceEngineConstant` 定义唯一显式编码，在 `engine.evaluator` 相应领域枚举增加实现 `RuleEvaluator` 的枚举项。新增独立领域时在 `RuleEvaluatorRegistry` 注册整个枚举。禁止通过枚举名、反射、类名或默认实现推断类型。重复注册立即失败，未注册类型必须产生 `ERROR`。
3. `RulePrerequisites` 统一检查平台、市场、触发条件和必要输入，`Optional.empty()` 仅表示允许继续。共用条件复用 `RuleConditions`。同步维护 `RuleEvidence` 的字段依赖，禁止将独立信号中的缺失项默认判为通过。存在明确风险时可保留已有充分证据支持的结论。
4. 评估器只读取 `RuleContext`，不得修改快照和输入、持有请求状态、联网、读写数据库、拼装展示文案或计分。通过上下文方法明确返回 `RuleDecision`，包含 `CheckReason`、由原因唯一推导的 `CheckStatus`、证据字段和参数。禁止返回空值或让空参数代表通过。执行异常不得中断同批其他规则。
5. 双语文案和整改模板仅由 `RuleResultRenderer` 处理。报告沿用 `checks[].status`、`summary`、`evidenceCodes`、`params`。拆分内部实现不得修改数据库编码、接口字段或在管理端增加判定逻辑。

## 规则配置校验与生效

1. 修改规则前同时核对 `constant/RuleConditionField`、`constant/RuleConditionProfile`、`core/RuleConfigurationValidator` 和实际评估器。字段定义使用显式协议键和原始 JSON 类型，每个可执行条件分支声明准确字段集合、平台及可输出的模板参数。禁止仅根据数据库样本、字段交集、字符串强制转换或评估器名称放行配置。
2. 新增分支同步核对 `RulePrerequisites`、`RuleEvidence`、`RuleConditions` 和中英文文案。引用的问卷必须是已登记且实际可读取的布尔证据，双端规则分别核对两个平台。引用真实启用的 SDK、分类及适用市场。变更构建标记时同步核对 `RuleReachability` 和管理端采集代码，对外部来源与浏览器可采集项作出区分。
3. 目录只经 `RuleSnapshotLoader` 一致性读取和 `RuleEngineSnapshotManager` 校验切换。预检不能改动快照。启动和手动同步只校验数据库中唯一生效的封存。商标同步仅更新工作表，禁止绕过发布流程。禁止跳过坏规则、兜底到全球市场、复用旧校验结果或先替换后校验。冷启动无有效快照时终止，刷新失败保持当前快照。
4. `RuleValidationResult` 按对象编码、字段路径、中文说明定位问题。不可执行的组合、错误引用、同一适用范围下明确相反的布尔要求均阻断生效。相同触发条件和管理端未采集的已知标记留作复核。禁止把校验错误和提示扩充为扫描六态或在校验时改分。
5. X Ads 回归保留非法组合 `hasSdkCode + requireFlagFalse`。有效配置用 `hasAnySdk` 与 `requireFlagFalse` 引用独立的 `hasXAdsPrivacySignals`，美国通用隐私信号不能代答。新增规则时同步更新公共初始化 SQL 与测试，验证引用和文案、正反样本、缺证据、明确不适用、只校验不切换、刷新拒绝与修复后重试。

## 误判边界和逐规则回归

- 规则样本维护在 `src/test/resources/rule-scenarios.json`。每条启用规则按唯一编码登记一项，`RuleScenarioTest` 通过真实初始化 SQL 加载快照，核对样本集合与启用集合完全一致。新增、停用或变更规则时同时复核样本、证据引用和中英文结果。禁止按当前评估器输出反写预期、只统计规则数、跳过失败或修改规则条件制造不适用。
- `scope` 保留触发条件，`normal` 和 `risk` 给出独立输入，缺失场景移除目标证据。默认正反结论为通过和未通过。仅能提示线索的规则显式指定 `riskStatus` 为人工复核，无风险即不触发时指定 `normalStatus` 为不适用。第四项用 `outside` 提供真实排除条件，无排除条件的双端全局规则用 `collectionFailure` 验证采集失败。回归通过率、政策覆盖率、真实准确率分开报告。
- Apple 4.8 分别核实主账号用途、适用例外、等效登录方式。社交 SDK 或权限声明不能单独证明适用或合规。账号删除分开核实应用内发起和网页路径。iOS 只在必须跳到网页时要求直达链接，Android 单独核实 Play 网页入口。
- Billing 使用原生发布依赖版本。桥接库、类名和版本范围不能证明原生版本达标。回归低版本、达标、版本未知、完整未集成、混合模块及采集失败。基础模块上限只比较 `baseModuleDownloadBytes`，整包大小仅作观测。
- 商店查询按提供方、数据范围和完成程度判断。IAP 只匹配本次商品 ID，空结果、截断、历史商品或仅有后台状态均不能证明本次送审完成。Vitals 仅用同一报告日的官方 28 天用户加权整体指标。缺项不得通过，已确认超限仍须保留，已发布流量不得归因给待审构建。测试明确区分合成响应与真实授权接口。
- `web-` 采集器的空标记列表仅能排除其已支持的项目。`RuleReachability` 中标为外部采集的项目，需要本次构建明确的 `EXTERNAL_CHECKS` 完整观测。该范围仅供外部工具提交二进制专项标记，浏览器不得提交。采集器版本和范围声明不构成身份认证。将标记移入浏览器能力集时同步增加解析器和实际采集样本，禁止仅消除校验提示。

## 官方政策库与规则关联

1. 正式依据按 `compliance_policy_source → clause → requirement → checkpoint → checkpoint_rule → compliance_rule_definition` 组织，关联只用各层稳定编码。来源登记和巡检授权分开。仅启用的官方一手文件可引用。订阅、社区、商标及其他辅助数据只作线索。规则的 `guidelineRef`、`officialDocUrl` 或同网址不构成正式映射。
2. 先打开官方原文，核对发布机构、条款位置和要求，记录 `verifiedAt`。不得把录入时间、抓取时间、哈希变化或 AI 整理当成人工审批。按平台、市场、应用类型和触发条件拆分义务，分开维护现行要求、例外、生效日、终止日、获批延期截止日及下一阶段变化。官方未明确的日期留空，禁止默认延长截止日。
3. 每个检查点只回答一个可复核的问题，明确所需证据和人工边界。逐项核对规则实际读取的证据后再关联，允许多对多、未关联的规则和纯人工检查点。不得按关键词补齐关联，不得据关联数量推算政策覆盖率、准确率或自动判定率。政策库不直接改动六态、评分、扣分或整改。
4. `PolicyLibraryLoader` 必须从与规则相同的 `RuleArchive` 读取政策目录，`PolicyLibraryValidator` 校验断链、重复关系、日期和适用范围。不能跳过坏数据切换快照。报告及规则目录的 `policyCheckpointCodes`、政策库和版本号从同一快照取得，禁止扫描时查询实时表或网页。巡检变化不能自动改写、核准或发布条款。
5. 维护公共初始化 SQL、规则版本与实际数据库，联动管理端并运行 `PolicyLibraryTest`、`RuleScenarioTest` 及合规模块回归。验证人工检查点、未关联规则、错误引用拒绝切换、目录与报告一致。索引数量变化须复核每条新增或移除的映射后再更新断言。

## 规则封存、发布与回滚

1. 编辑规则、SDK、分类、双语文案、商标和政策只改变工作表。预检读取 `compliance_release_candidate`，不得直接让工作表参与扫描。新增执行字段要同步检查公共 SQL 视图的字段白名单、稳定排序、`RuleArchive`、加载器、对比页和回归。执行器或证据契约变化时，同步升级 `ComplianceEngineConstant.EXECUTOR_VERSION` 和视图中的版本。执行器不匹配的快照禁止激活。
2. `compliance_rule_release` 一次封存一个完整版本。正文、执行器版本、版本号、原始变更说明和内容摘要不可改写或删除。SHA-256 以原始 UTF-8 正文为准，禁止重序列化后重算。发布事件里使用过的版本号也不得重复使用。安装时在公共 `compliance_data.sql` 结束前显式封存初始版本，应用启动不得补写。
3. 状态只用 `RuleReleaseStatus`。草稿 DRAFT 经核实为 VERIFIED，须填写政策核实和回归记录。已核实版本可立即发布或排为 SCHEDULED，到期重新校验后生效，撤销排期回到 VERIFIED。至多一个排期、一个生效 PUBLISHED。被替换版本变为 RETIRED，回滚必须重新校验并激活原封存。结构校验不能代替人工核实、回归及样本对比，不能以巡检或商标更新自动发布。
4. 发布变更经 `RuleReleaseBizService`，使用 `compliance:release` 独立权限。事务内先取发布锁，核对生效版本、双方修订，校验完整目标，原子切换状态并写入审计流水。排期执行必须锁内复核。数据库提交后才同步节点，加载失败保留旧引用，禁止先替换再验证。不得以本节点状态推断全部实例已同步。
5. 每次扫描只获取一次生效引用。报告和历史必须绑定 `releaseVersion`、`snapshotHash`、`executorVersion` 及构建标识。历史按规则保存当时的六态和证据编码，沿用脱敏证据投影，写入失败不得伪装成成功。查历史时同时核对记录 ID、版本和摘要，只允许读取曾经发布的快照，禁止按现行目录重算、补造缺失历史或将草稿暴露为报告依据。

## SDK 知识库与模块识别

1. 产品用 `compliance_sdk_catalog.product_code`，规则、报告和版本差异引用 `compliance_sdk_module.sdk_code`。一个产品可有多个模块，`sdkCount` 和历史命中数均按模块计。禁止恢复产品表内的指纹、版本及隐私 JSON 大字段，禁止直接读取工作表参与扫描。
2. 按模块分表维护 `fingerprint`、`version_rule`、`dependency`、`data_practice`、`policy` 和 `source`。明细的 `source_code` 必须指向本模块内的启用来源。记录原文、适用版本和真实核对时间，迁移不得刷新旧核对时间。依赖注明目标、平台、直接或间接关系及条件，不沿依赖图推断命中。
3. 统一用 `SdkKnowledge`、`SdkCatalogCode` 和 `SdkCatalogValidator`。指纹按平台、渠道和明确的匹配方式识别。精确标识不得任意前缀匹配。FirebaseCore、产品名和共享仓库不能证明集成 Analytics。桥接库、类名和版本范围不能作为固定原生版本。保留未知坐标及多版本证据。
4. `BASELINE` 只作目录参考，不能用于阻断。`STORE_MINIMUM` 必须有官方依据并核实发行条件和日期，起日包含、止日不含。同平台同类门槛不得重叠。推荐、当前、停止支持、认证版本仅展示。未支持的细分场景不得只靠说明文字配置为通用阻断。缺少版本证据遵循既有六态。
5. 区分默认、可选和待核实的数据行为。来源限定版本时，仅在唯一匹配该版本时预填相关数据项，不自动预填可选行为。模块存在不证明实际收集、共享、跟踪、获同意或符合儿童要求。申报内容只作参考。
6. 结构变更同步更新发布视图字段和稳定顺序、执行器版本、H2 目录投影、管理端知识库与字典。旧执行器仅查历史规则和政策，比较时保留原始 SDK 档案，不允许激活或用现行数据补齐。运行 `SdkKnowledgeTest`、逐规则回归及真实 PostgreSQL 发布测试，验证断链、误匹配、版本窗口和封存隔离。

## Apple 指定清单与 SDK 识别验收

1. 先打开 [Apple 官方清单](https://developer.apple.com/support/third-party-SDK-requirements/)，逐项核实。批次写入 `compliance_sdk_apple_list`，逐行写入 `compliance_sdk_apple_entry`。统计单位是官方条目，组合名称、别名、不同渠道和多个版本均不得重复计算。批次是本地核对日期。独立记录官方条目数，禁止按匹配结果生成分母。
2. 仅允许一个启用批次。每项指定官方名称、规范样本和预期模块，模块内必须有 `APPLE_LIST` 来源。同步检查发布视图、`RuleArchive.appleLists`、`AppleSdkList`、`ReleaseSection`、校验器及 H2 投影。旧执行器只能查历史，不能用当前名单补写旧快照或重新执行旧规则。
3. 名称覆盖只统计 `SdkFingerprintMatcher.coveredAppleModules` 通过生产匹配逻辑唯一命中预期模块且未虚构版本的条目。用独立标注的正负样本另测精准率、召回率和误报，明确分母、样本范围和未覆盖的变体。禁止将本地样本成绩写作真实用户准确率或上架通过率。
4. 正式扫描从 `ScanFacts` 和本构建完整观测确定渠道。手工模块编码不能代替工程文件的真实坐标。区分 Framework、Pod、Flutter、npm、Gradle，不能用共享仓库、基础模块或同名插件证明某一产品已启用。按精确标识优先、最长命名空间其次匹配，同等级冲突写入 `ambiguousDependencies`，不计入已命中、未知需求池或申报模板。保留已确认的低版本，多个合格候选版本不能推断最终版本已确定。
5. 区分上架场景、是否新增、重新打包、二进制依赖、签名以及隐私清单。只有安装包来源可提供 `sdkManifestFiles`，按完整相对框架路径核对直接清单。主应用和扩展同名框架分别保留，根清单、其他目录及 CodeResources 不能代替组件证据。未找到直接文件时还须核实静态链接和资源包。仅因在名单中不得推断违规、功能启用或数据行为。
6. 变更指纹或解析器须运行 `SdkKnowledgeTest`、`RuleReleasePostgresTest` 和完整规则回归。逐项检查无版本、固定版本、双版本和前后缀近似名，额外验证渠道重名、共享桥接库、未命中和来源断链。不能为通过测试而删除冲突样本。

## 政策巡检、影响分析与人工复核

1. 入口统一走 `PolicyMonitorBizService`。仅访问已启用、未删除且明确授权的公开 HTTPS 来源。官方文件须配置 `monitor_title` 并核验标题。每跳核实来源，跨文档重定向、非完整响应、错误页、动态空壳和超限均记异常，禁止将错误页、截断样本或网络异常写成有效基线。外部访问不得占用数据库事务。
2. 首次成功、换址或来源性质改变只建立基线。正文由 `PolicyDocument` 提取，摘要用 SHA-256。相同正文不重复保存。来源修订校验和 `compliance_policy_observation` 追加在同一事务完成。失败不清空有效摘要，商标同步等其他流程不得改写巡检状态。正文只供后台对照，不写入扫描证据、日志、发布视图或前端 HTML。
3. `PolicyImpactAnalyzer` 只从本次固定快照追溯条款、义务、检查点和规则。保留未映射来源与人工检查点，编号、日期和适用条件仅为定位线索。SDK 资料引用、`SdkRuleReference` 显式条件引用与正式条款关系分别保存。不可按中文标题、相似 URL 或关键词补正式关联，也不可按当前目录重算历史影响。
4. 复核状态仅用 `PolicyReviewStatus`。官方变化从 `PENDING` 经人工核实为 `DISMISSED` 或 `CONFIRMED`，仅后者可绑定复核后重新封存、已核实生效且摘要不同的版本进入 `RESOLVED`。操作者取自登录上下文，状态条件更新拒绝重复提交。基线与辅助线索无复核状态。巡检和复核均不写正式政策、不触发发布、不改变检测六态、评分或历史结论。
5. 复查只展示可识别构建最近报告中已检查的候选规则，绑定历史 ID、版本和摘要。缺失记录、纯人工项和当时不适用的项目仍需人工排查。不得将复查清单视为违规或已修复清单。不得自动外发通知。
6. 同步验证 `PolicyMonitorTest`、`RuleReleasePostgresTest`、权限测试与管理端的复核流程。覆盖首次、重复、失效、迟到、辅助线索、无映射、历史冻结、发布关联和复扫。真实网络波动不作为单元测试前提，不能按巡检成功数报告政策覆盖率。

## 修改后的验收

每个注册类型必须在 `ComplianceSqlCatalogConsistencyTest` 中有独立的实际目录样本，断言预期原因、六态和证据引用。目录与实际注册表比对，禁止只验证常量存在。修改调度时在 `ComplianceRuleEngineTest` 覆盖重复注册、缺失实现、空返回、异常隔离和后续规则执行。纯重构用相同请求核对逐条结果、顺序、双语说明和统计。


新增采集范围或异常原因时同步修改枚举、白名单、管理端类型与采集器、`init.sql` 的 `compliance_evidence_scope` 和 `compliance_collection_issue`、预览和报告，补齐 `EvidenceProtocolTest` 的 HTTP JSON 正反例和前端请求测试。涉及证据时至少验证完整空集合、未采集、部分采集、采集失败、多来源冲突、跨构建隔离和同一 SDK 多版本并存。核对报告引用、历史脱敏、换文件清空和旧异步响应失效。

修改判定逻辑时补充对应的回归测试。涉及状态契约时，至少核对适用且达标、适用且违规、缺少输入、明确不适用、人工裁定和执行异常六类样本，并验证每条规则唯一、计数与明细一致。涉及复扫时验证“未通过 → 证据不足 → 已通过”仅最后一次计为修复。

后端从仓库根目录执行

```sh
./mvnw -pl etd-business-parent/etd-business-compliance -am test -Dtest='org.etd.compliance.**.*Test' -Dsurefire.failIfNoSpecifiedTests=false
```

修改发布逻辑还须用隔离 PostgreSQL 运行上述 Maven 命令。通过环境变量 `COMPLIANCE_TEST_JDBC_URL`、`COMPLIANCE_TEST_JDBC_USER`、`COMPLIANCE_TEST_JDBC_PASSWORD` 提供测试库连接。测试账号须有创建 schema 的权限。确认 `RuleReleasePostgresTest` 实际执行，覆盖工作表隔离、并发竞争、事务失败、排期撤销与生效、回滚以及历史结论复查。仅 H2 通过不能宣称 PostgreSQL 发布验证通过。

涉及管理端变更时，在 `etd-admin-ui` 根目录执行

```sh
node --test tests/compliance-*.test.mjs
npm run build
```
