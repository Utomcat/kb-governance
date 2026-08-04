# 知识库条目质量治理工具（kb-governance）

基于 **Spring Boot 4.1.0 + JDK 21 + MySQL** 的知识库质量自动检测与治理建议工具（LLM 经 RestClient 直连 OpenAI 兼容接口，已做并行 + 批量 + 缓存 + 统计缓存 + 重试集中化 + 相似度分桶性能优化，统一 LLM 降级策略，全量扫描约 30 秒）。
输入 40 条 FAQ 知识库条目（`file/task6_kb_articles.json`）与业务规则摘要（`file/task6_business_context.md`），自动检出问题条目、给出治理建议，输出 Markdown 治理报告，并将扫描记录、统计信息、治理报告与问题清单持久化到 MySQL，提供 REST API 供查询与下载。

**GitHub 仓库地址**：`git@github.com:Utomcat/kb-governance.git`（HTTPS：[https://github.com/Utomcat/kb-governance](https://github.com/Utomcat/kb-governance)）

## 一、问题分类体系

经对 40 条 FAQ 与业务规则摘要的比对分析，定义 6 类问题（每条 FAQ 可同时命中多类）：

| 类型                    | 编码           | 定义                                       | 数据中的典型例子                                                                                                                                                             | 影响                                          |
|-------------------------|----------------|--------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------|
| 内容过时/与业务规则矛盾 | `OUTDATED`     | 答案与业务规则摘要的当前规则冲突           | KB005/KB020 发货时效矛盾（48h vs 24h）；KB006 快递公司错误；KB008 货到付款（实际不支持）；KB010/KB011 纸质发票；KB012 会员政策过时；KB014 优惠券面额过时；KB016 客服时间错误 | 用户获得错误信息 → 投诉、客诉升级，影响最严重 |
| 条目间互相矛盾          | `CONFLICT`     | 多条 FAQ 对同一问题给出不同说法            | KB001 vs KB039（7 天/30 天、运费承担方完全不同）；KB005 vs KB007（到货 2-3 天 vs 3-5 天）                                                                                    | 智能客服回答不稳定，用户信任受损              |
| 内容缺失/低质量         | `INCOMPLETE`   | 答案为空或过于简略无法解决问题             | KB032（保修）、KB037（注销账号）答案为空                                                                                                                                     | 用户问题无法解决，必然转人工                  |
| 重复条目                | `DUPLICATE`    | 问题/答案语义高度相似的多条条目            | KB001 与 KB039 问题完全相同；KB010 与 KB011 高度相似                                                                                                                         | 检索命中混乱，浪费维护成本                    |
| 表述/风格问题           | `STYLE`        | 口语化、不专业、缺操作路径等               | KB031（"这个我们不管理哦"语气不专业）                                                                                                                                        | 影响品牌形象，属低优先级                      |
| 覆盖缺口                | `COVERAGE_GAP` | 业务规则有但知识库没覆盖的场景（反向检测） | "邮件客服 24 小时内回复"无对应 FAQ                                                                                                                                           | 用户问不到答案                                |

**优先级规则**：`OUTDATED`/`CONFLICT` = P0（立即处理）；`INCOMPLETE`/`DUPLICATE` = P1（本周处理）；`STYLE`/`COVERAGE_GAP` = P2（排期处理）。

## 二、检测方法

| 检测器                 | 方法                                                                                                                                                           |
|------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `OutdatedRuleDetector` | 规则引擎：把业务规则解析成事实表（发货时效、合作快递、否定项、会员门槛/折扣、优惠券面额、客服时段、无理由天数、运费承担方），与条目答案抽取的数值/实体逐项比对 |
| `ConflictDetector`     | 对每条答案抽取结构化事实声明（claims），按声明维度找说法不同的候选对，交 LLM 确认矛盾点                                                                        |
| `DuplicateDetector`    | 问题/答案文本 bigram Jaccard 相似度（阈值 0.6/0.45，可配置）筛疑似对；二元组集合预计算 + 上界剪枝 + 答案相似度按分类分桶，交 LLM 语义等价确认                                                                      |
| `IncompleteDetector`   | 纯规则：答案为空、长度 <10 字、或仅含兜底话术                                                                                                                  |
| `CoverageDetector`     | 反向检测：业务规则逐条与全部 FAQ 匹配（关键词 + LLM 语义判断），零覆盖项生成"建议新增"条目                                                                     |
| `StyleDetector`        | LLM 判断语气专业性；mock 模式用口语化词表启发式兜底                                                                                                            |

检测器通过 Spring 的 `List<IssueDetector>` 自动注入，由 `GovernanceScanService` 统一编排并合并结果（启动自动执行，也可经 `POST /api/scans/run` 按需触发）。

## 三、治理报告摘要

每次扫描自动生成 `governance_report.md`（同时写入 `output/{mode}/` 与 MySQL `report_record` 表，可经 REST API 下载），报告结构：

- **统计概览**：条目总数、问题条目数、问题总数、6 类问题分布、P0/P1/P2 优先级分布
- **问题清单**：按优先级（P0 → P1 → P2）分组列出每条问题的类型、描述与证据
- **治理建议**：逐条给出处理动作（修改/合并/补全/新增）、依据与建议参考答案
- **新增条目建议**：覆盖缺口对应的建议问题标题与答案要点

两种模式的实测检出摘要（40 条数据）：

**mock 模式**（确定性启发式，可复现）：共 28 个问题、17 条问题条目，问题率 42.5%

| 类型         | 数量 | 命中条目                                                          |
|--------------|------|-------------------------------------------------------------------|
| OUTDATED     | 13   | KB002/KB005/KB006/KB008/KB010/KB011/KB012/KB014/KB015/KB016/KB039 |
| CONFLICT     | 8    | KB001↔KB039、KB001↔KB002、KB005↔KB020、KB005↔KB007                |
| DUPLICATE    | 2    | KB001/KB039、KB010/KB011                                          |
| INCOMPLETE   | 2    | KB032、KB037                                                      |
| STYLE        | 1    | KB031                                                             |
| COVERAGE_GAP | 2    | 建议新增：当前优惠券活动、邮件客服时效                            |

**openai 模式**（qwen-max 真实语义判定，更严格）：共 36 个问题、14 条问题条目，检测耗时约 29 秒

| 类型         | 数量 | 说明                                                   |
|--------------|------|--------------------------------------------------------|
| OUTDATED     | 13   | 规则引擎确定性比对，与 mock 一致                       |
| INCOMPLETE   | 2    | 纯规则判定，与 mock 一致                               |
| COVERAGE_GAP | 19   | 真实模型对"规则是否被条目覆盖"的判定比关键词匹配更严格 |
| CONFLICT     | 2    | LLM 语义确认后仅保留真实矛盾对                         |
| DUPLICATE    | 0    | LLM 语义等价确认未通过（相似度候选均非真正重复）       |
| STYLE        | 0    | LLM 判定现有答案表述均可接受                           |

## 四、AI 工具使用情况

- **LLM 在流程中的角色**：语义判断兜底（重复确认、矛盾点归纳、覆盖判断、风格评判）。规则引擎能确定性判定的（过时比对、空答案）不经过 LLM，保证核心结论可复现；LLM 只处理规则无法确定的语义层判断。
- **mock 模式的价值**：以确定性启发式模拟 LLM 返回，使整套流程离线可跑、单测无需网络与 Key；切换 openai 模式后接口协议不变，检测器代码零改动。
- **prompt 设计**：统一 JSON 任务协议（`task` 字段区分任务类型，含 `*_batch` 批量变体），要求模型返回结构化 JSON，由 Jackson 解析，避免自由文本解析的脆弱性。
- **接入方式与兼容处理**：因目标 MaaS 端点返回非标准响应（顶层 `text` 字段而非 `choices`），客户端采用 RestClient 直连 `/chat/completions`，同时兼容标准 OpenAI 格式与该简化格式，并内置统一重试（`RetrySupport`，次数/退避可配）与 HTTP 超时保护。
- **性能优化**：LLM 调用经虚拟线程并行（并发度可配）+ 风格/覆盖检测批量合并（40 条条目由约 100 次调用降至约 16 次）+ Caffeine 响应缓存（重复扫描秒级命中）+ 重复检测二元组预计算、上界剪枝与分类分桶（降低两两比对规模）+ 报告统计一次遍历计算并缓存（`ScanStatistics`，报告生成/持久化/日志复用同一份），全量扫描耗时从 12.5 分钟降至约 29 秒。
- **统一降级策略**：LLM 调用异常、返回错误响应或解析失败时，各检测器经 `DegradationSupport` 统一识别并 fail-closed 兜底（不产生新问题、覆盖检测按已覆盖处理），消除散落不一致的 try-catch，避免 LLM 故障时误报覆盖缺口。
- **模型与参数**：默认 `qwen-max`，支持 `MODEL_NAME` / `OPENAI_BASE_URL` / `DASHSCOPE_OPENAI_API_KEY` 环境变量覆盖；本项目的设计、开发与调试全程借助 AI 编程助手完成。

## 五、LLM 双模式设计

- 接口 `LlmClient.ask(taskJson)`：各检测器以 JSON 任务协议（`duplicate_check`/`conflict_check`/`coverage_check_batch`/`style_check_batch` 等）调用，约定返回 JSON。
- **mock 模式**：`MockLlmClient` 内置确定性启发式规则，无网络环境可完整跑通、结果可复现，用于演示与单元测试。
- **openai 模式（默认）**：`SpringAiLlmClient` 基于 `RestClient` 直连 OpenAI 兼容 `/chat/completions` 接口（连接参数见 `kb.llm.base-url/api-key/model`），兼容标准 `choices` 与部分 MaaS 网关的非标准 `text` 响应格式；重试策略由 `RetrySupport` 统一管理（`kb.llm.retry-times` / `retry-delay-ms` 可配）+ HTTP 超时保护（`spring.http.client.*`）。LLM 调用经虚拟线程并行（`kb.llm.concurrency`），风格/覆盖检测按批次合并请求，`CachingLlmClient`（Caffeine）按请求哈希缓存响应。
- 切换方式：`application.yml` 中 `kb.llm.mode`（`mock` / `openai`），或启动参数 `--kb.llm.mode=mock`，通过 `@ConditionalOnProperty` 注入对应 `LlmClient` 实现。

## 六、治理建议逻辑（RecommendationEngine）

| 问题类型     | 默认动作  | 细化逻辑                                               |
|--------------|-----------|--------------------------------------------------------|
| OUTDATED     | 修改      | 参考答案直接由业务规则原文拼装生成，确保与当前规则一致 |
| CONFLICT     | 修改      | 以更新时间较新的条目为基准统一说法                     |
| DUPLICATE    | 合并      | 保留答案更完整的一条，删除/重定向另一条                |
| INCOMPLETE   | 补全/修改 | 空答案标记"需业务方补充信息"；过短答案要求补充操作步骤 |
| STYLE        | 修改      | 给出书面语改写示例                                     |
| COVERAGE_GAP | 新增      | 给出建议的问题标题与答案要点（规则原文）               |

## 七、数据持久化（MySQL）

每次扫描完成后，`GovernanceRunner` 通过 `ScanPersistenceService`（`@Transactional`）把结果写入 MySQL，`spring.jpa.hibernate.ddl-auto=update` 自动建表：

| 表              | 内容                                                                                                             |
|-----------------|------------------------------------------------------------------------------------------------------------------|
| `scan_record`   | 扫描信息 + 统计：扫描时间、LLM 模式、耗时、条目总数、问题条目数、问题总数、6 类问题计数、P0/P1/P2 计数           |
| `issue_record`  | 问题明细：关联 scan_id/article_id，含类型、优先级、问题描述、证据、治理建议、建议答案（索引 scan_id/article_id） |
| `report_record` | 治理报告 Markdown 全文与问题清单 JSON 全文（longtext），供 API 下载                                              |

数据库连接默认 `192.168.31.83:13309/kb_governance`（库不存在时自动创建），可用环境变量 `MYSQL_URL` / `MYSQL_USER` / `MYSQL_PASSWORD` 覆盖。写库失败不影响文件产出（try-catch 兜底，仅记录错误日志）。

## 八、REST API（查询与下载）

基础路径 `/api/scans`：

| 方法 | 路径                             | 说明                                                         |
|------|----------------------------------|--------------------------------------------------------------|
| GET  | `/api/scans`                     | 扫描记录列表（含全部统计字段）                               |
| GET  | `/api/scans/{scanId}`            | 指定扫描记录详情                                             |
| GET  | `/api/scans/{scanId}/issue-list` | 该次扫描的问题清单（JSON 在线查看）                          |
| GET  | `/api/scans/{scanId}/report`     | 下载该次扫描的治理报告（`governance_report.md`，attachment） |
| GET  | `/api/scans/{scanId}/issues`     | 下载该次扫描的问题清单（`issues.json`，attachment）          |
| GET  | `/api/scans/latest/report`       | 下载最新一次扫描的治理报告                                   |
| GET  | `/api/scans/latest/issues`       | 下载最新一次扫描的问题清单                                   |
| POST | `/api/scans/run`                 | 按需触发一次全量扫描（同步执行、写库，返回 `{success, scanId}`） |

下载接口通过 `Content-Disposition: attachment` 返回（UTF-8 文件名编码）。

## 九、运行方式

环境要求：JDK 21+、Maven 3.6.3+、可访问的 MySQL（默认 `192.168.31.83:13309`，用户 `user`）。

```bash
cd kb-governance

# 默认 openai 模式（RestClient 直连真实模型，连接参数见 application.yml 的 kb.llm.*）
mvn spring-boot:run

# 离线 mock 模式（无需网络与 API Key）
mvn spring-boot:run -Dspring-boot.run.arguments="--kb.llm.mode=mock"

# 运行单元测试（58 个，纯离线）
mvn test

# 验证 API
curl http://localhost:8080/api/scans
curl -OJ http://localhost:8080/api/scans/latest/report
curl -OJ http://localhost:8080/api/scans/latest/issues
```

运行产出（双通道）：

- 文件：`output/{mode}/issues.json`（结构化问题清单）+ `output/{mode}/governance_report.md`（治理报告），其中 `{mode}` 为当前 LLM 模式（`mock` / `openai`），两种模式的产出互不覆盖
- MySQL：`scan_record` / `issue_record` / `report_record` 三张表，可通过 REST API 查询与下载

## 十、配置项（application.yml）

```yaml
spring:
  datasource:                        # MySQL，可用 MYSQL_URL/MYSQL_USER/MYSQL_PASSWORD 环境变量覆盖
    url: ${MYSQL_URL:jdbc:mysql://192.168.31.83:13309/kb_governance?...}
    username: ${MYSQL_USER:user}
    password: ${MYSQL_PASSWORD:123456}
  jpa:
    hibernate.ddl-auto: update       # 自动建表
  http:
    client:
      connect-timeout: 5s            # LLM 请求连接超时
      read-timeout: 120s             # LLM 请求读取超时

kb:
  articles-file: file/task6_kb_articles.json    # 知识库 JSON（项目内 file/ 目录）
  context-file: file/task6_business_context.md  # 业务规则摘要
  output-dir: output                            # 产出写入 output/{llm.mode}/（mock 与 openai 隔离）
  llm:
    mode: openai                      # mock / openai
    base-url: ${OPENAI_BASE_URL:...}  # OpenAI 兼容接口地址
    api-key: ${DASHSCOPE_OPENAI_API_KEY:}   # API Key（环境变量优先）
    model: ${MODEL_NAME:qwen-max}     # 模型名（必须是接口实际可用的模型，可用 GET /v1/models 查询）
    concurrency: 6                    # LLM 调用最大并发数
    cache-enabled: true               # Caffeine 响应缓存开关
    cache-max-size: 1000              # 缓存最大条数
    style-batch-size: 10              # 风格检测每批合并条目数
    coverage-batch-size: 5            # 覆盖检测每批合并规则数
    retry-times: 3                    # LLM 调用失败最大重试次数
    retry-delay-ms: 1000              # 重试基础退避时长（ms，按次数线性递增）
  similarity:
    question-threshold: 0.6           # 问题相似度阈值
    answer-threshold: 0.45            # 答案相似度阈值
```

## 十一、项目结构

```
kb-governance/
├── file/                                 # 输入数据：task6_kb_articles.json + task6_business_context.md
├── src/main/java/com/xd/kbgovernance/
│   ├── KbGovernanceApplication.java      # Spring Boot 入口
│   ├── model/                            # KbArticle/Issue/IssueType/Priority/Recommendation/BusinessRule
│   ├── parser/                           # KbArticleLoader / BusinessContextParser
│   ├── detector/                         # 6 个检测器 + IssueDetector 接口
│   ├── llm/                              # LlmClient / MockLlmClient / SpringAiLlmClient（RestClient 直连）/ CachingLlmClient（Caffeine 缓存）
│   ├── governance/                       # RecommendationEngine 治理建议引擎
│   ├── report/                           # MarkdownReportGenerator 报告生成
│   ├── runner/                           # GovernanceRunner 全流程编排（含 MySQL 持久化）
│   ├── persistence/                      # ScanRecord/IssueRecord/ReportRecord 实体 + Repository + ScanPersistenceService
│   ├── web/                              # GovernanceApiController（查询与下载 API）
│   ├── config/                           # KbProperties / LlmConfig
│   └── util/                             # TextSimilarity / FactExtractor / RetrySupport / DegradationSupport
├── src/test/java/...                     # 58 个单元测试（检测器 + 工具类 + 报告模型 + 建议引擎）
└── output/                               # 按模式分子目录：mock/ 与 openai/ 各自包含 issues.json + governance_report.md
```
