/*==============================================================*/
/* 合规扫描发动机核心初始结构（PostgreSQL）。                      */
/* 本脚本描述当前最终结构，由部署流程显式执行，不在应用启动时执行。 */
/*==============================================================*/

begin;

/*==============================================================*/
/* table: compliance_rule_release                               */
/*==============================================================*/
create table if not exists compliance_rule_release
(
    id              bigint                      not null,
    create_time     timestamp(6) with time zone not null default current_timestamp,
    create_by       bigint,
    update_time     timestamp(6) with time zone not null default current_timestamp,
    update_by       bigint,
    data_status     smallint                    not null default 1,
    del_flag        smallint                    not null default 0,
    version         integer                     not null default 0,

    release_version varchar(32)                 not null,
    release_status  varchar(16)                 not null default 'DRAFT',
    change_summary  text,
    source_commit   varchar(64),
    published_at    timestamp(6) with time zone,
    primary key (id)
);

comment on table compliance_rule_release is '合规规则集发布版本表';
comment on column compliance_rule_release.id is '主键ID';
comment on column compliance_rule_release.create_time is '创建时间';
comment on column compliance_rule_release.create_by is '创建人';
comment on column compliance_rule_release.update_time is '修改时间';
comment on column compliance_rule_release.update_by is '修改人';
comment on column compliance_rule_release.data_status is '数据状态：1启用，0停用';
comment on column compliance_rule_release.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_rule_release.version is '乐观锁版本号';
comment on column compliance_rule_release.release_version is '规则集发布版本号，如 2026.11.1';
comment on column compliance_rule_release.release_status is '发布状态：DRAFT草稿，PUBLISHED已发布，ARCHIVED已归档';
comment on column compliance_rule_release.change_summary is '本次发布变更摘要';
comment on column compliance_rule_release.source_commit is '关联规则仓库提交SHA';
comment on column compliance_rule_release.published_at is '正式发布生效时间';

create unique index if not exists uk_compliance_rule_release_ver
    on compliance_rule_release (release_version)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_sdk_catalog                                */
/*==============================================================*/
create table if not exists compliance_sdk_catalog
(
    id                          bigint                      not null,
    create_time                 timestamp(6) with time zone not null default current_timestamp,
    create_by                   bigint,
    update_time                 timestamp(6) with time zone not null default current_timestamp,
    update_by                   bigint,
    data_status                 smallint                    not null default 1,
    del_flag                    smallint                    not null default 0,
    version                     integer                     not null default 0,

    sdk_code                    varchar(64)                 not null,
    sdk_name                    varchar(128)                not null,
    sdk_category                varchar(32)                 not null,
    fingerprints_json           jsonb                       not null,
    min_compliant_version_json  jsonb,
    app_ads_txt_domain          varchar(128),
    apple_privacy_manifest_json jsonb,
    google_data_safety_json     jsonb,
    skadnetwork_ids_json        jsonb,
    official_doc_url            varchar(512),
    data_safety_doc_url         varchar(512),
    source_repo_url             varchar(512),
    verified_at                 timestamp(6) with time zone,
    sort                        integer                     not null default 100,
    primary key (id)
);

comment on table compliance_sdk_catalog is '第三方SDK指纹与隐私广告合规映射目录表';
comment on column compliance_sdk_catalog.id is '主键ID';
comment on column compliance_sdk_catalog.create_time is '创建时间';
comment on column compliance_sdk_catalog.create_by is '创建人';
comment on column compliance_sdk_catalog.update_time is '修改时间';
comment on column compliance_sdk_catalog.update_by is '修改人';
comment on column compliance_sdk_catalog.data_status is '数据状态：1启用，0停用';
comment on column compliance_sdk_catalog.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_sdk_catalog.version is '乐观锁版本号';
comment on column compliance_sdk_catalog.sdk_code is 'SDK唯一编码，同时用于SEO路径';
comment on column compliance_sdk_catalog.sdk_name is 'SDK展示名称';
comment on column compliance_sdk_catalog.sdk_category is 'SDK分类：AD_NETWORK/ANALYTICS/THIRD_PARTY_PAYMENT/OFFICIAL_IAP/SOCIAL_LOGIN/MMP/CMP/CRASH/BACKEND';
comment on column compliance_sdk_catalog.fingerprints_json is '双入口匹配指纹JSON（iOS/Android/Flutter/RN）';
comment on column compliance_sdk_catalog.min_compliant_version_json is '各平台最低合规版本号JSON';
comment on column compliance_sdk_catalog.app_ads_txt_domain is '广告SDK对应的app-ads.txt授权域名';
comment on column compliance_sdk_catalog.apple_privacy_manifest_json is 'Apple PrivacyInfo.xcprivacy数据类型与Required Reason APIs映射JSON';
comment on column compliance_sdk_catalog.google_data_safety_json is 'Google Play Data Safety收集共享及用途映射JSON';
comment on column compliance_sdk_catalog.skadnetwork_ids_json is '广告平台官方必需SKAdNetworkIdentifier列表JSON';
comment on column compliance_sdk_catalog.official_doc_url is '官方合规或隐私文档链接';
comment on column compliance_sdk_catalog.data_safety_doc_url is '官方Google Play Data Safety披露页链接';
comment on column compliance_sdk_catalog.source_repo_url is '官方GitHub源码仓库链接';
comment on column compliance_sdk_catalog.verified_at is '最近一次对照官方文档核对时间';
comment on column compliance_sdk_catalog.sort is '排序号，越小越靠前';

create unique index if not exists uk_compliance_sdk_code
    on compliance_sdk_catalog (sdk_code)
    where del_flag = 0;

create index if not exists idx_compliance_sdk_category
    on compliance_sdk_catalog (sdk_category)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_rule_category                              */
/*==============================================================*/
create table if not exists compliance_rule_category
(
    id             bigint                      not null,
    create_time    timestamp(6) with time zone not null default current_timestamp,
    create_by      bigint,
    update_time    timestamp(6) with time zone not null default current_timestamp,
    update_by      bigint,
    data_status    smallint                    not null default 1,
    del_flag       smallint                    not null default 0,
    version        integer                     not null default 0,

    category_code  varchar(32)                 not null,
    platform_scope varchar(16)                 not null default 'both',
    name_zh        varchar(64)                 not null,
    name_en        varchar(64)                 not null,
    description_zh varchar(255),
    description_en varchar(255),
    sort           integer                     not null default 100,
    primary key (id)
);

comment on table compliance_rule_category is '合规检测场景分类治理表（驱动前后端目录分组与多语言展示）';
comment on column compliance_rule_category.id is '主键ID';
comment on column compliance_rule_category.create_time is '创建时间';
comment on column compliance_rule_category.create_by is '创建人';
comment on column compliance_rule_category.update_time is '修改时间';
comment on column compliance_rule_category.update_by is '修改人';
comment on column compliance_rule_category.data_status is '数据状态：1启用，0停用';
comment on column compliance_rule_category.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_rule_category.version is '乐观锁版本号';
comment on column compliance_rule_category.category_code is '场景分类唯一编码（对应 compliance_rule_definition.pillar）';
comment on column compliance_rule_category.platform_scope is '适用平台范围：ios/android/both';
comment on column compliance_rule_category.name_zh is '中文场景名称';
comment on column compliance_rule_category.name_en is '英文场景名称';
comment on column compliance_rule_category.description_zh is '中文场景说明';
comment on column compliance_rule_category.description_en is '英文场景说明';
comment on column compliance_rule_category.sort is '排序号，越小越靠前';

create unique index if not exists uk_compliance_rule_category_code
    on compliance_rule_category (category_code)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_rule_definition                            */
/*==============================================================*/
create table if not exists compliance_rule_definition
(
    id                  bigint                      not null,
    create_time         timestamp(6) with time zone not null default current_timestamp,
    create_by           bigint,
    update_time         timestamp(6) with time zone not null default current_timestamp,
    update_by           bigint,
    data_status         smallint                    not null default 1,
    del_flag            smallint                    not null default 0,
    version             integer                     not null default 0,

    rule_code           varchar(64)                 not null,
    seo_slug            varchar(128),
    pillar              varchar(32)                 not null,
    platform            varchar(16)                 not null,
    severity            varchar(16)                 not null,
    guideline_ref       varchar(128),
    official_doc_url    varchar(512),
    evaluator_type      varchar(64)                 not null,
    condition_json      jsonb                       not null,
    target_markets_json jsonb                       not null default '["GLOBAL"]'::jsonb,
    is_free_preview     boolean                     not null default false,
    sort                integer                     not null default 100,
    primary key (id)
);

comment on table compliance_rule_definition is '合规校验规则定义表（语言无关逻辑）';
comment on column compliance_rule_definition.id is '主键ID';
comment on column compliance_rule_definition.create_time is '创建时间';
comment on column compliance_rule_definition.create_by is '创建人';
comment on column compliance_rule_definition.update_time is '修改时间';
comment on column compliance_rule_definition.update_by is '修改人';
comment on column compliance_rule_definition.data_status is '数据状态：1启用，0停用';
comment on column compliance_rule_definition.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_rule_definition.version is '乐观锁版本号';
comment on column compliance_rule_definition.rule_code is '规则唯一编码';
comment on column compliance_rule_definition.seo_slug is 'SEO着陆页路由标识';
comment on column compliance_rule_definition.pillar is '所属支柱：STORE_READINESS/PRIVACY_LAW/PAYMENT/AD_SAFETY';
comment on column compliance_rule_definition.platform is '适用平台：ios/android/both';
comment on column compliance_rule_definition.severity is '严重级别：BLOCKER/WARNING/INFO';
comment on column compliance_rule_definition.guideline_ref is '官方政策或审核条款引用';
comment on column compliance_rule_definition.official_doc_url is '官方条款原文出处链接（经实测可访问）';
comment on column compliance_rule_definition.evaluator_type is 'Java策略评估器类型';
comment on column compliance_rule_definition.condition_json is '评估器匹配条件与阈值JSON';
comment on column compliance_rule_definition.target_markets_json is '适用发行市场数组JSON，如 ["GLOBAL"] 或 ["EEA","UK"]';
comment on column compliance_rule_definition.is_free_preview is '是否在免费报告中直接展示完整修复步骤';
comment on column compliance_rule_definition.sort is '排序号，越小越靠前';

create unique index if not exists uk_compliance_rule_code
    on compliance_rule_definition (rule_code)
    where del_flag = 0;

create unique index if not exists uk_compliance_rule_seo_slug
    on compliance_rule_definition (seo_slug)
    where del_flag = 0 and seo_slug is not null and seo_slug <> '';

create index if not exists idx_compliance_rule_pillar_platform
    on compliance_rule_definition (pillar, platform)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_rule_i18n                                  */
/*==============================================================*/
create table if not exists compliance_rule_i18n
(
    id                   bigint                      not null,
    create_time          timestamp(6) with time zone not null default current_timestamp,
    create_by            bigint,
    update_time          timestamp(6) with time zone not null default current_timestamp,
    update_by            bigint,
    data_status          smallint                    not null default 1,
    del_flag             smallint                    not null default 0,
    version              integer                     not null default 0,

    rule_id              bigint                      not null,
    locale               varchar(16)                 not null,
    title                varchar(255)                not null,
    summary              text                        not null,
    remediation_steps_md text                        not null,
    appeal_hint          text,
    primary key (id)
);

comment on table compliance_rule_i18n is '合规规则多语言文案与修复指南表';
comment on column compliance_rule_i18n.id is '主键ID';
comment on column compliance_rule_i18n.create_time is '创建时间';
comment on column compliance_rule_i18n.create_by is '创建人';
comment on column compliance_rule_i18n.update_time is '修改时间';
comment on column compliance_rule_i18n.update_by is '修改人';
comment on column compliance_rule_i18n.data_status is '数据状态：1启用，0停用';
comment on column compliance_rule_i18n.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_rule_i18n.version is '乐观锁版本号';
comment on column compliance_rule_i18n.rule_id is '关联compliance_rule_definition.id';
comment on column compliance_rule_i18n.locale is '语言标识：en/zh/ja/ko';
comment on column compliance_rule_i18n.title is '问题标题，支持{{var}}动态占位符';
comment on column compliance_rule_i18n.summary is '简明风险说明（免费报告可见）';
comment on column compliance_rule_i18n.remediation_steps_md is '详细修复步骤与代码片段Markdown（付费解锁）';
comment on column compliance_rule_i18n.appeal_hint is '商店审核申诉要点提示';

create unique index if not exists uk_compliance_rule_i18n
    on compliance_rule_i18n (rule_id, locale)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_policy_source                              */
/*==============================================================*/
create table if not exists compliance_policy_source
(
    id                bigint                      not null,
    create_time       timestamp(6) with time zone not null default current_timestamp,
    create_by         bigint,
    update_time       timestamp(6) with time zone not null default current_timestamp,
    update_by         bigint,
    data_status       smallint                    not null default 1,
    del_flag          smallint                    not null default 0,
    version           integer                     not null default 0,

    source_code       varchar(64)                 not null,
    platform          varchar(32)                 not null,
    source_type       varchar(32)                 not null,
    source_url        varchar(512)                not null,
    last_content_hash varchar(64),
    last_checked_at   timestamp(6) with time zone,
    last_changed_at   timestamp(6) with time zone,
    primary key (id)
);

comment on table compliance_policy_source is '官方政策与SDK文档变更监控源表';
comment on column compliance_policy_source.id is '主键ID';
comment on column compliance_policy_source.create_time is '创建时间';
comment on column compliance_policy_source.create_by is '创建人';
comment on column compliance_policy_source.update_time is '修改时间';
comment on column compliance_policy_source.update_by is '修改人';
comment on column compliance_policy_source.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_source.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_source.version is '乐观锁版本号';
comment on column compliance_policy_source.source_code is '监控源唯一编码';
comment on column compliance_policy_source.platform is '所属平台：APPLE/GOOGLE/ADMOB/APPLOVIN/UNITY/META/X';
comment on column compliance_policy_source.source_type is '抓取方式：OFFICIAL_HTML/GITHUB_RAW/PLAYWRIGHT_PAGE';
comment on column compliance_policy_source.source_url is '官方公开抓取地址';
comment on column compliance_policy_source.last_content_hash is '最近一次正文SHA-256哈希';
comment on column compliance_policy_source.last_checked_at is '最近一次检查时间';
comment on column compliance_policy_source.last_changed_at is '最近一次检测到变更时间';

create unique index if not exists uk_compliance_policy_source_code
    on compliance_policy_source (source_code)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_unknown_sdk_stat                           */
/*==============================================================*/
create table if not exists compliance_unknown_sdk_stat
(
    id             bigint                      not null,
    create_time    timestamp(6) with time zone not null default current_timestamp,
    create_by      bigint,
    update_time    timestamp(6) with time zone not null default current_timestamp,
    update_by      bigint,
    data_status    smallint                    not null default 1,
    del_flag       smallint                    not null default 0,
    version        integer                     not null default 0,

    platform       varchar(16)                 not null,
    raw_identifier varchar(255)                not null,
    hit_count      bigint                      not null default 1,
    last_seen_at   timestamp(6) with time zone not null default current_timestamp,
    primary key (id)
);

comment on table compliance_unknown_sdk_stat is '扫描未命中未知SDK频次统计表（用于需求驱动扩库）';
comment on column compliance_unknown_sdk_stat.id is '主键ID';
comment on column compliance_unknown_sdk_stat.create_time is '创建时间';
comment on column compliance_unknown_sdk_stat.create_by is '创建人';
comment on column compliance_unknown_sdk_stat.update_time is '修改时间';
comment on column compliance_unknown_sdk_stat.update_by is '修改人';
comment on column compliance_unknown_sdk_stat.data_status is '数据状态：1启用，0停用';
comment on column compliance_unknown_sdk_stat.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_unknown_sdk_stat.version is '乐观锁版本号';
comment on column compliance_unknown_sdk_stat.platform is '来源平台：ios/android/flutter/react_native';
comment on column compliance_unknown_sdk_stat.raw_identifier is '原始未命中SDK标识（包名/Framework/Pod名）';
comment on column compliance_unknown_sdk_stat.hit_count is '累计命中次数';
comment on column compliance_unknown_sdk_stat.last_seen_at is '最近出现时间';

create unique index if not exists uk_compliance_unknown_sdk
    on compliance_unknown_sdk_stat (platform, raw_identifier)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_scan_history                               */
/*==============================================================*/
create table if not exists compliance_scan_history
(
    id                     bigint                      not null,
    create_time            timestamp(6) with time zone not null default current_timestamp,
    create_by              bigint,
    update_time            timestamp(6) with time zone not null default current_timestamp,
    update_by              bigint,
    data_status            smallint                    not null default 1,
    del_flag               smallint                    not null default 0,
    version                integer                     not null default 0,

    platform               varchar(16)                 not null,
    app_identifier         varchar(255)                not null,
    app_version            varchar(64),
    release_version        varchar(32)                 not null,
    blocker_count          integer                     not null default 0,
    warning_count          integer                     not null default 0,
    info_count             integer                     not null default 0,
    passed_rule_count      integer                     not null default 0,
    detected_sdk_count     integer                     not null default 0,
    compliance_score       integer                     not null default 100,
    failed_rule_codes_json text,
    target_markets_json    text,
    scanned_at             timestamp(6) with time zone not null default current_timestamp,
    primary key (id)
);

comment on table compliance_scan_history is '合规预检扫描历史与复查趋势记录表';
comment on column compliance_scan_history.id is '主键ID';
comment on column compliance_scan_history.platform is '目标平台：ios/android';
comment on column compliance_scan_history.app_identifier is '应用包名或Bundle ID';
comment on column compliance_scan_history.app_version is '应用版本号';
comment on column compliance_scan_history.release_version is '扫描使用的规则集版本号';
comment on column compliance_scan_history.blocker_count is '必拒风险数量';
comment on column compliance_scan_history.warning_count is '高危警告数量';
comment on column compliance_scan_history.info_count is '提示数量';
comment on column compliance_scan_history.passed_rule_count is '已通过检查项数量';
comment on column compliance_scan_history.detected_sdk_count is '检出第三方SDK数量';
comment on column compliance_scan_history.compliance_score is '综合合规健康分（0-100）';
comment on column compliance_scan_history.failed_rule_codes_json is '本次命中规则编码数组JSON';
comment on column compliance_scan_history.target_markets_json is '本次目标发行市场数组JSON';
comment on column compliance_scan_history.scanned_at is '扫描执行时间';

create index if not exists idx_compliance_scan_history_app_time
    on compliance_scan_history (app_identifier, scanned_at desc)
    where del_flag = 0;

/*==============================================================*/
/* table: compliance_trademark_catalog                          */
/*==============================================================*/
create table if not exists compliance_trademark_catalog
(
    id             bigint                      not null,
    create_time    timestamp(6) with time zone not null default current_timestamp,
    create_by      bigint,
    update_time    timestamp(6) with time zone not null default current_timestamp,
    update_by      bigint,
    data_status    smallint                    not null default 1,
    del_flag       smallint                    not null default 0,
    version        integer                     not null default 0,

    brand_code     varchar(64)                 not null,
    brand_name     varchar(128)                not null,
    brand_category varchar(32)                 not null,
    aliases_json   jsonb                       not null default '[]'::jsonb,
    owner_entity   varchar(128),
    risk_level     varchar(16)                 not null default 'HIGH',
    match_scope    varchar(16)                 not null default 'ALL',
    source_code    varchar(64)                 not null,
    source_url     varchar(512),
    verified_at    timestamp(6) with time zone,
    sort           integer                     not null default 100,
    primary key (id)
);

comment on table compliance_trademark_catalog is '第三方品牌与商标冒充风控目录表（支持 Simple Icons / Wikidata / USPTO / EUIPO 同步）';
comment on column compliance_trademark_catalog.id is '主键ID';
comment on column compliance_trademark_catalog.create_time is '创建时间';
comment on column compliance_trademark_catalog.create_by is '创建人';
comment on column compliance_trademark_catalog.update_time is '修改时间';
comment on column compliance_trademark_catalog.update_by is '修改人';
comment on column compliance_trademark_catalog.data_status is '数据状态：1启用，0停用';
comment on column compliance_trademark_catalog.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_trademark_catalog.version is '乐观锁版本号';
comment on column compliance_trademark_catalog.brand_code is '品牌唯一编码，如 samsung_one_ui';
comment on column compliance_trademark_catalog.brand_name is '品牌标准名称，如 One UI';
comment on column compliance_trademark_catalog.brand_category is '品牌分类：OS_UI/DEVICE_OEM/SOCIAL_PLATFORM/AI_SERVICE/MEDIA_GAME/FINANCE_PAYMENT/CLOUD_DEV';
comment on column compliance_trademark_catalog.aliases_json is '同义词与常见变体数组JSON，如 ["OneUI","Samsung One UI"]';
comment on column compliance_trademark_catalog.owner_entity is '商标权利人主体名称';
comment on column compliance_trademark_catalog.risk_level is '冒充风险等级：HIGH/MEDIUM';
comment on column compliance_trademark_catalog.match_scope is '匹配范围：TITLE_ONLY（仅标题/应用名/包名）或 ALL（标题+包名+详情页）';
comment on column compliance_trademark_catalog.source_code is '数据源编码，关联 compliance_policy_source.source_code';
comment on column compliance_trademark_catalog.source_url is '原始数据源或品牌商标规范链接';
comment on column compliance_trademark_catalog.verified_at is '最近一次核验或同步时间';
comment on column compliance_trademark_catalog.sort is '排序号，越小越靠前';

create unique index if not exists uk_compliance_trademark_code
    on compliance_trademark_catalog (brand_code)
    where del_flag = 0;

create index if not exists idx_compliance_trademark_category
    on compliance_trademark_catalog (brand_category)
    where del_flag = 0;

create index if not exists idx_compliance_trademark_source
    on compliance_trademark_catalog (source_code)
    where del_flag = 0;

commit;
