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
    executor_version varchar(32)                not null,
    snapshot_json   text                        not null,
    snapshot_hash   varchar(64)                 not null,
    verification_ref varchar(500),
    scheduled_at    timestamp(6) with time zone,
    constraint ck_rule_release_state check (release_status in ('DRAFT', 'VERIFIED', 'SCHEDULED', 'PUBLISHED', 'RETIRED')),
    constraint ck_rule_release_schedule check ((release_status = 'SCHEDULED') = (scheduled_at is not null)),
    constraint ck_rule_release_review check (release_status = 'DRAFT' or length(trim(verification_ref)) > 0 and verification_ref is not null),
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
comment on column compliance_rule_release.release_status is '发布状态：DRAFT草稿，VERIFIED已核实，SCHEDULED已排期，PUBLISHED当前生效，RETIRED已终止';
comment on column compliance_rule_release.change_summary is '本次发布变更摘要';
comment on column compliance_rule_release.executor_version is '与本次规则绑定的执行器版本';
comment on column compliance_rule_release.snapshot_json is '冻结的完整规则、文案、分类、SDK、商标、政策和证据契约版本';
comment on column compliance_rule_release.snapshot_hash is '冻结内容 UTF-8 字节的 SHA-256 摘要';
comment on column compliance_rule_release.verification_ref is '人工核实和回归测试记录引用';
comment on column compliance_rule_release.scheduled_at is '待自动生效的绝对时间';
comment on column compliance_rule_release.published_at is '最近一次生效时间';

create unique index if not exists uk_compliance_rule_release_ver
    on compliance_rule_release (release_version);
create unique index if not exists uk_rule_release_singleton
    on compliance_rule_release (release_status) where release_status in ('PUBLISHED','SCHEDULED');

create table if not exists compliance_rule_release_event (
    id bigint generated always as identity primary key,
    release_version varchar(32) not null,
    previous_status varchar(16),
    release_status varchar(16) not null,
    operator_id bigint,
    change_summary text,
    occurred_at timestamp(6) with time zone not null default current_timestamp
);
comment on table compliance_rule_release_event is '发布生命周期审计，含系统排期生效和历史版本回滚';
comment on column compliance_rule_release_event.id is '事件顺序号';
comment on column compliance_rule_release_event.release_version is '发布版本号';
comment on column compliance_rule_release_event.previous_status is '操作前状态，首次创建为空';
comment on column compliance_rule_release_event.release_status is '操作后状态';
comment on column compliance_rule_release_event.change_summary is '创建时的变更说明或核实记录';
comment on column compliance_rule_release_event.operator_id is '操作人，系统排期执行为空';
comment on column compliance_rule_release_event.occurred_at is '变更发生时间';

-- Apple 名单基准独立于可匹配模块，发布时封存当次版本。
create table if not exists compliance_sdk_apple_list (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    edition varchar(32) not null,
    expected_count integer not null check (expected_count > 0),
    source_url text not null,
    verified_at timestamp(6) with time zone not null
);
comment on table compliance_sdk_apple_list is 'Apple 官方 SDK 清单核对批次';
comment on column compliance_sdk_apple_list.id is '主键';
comment on column compliance_sdk_apple_list.create_time is '创建时间';
comment on column compliance_sdk_apple_list.create_by is '创建人';
comment on column compliance_sdk_apple_list.update_time is '更新时间';
comment on column compliance_sdk_apple_list.update_by is '更新人';
comment on column compliance_sdk_apple_list.data_status is '1启用，0停用';
comment on column compliance_sdk_apple_list.del_flag is '0有效，1删除';
comment on column compliance_sdk_apple_list.version is '乐观锁版本';
comment on column compliance_sdk_apple_list.edition is '核对批次，非 Apple 版本号';
comment on column compliance_sdk_apple_list.expected_count is '官方条目数，不能从已命中模块反推';
comment on column compliance_sdk_apple_list.source_url is 'Apple 官方原文';
comment on column compliance_sdk_apple_list.verified_at is '原文核对时间';
create unique index if not exists uk_sdk_apple_list on compliance_sdk_apple_list (edition) where del_flag = 0;
create unique index if not exists uk_sdk_apple_active on compliance_sdk_apple_list (data_status) where data_status = 1 and del_flag = 0;

create table if not exists compliance_sdk_apple_entry (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    edition varchar(32) not null,
    official_name varchar(128) not null,
    identifier varchar(128) not null,
    sdk_code varchar(128) not null
);
comment on table compliance_sdk_apple_entry is '独立核对的 Apple 指定 SDK 身份样本';
comment on column compliance_sdk_apple_entry.id is '主键';
comment on column compliance_sdk_apple_entry.create_time is '创建时间';
comment on column compliance_sdk_apple_entry.create_by is '创建人';
comment on column compliance_sdk_apple_entry.update_time is '更新时间';
comment on column compliance_sdk_apple_entry.update_by is '更新人';
comment on column compliance_sdk_apple_entry.data_status is '1启用，0停用';
comment on column compliance_sdk_apple_entry.del_flag is '0有效，1删除';
comment on column compliance_sdk_apple_entry.version is '乐观锁版本';
comment on column compliance_sdk_apple_entry.edition is '所属核对批次';
comment on column compliance_sdk_apple_entry.official_name is '官方名称，组合名称按一项计数';
comment on column compliance_sdk_apple_entry.identifier is '规范识别样本';
comment on column compliance_sdk_apple_entry.sdk_code is '预期命中的模块编码';
create unique index if not exists uk_sdk_apple_entry on compliance_sdk_apple_entry (edition, official_name) where del_flag = 0;

-- SDK 产品与厂商品牌
create table if not exists compliance_sdk_catalog (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    product_code varchar(128) not null,
    product_name varchar(128) not null,
    vendor varchar(128) not null,
    website text not null
);
comment on table compliance_sdk_catalog is 'SDK 产品与厂商品牌';
comment on column compliance_sdk_catalog.id is '主键';
comment on column compliance_sdk_catalog.create_time is '创建时间';
comment on column compliance_sdk_catalog.create_by is '创建人';
comment on column compliance_sdk_catalog.update_time is '更新时间';
comment on column compliance_sdk_catalog.update_by is '更新人';
comment on column compliance_sdk_catalog.data_status is '1启用，0停用';
comment on column compliance_sdk_catalog.del_flag is '0有效，1删除';
comment on column compliance_sdk_catalog.version is '乐观锁版本';
comment on column compliance_sdk_catalog.product_code is '产品编码';
comment on column compliance_sdk_catalog.product_name is '产品名称';
comment on column compliance_sdk_catalog.vendor is '厂商品牌';
comment on column compliance_sdk_catalog.website is '厂商资料入口';
create unique index if not exists uk_sdk_catalog on compliance_sdk_catalog (product_code) where del_flag = 0;

-- SDK 功能模块
create table if not exists compliance_sdk_module (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    product_code varchar(128) not null,
    sdk_code varchar(128) not null,
    sdk_name varchar(128) not null,
    sdk_category varchar(128) not null,
    sort integer not null
);
comment on table compliance_sdk_module is 'SDK 功能模块';
comment on column compliance_sdk_module.id is '主键';
comment on column compliance_sdk_module.create_time is '创建时间';
comment on column compliance_sdk_module.create_by is '创建人';
comment on column compliance_sdk_module.update_time is '更新时间';
comment on column compliance_sdk_module.update_by is '更新人';
comment on column compliance_sdk_module.data_status is '1启用，0停用';
comment on column compliance_sdk_module.del_flag is '0有效，1删除';
comment on column compliance_sdk_module.version is '乐观锁版本';
comment on column compliance_sdk_module.product_code is '所属产品';
comment on column compliance_sdk_module.sdk_code is '稳定模块编码，供规则引用';
comment on column compliance_sdk_module.sdk_name is '模块名称';
comment on column compliance_sdk_module.sdk_category is '模块分类';
comment on column compliance_sdk_module.sort is '显示顺序';
create unique index if not exists uk_sdk_module on compliance_sdk_module (sdk_code) where del_flag = 0;

-- SDK 资料来源
create table if not exists compliance_sdk_source (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    source_code varchar(128) not null,
    url text not null,
    applicable_version varchar(128),
    verified_at timestamp(6) with time zone not null
);
comment on table compliance_sdk_source is 'SDK 资料来源';
comment on column compliance_sdk_source.id is '主键';
comment on column compliance_sdk_source.create_time is '创建时间';
comment on column compliance_sdk_source.create_by is '创建人';
comment on column compliance_sdk_source.update_time is '更新时间';
comment on column compliance_sdk_source.update_by is '更新人';
comment on column compliance_sdk_source.data_status is '1启用，0停用';
comment on column compliance_sdk_source.del_flag is '0有效，1删除';
comment on column compliance_sdk_source.version is '乐观锁版本';
comment on column compliance_sdk_source.sdk_code is '模块编码';
comment on column compliance_sdk_source.source_code is '模块内来源编码';
comment on column compliance_sdk_source.url is '原文地址';
comment on column compliance_sdk_source.applicable_version is '适用版本，空表示资料未限定';
comment on column compliance_sdk_source.verified_at is '原资料核对时间';
create unique index if not exists uk_sdk_source on compliance_sdk_source (sdk_code, source_code) where del_flag = 0;

-- SDK 平台指纹
create table if not exists compliance_sdk_fingerprint (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    platform varchar(128) not null,
    ecosystem varchar(128) not null,
    match_mode varchar(128) not null,
    identifier text not null,
    source_code varchar(128) not null
);
comment on table compliance_sdk_fingerprint is 'SDK 平台指纹';
comment on column compliance_sdk_fingerprint.id is '主键';
comment on column compliance_sdk_fingerprint.create_time is '创建时间';
comment on column compliance_sdk_fingerprint.create_by is '创建人';
comment on column compliance_sdk_fingerprint.update_time is '更新时间';
comment on column compliance_sdk_fingerprint.update_by is '更新人';
comment on column compliance_sdk_fingerprint.data_status is '1启用，0停用';
comment on column compliance_sdk_fingerprint.del_flag is '0有效，1删除';
comment on column compliance_sdk_fingerprint.version is '乐观锁版本';
comment on column compliance_sdk_fingerprint.sdk_code is '模块编码';
comment on column compliance_sdk_fingerprint.platform is 'ios、android 或 both';
comment on column compliance_sdk_fingerprint.ecosystem is '采集渠道';
comment on column compliance_sdk_fingerprint.match_mode is 'EXACT 精确，NAMESPACE 命名空间边界';
comment on column compliance_sdk_fingerprint.identifier is '依赖或包标识';
comment on column compliance_sdk_fingerprint.source_code is '模块内来源编码';
create unique index if not exists uk_sdk_fingerprint on compliance_sdk_fingerprint (sdk_code, platform, ecosystem, match_mode, identifier) where del_flag = 0;

-- SDK 版本依据
create table if not exists compliance_sdk_version_rule (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    platform varchar(128) not null,
    rule_kind varchar(128) not null,
    version_value varchar(128) not null,
    scope text not null,
    effective_from date,
    effective_until date,
    source_code varchar(128) not null
);
comment on table compliance_sdk_version_rule is 'SDK 版本依据';
comment on column compliance_sdk_version_rule.id is '主键';
comment on column compliance_sdk_version_rule.create_time is '创建时间';
comment on column compliance_sdk_version_rule.create_by is '创建人';
comment on column compliance_sdk_version_rule.update_time is '更新时间';
comment on column compliance_sdk_version_rule.update_by is '更新人';
comment on column compliance_sdk_version_rule.data_status is '1启用，0停用';
comment on column compliance_sdk_version_rule.del_flag is '0有效，1删除';
comment on column compliance_sdk_version_rule.version is '乐观锁版本';
comment on column compliance_sdk_version_rule.sdk_code is '模块编码';
comment on column compliance_sdk_version_rule.platform is '适用平台';
comment on column compliance_sdk_version_rule.rule_kind is 'BASELINE 目录参考、STORE_MINIMUM 商店强制、VENDOR_END 停止支持、RECOMMENDED 推荐、CURRENT 当前、CERTIFIED 认证';
comment on column compliance_sdk_version_rule.version_value is '具体版本';
comment on column compliance_sdk_version_rule.scope is '适用场景';
comment on column compliance_sdk_version_rule.effective_from is '生效日（含）';
comment on column compliance_sdk_version_rule.effective_until is '失效日（不含）';
comment on column compliance_sdk_version_rule.source_code is '模块内来源编码';
create unique index if not exists uk_sdk_version_rule on compliance_sdk_version_rule (sdk_code, platform, rule_kind, version_value, scope) where del_flag = 0;

-- SDK 模块依赖
create table if not exists compliance_sdk_dependency (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    platform varchar(128) not null,
    target_code varchar(128) not null,
    relation varchar(128) not null,
    condition_text text not null,
    source_code varchar(128) not null
);
comment on table compliance_sdk_dependency is 'SDK 模块依赖';
comment on column compliance_sdk_dependency.id is '主键';
comment on column compliance_sdk_dependency.create_time is '创建时间';
comment on column compliance_sdk_dependency.create_by is '创建人';
comment on column compliance_sdk_dependency.update_time is '更新时间';
comment on column compliance_sdk_dependency.update_by is '更新人';
comment on column compliance_sdk_dependency.data_status is '1启用，0停用';
comment on column compliance_sdk_dependency.del_flag is '0有效，1删除';
comment on column compliance_sdk_dependency.version is '乐观锁版本';
comment on column compliance_sdk_dependency.sdk_code is '模块编码';
comment on column compliance_sdk_dependency.platform is '适用平台';
comment on column compliance_sdk_dependency.target_code is '被依赖模块编码';
comment on column compliance_sdk_dependency.relation is 'DIRECT 直接或 TRANSITIVE 间接';
comment on column compliance_sdk_dependency.condition_text is '版本或引入条件';
comment on column compliance_sdk_dependency.source_code is '模块内来源编码';
create unique index if not exists uk_sdk_dependency on compliance_sdk_dependency (sdk_code, target_code, platform, relation, condition_text) where del_flag = 0;

-- SDK 数据行为线索
create table if not exists compliance_sdk_data_practice (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    platform varchar(128) not null,
    data_type varchar(128) not null,
    purposes jsonb not null,
    collected boolean not null,
    shared boolean,
    tracking boolean,
    linked boolean,
    activation varchar(128) not null,
    condition_text text not null,
    source_code varchar(128) not null
);
comment on table compliance_sdk_data_practice is 'SDK 数据行为线索';
comment on column compliance_sdk_data_practice.id is '主键';
comment on column compliance_sdk_data_practice.create_time is '创建时间';
comment on column compliance_sdk_data_practice.create_by is '创建人';
comment on column compliance_sdk_data_practice.update_time is '更新时间';
comment on column compliance_sdk_data_practice.update_by is '更新人';
comment on column compliance_sdk_data_practice.data_status is '1启用，0停用';
comment on column compliance_sdk_data_practice.del_flag is '0有效，1删除';
comment on column compliance_sdk_data_practice.version is '乐观锁版本';
comment on column compliance_sdk_data_practice.sdk_code is '模块编码';
comment on column compliance_sdk_data_practice.platform is '适用平台';
comment on column compliance_sdk_data_practice.data_type is '数据类型';
comment on column compliance_sdk_data_practice.purposes is '用途列表';
comment on column compliance_sdk_data_practice.collected is '是否可能收集';
comment on column compliance_sdk_data_practice.shared is '是否可能共享，空为未知';
comment on column compliance_sdk_data_practice.tracking is '是否用于跟踪，空为未知';
comment on column compliance_sdk_data_practice.linked is '是否关联用户，空为未知';
comment on column compliance_sdk_data_practice.activation is 'DEFAULT 默认、OPTIONAL 可选、UNCONFIRMED 待核实';
comment on column compliance_sdk_data_practice.condition_text is '触发条件与确认范围';
comment on column compliance_sdk_data_practice.source_code is '模块内来源编码';
create unique index if not exists uk_sdk_data_practice on compliance_sdk_data_practice (sdk_code, platform, data_type, activation, condition_text) where del_flag = 0;

-- SDK 政策与申报提示
create table if not exists compliance_sdk_policy (
    id bigint primary key,
    create_time timestamp(6) with time zone not null default current_timestamp,
    create_by bigint,
    update_time timestamp(6) with time zone not null default current_timestamp,
    update_by bigint,
    data_status smallint not null default 1,
    del_flag smallint not null default 0,
    version integer not null default 0,
    sdk_code varchar(128) not null,
    platform varchar(128) not null,
    policy_kind varchar(128) not null,
    policy_value text not null,
    reason_codes jsonb not null,
    condition_text text not null,
    source_code varchar(128) not null
);
comment on table compliance_sdk_policy is 'SDK 政策与申报提示';
comment on column compliance_sdk_policy.id is '主键';
comment on column compliance_sdk_policy.create_time is '创建时间';
comment on column compliance_sdk_policy.create_by is '创建人';
comment on column compliance_sdk_policy.update_time is '更新时间';
comment on column compliance_sdk_policy.update_by is '更新人';
comment on column compliance_sdk_policy.data_status is '1启用，0停用';
comment on column compliance_sdk_policy.del_flag is '0有效，1删除';
comment on column compliance_sdk_policy.version is '乐观锁版本';
comment on column compliance_sdk_policy.sdk_code is '模块编码';
comment on column compliance_sdk_policy.platform is '适用平台';
comment on column compliance_sdk_policy.policy_kind is '申报类型或政策主题';
comment on column compliance_sdk_policy.policy_value is '域名、标识、API 分类或要求';
comment on column compliance_sdk_policy.reason_codes is '允许原因代码';
comment on column compliance_sdk_policy.condition_text is '适用条件';
comment on column compliance_sdk_policy.source_code is '模块内来源编码';
create unique index if not exists uk_sdk_policy on compliance_sdk_policy (sdk_code, platform, policy_kind, policy_value) where del_flag = 0;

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
    source_name       varchar(180)                not null,
    official          boolean                     not null,
    monitor_enabled   boolean                     not null,
    platform          varchar(32)                 not null,
    source_type       varchar(32)                 not null,
    source_url        varchar(512)                not null,
    monitor_title     varchar(128),
    last_http_status  integer,
    last_error        text,
    last_resolved_url text,
    last_content_hash varchar(64),
    last_checked_at   timestamp(6) with time zone,
    last_changed_at   timestamp(6) with time zone,
    constraint ck_policy_monitor_title check (not (official and monitor_enabled)
        or (monitor_title is not null and length(trim(monitor_title)) > 0)),
    constraint ck_policy_official_source check (not official or
        (source_type in ('OFFICIAL_HTML', 'PLAYWRIGHT_PAGE') and platform not in ('COMMUNITY', 'TRADEMARK'))),
    primary key (id)
);

comment on table compliance_policy_source is '官方政策文件与辅助巡检源表';
comment on column compliance_policy_source.id is '主键ID';
comment on column compliance_policy_source.create_time is '创建时间';
comment on column compliance_policy_source.create_by is '创建人';
comment on column compliance_policy_source.update_time is '修改时间';
comment on column compliance_policy_source.update_by is '修改人';
comment on column compliance_policy_source.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_source.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_source.version is '乐观锁版本号';
comment on column compliance_policy_source.source_code is '来源唯一编码';
comment on column compliance_policy_source.source_name is '政策文件或信息源名称';
comment on column compliance_policy_source.official is '官方一手来源标识，社区和辅助数据不得作为正式条款依据';
comment on column compliance_policy_source.monitor_enabled is '是否参与定时及手动巡检，登记来源不自动发起网络访问';
comment on column compliance_policy_source.platform is '发布机构或来源渠道编码';
comment on column compliance_policy_source.source_type is '来源类型：官方网页、动态页面、订阅、代码仓库或数据接口';
comment on column compliance_policy_source.source_url is '公开文档或巡检地址';
comment on column compliance_policy_source.monitor_title is '已授权官方文件的预期标题片段，仅供巡检身份核验';
comment on column compliance_policy_source.last_http_status is '最近一次巡检 HTTP 状态，未取得响应为 0';
comment on column compliance_policy_source.last_error is '最近一次巡检异常，成功后清除';
comment on column compliance_policy_source.last_resolved_url is '最近一次巡检实际访问地址';
comment on column compliance_policy_source.last_content_hash is '最近一次正文SHA-256哈希';
comment on column compliance_policy_source.last_checked_at is '最近一次检查时间';
comment on column compliance_policy_source.last_changed_at is '最近一次检测到变更时间';

create unique index if not exists uk_compliance_policy_source_code
    on compliance_policy_source (source_code)
    where del_flag = 0;

create table if not exists compliance_policy_clause
(
    id                bigint                      not null,
    create_time       timestamp(6) with time zone not null default current_timestamp,
    create_by         bigint,
    update_time       timestamp(6) with time zone not null default current_timestamp,
    update_by         bigint,
    data_status       smallint                    not null default 1,
    del_flag          smallint                    not null default 0,
    version           integer                     not null default 0,

    clause_code          varchar(80)                 not null,
    source_code          varchar(64)                 not null,
    locator              varchar(200)                not null,
    title                varchar(180)                not null,
    verified_at          timestamp(6) with time zone not null,
    primary key (id)
);

comment on table compliance_policy_clause is '官方文件条款';
comment on column compliance_policy_clause.id is '主键ID';
comment on column compliance_policy_clause.create_time is '创建时间';
comment on column compliance_policy_clause.create_by is '创建人';
comment on column compliance_policy_clause.update_time is '修改时间';
comment on column compliance_policy_clause.update_by is '修改人';
comment on column compliance_policy_clause.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_clause.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_clause.version is '乐观锁版本号';
comment on column compliance_policy_clause.clause_code is '条款唯一编码';
comment on column compliance_policy_clause.source_code is '原文来源编码';
comment on column compliance_policy_clause.locator is '原文条款编号或小节位置';
comment on column compliance_policy_clause.title is '条款中文主题';
comment on column compliance_policy_clause.verified_at is '对照官方原文的时间，独立于巡检时间和人工审批';

create unique index if not exists uk_compliance_policy_clause
    on compliance_policy_clause (clause_code)
    where del_flag = 0;

create table if not exists compliance_policy_requirement
(
    id                bigint                      not null,
    create_time       timestamp(6) with time zone not null default current_timestamp,
    create_by         bigint,
    update_time       timestamp(6) with time zone not null default current_timestamp,
    update_by         bigint,
    data_status       smallint                    not null default 1,
    del_flag          smallint                    not null default 0,
    version           integer                     not null default 0,

    requirement_code     varchar(96)                 not null,
    clause_code          varchar(80)                 not null,
    platform             varchar(16)                 not null,
    market_code          varchar(32)                 not null,
    app_type             varchar(150)                not null,
    applies_when         varchar(500)                not null,
    obligation           varchar(700)                not null,
    exemptions           varchar(500)                not null,
    effective_on         date,
    ends_on              date,
    extension_until      date,
    next_change          varchar(500),
    primary key (id)
);

comment on table compliance_policy_requirement is '政策义务及适用范围';
comment on column compliance_policy_requirement.id is '主键ID';
comment on column compliance_policy_requirement.create_time is '创建时间';
comment on column compliance_policy_requirement.create_by is '创建人';
comment on column compliance_policy_requirement.update_time is '修改时间';
comment on column compliance_policy_requirement.update_by is '修改人';
comment on column compliance_policy_requirement.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_requirement.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_requirement.version is '乐观锁版本号';
comment on column compliance_policy_requirement.requirement_code is '义务唯一编码';
comment on column compliance_policy_requirement.clause_code is '所属条款编码';
comment on column compliance_policy_requirement.platform is '适用平台 ios、android 或 both';
comment on column compliance_policy_requirement.market_code is '适用市场编码，GLOBAL 表示不限地区';
comment on column compliance_policy_requirement.app_type is '适用应用类型或主体';
comment on column compliance_policy_requirement.applies_when is '具体触发条件';
comment on column compliance_policy_requirement.obligation is '需要履行的具体义务';
comment on column compliance_policy_requirement.exemptions is '已核实的例外或复核边界';
comment on column compliance_policy_requirement.effective_on is '官方生效日，未明确时留空';
comment on column compliance_policy_requirement.ends_on is '官方终止日，未明确时留空';
comment on column compliance_policy_requirement.extension_until is '获批延期截止日，不代表默认延期';
comment on column compliance_policy_requirement.next_change is '已公布的下一阶段变化，未取得时留空';

create unique index if not exists uk_compliance_policy_requirement
    on compliance_policy_requirement (requirement_code)
    where del_flag = 0;

create table if not exists compliance_policy_checkpoint
(
    id                bigint                      not null,
    create_time       timestamp(6) with time zone not null default current_timestamp,
    create_by         bigint,
    update_time       timestamp(6) with time zone not null default current_timestamp,
    update_by         bigint,
    data_status       smallint                    not null default 1,
    del_flag          smallint                    not null default 0,
    version           integer                     not null default 0,

    checkpoint_code      varchar(112)                not null,
    requirement_code     varchar(96)                 not null,
    question             varchar(420)                not null,
    evidence_needed      varchar(520)                not null,
    review_boundary      varchar(600)                not null,
    primary key (id)
);

comment on table compliance_policy_checkpoint is '政策检查点';
comment on column compliance_policy_checkpoint.id is '主键ID';
comment on column compliance_policy_checkpoint.create_time is '创建时间';
comment on column compliance_policy_checkpoint.create_by is '创建人';
comment on column compliance_policy_checkpoint.update_time is '修改时间';
comment on column compliance_policy_checkpoint.update_by is '修改人';
comment on column compliance_policy_checkpoint.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_checkpoint.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_checkpoint.version is '乐观锁版本号';
comment on column compliance_policy_checkpoint.checkpoint_code is '检查点唯一编码';
comment on column compliance_policy_checkpoint.requirement_code is '所属政策义务编码';
comment on column compliance_policy_checkpoint.question is '单个可独立核实的问题';
comment on column compliance_policy_checkpoint.evidence_needed is '验证所需证据，不代表已经取得';
comment on column compliance_policy_checkpoint.review_boundary is '必须人工复核的范围或判断限制';

create unique index if not exists uk_compliance_policy_checkpoint
    on compliance_policy_checkpoint (checkpoint_code)
    where del_flag = 0;

create table if not exists compliance_policy_checkpoint_rule
(
    id                bigint                      not null,
    create_time       timestamp(6) with time zone not null default current_timestamp,
    create_by         bigint,
    update_time       timestamp(6) with time zone not null default current_timestamp,
    update_by         bigint,
    data_status       smallint                    not null default 1,
    del_flag          smallint                    not null default 0,
    version           integer                     not null default 0,

    checkpoint_code      varchar(112)                not null,
    rule_code            varchar(128)                not null,
    primary key (id)
);

comment on table compliance_policy_checkpoint_rule is '检查点与规则的关联';
comment on column compliance_policy_checkpoint_rule.id is '主键ID';
comment on column compliance_policy_checkpoint_rule.create_time is '创建时间';
comment on column compliance_policy_checkpoint_rule.create_by is '创建人';
comment on column compliance_policy_checkpoint_rule.update_time is '修改时间';
comment on column compliance_policy_checkpoint_rule.update_by is '修改人';
comment on column compliance_policy_checkpoint_rule.data_status is '数据状态：1启用，0停用';
comment on column compliance_policy_checkpoint_rule.del_flag is '逻辑删除标识：0未删除，1已删除';
comment on column compliance_policy_checkpoint_rule.version is '乐观锁版本号';
comment on column compliance_policy_checkpoint_rule.checkpoint_code is '所关联的检查点编码';
comment on column compliance_policy_checkpoint_rule.rule_code is '规则目录的稳定编码';

create unique index if not exists uk_compliance_policy_checkpoint_rule
    on compliance_policy_checkpoint_rule (checkpoint_code, rule_code)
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
    build_identifier       varchar(128),
    evidence_protocol_version varchar(16),
    evidence_json          text,
    constraint ck_scan_evidence_protocol check (evidence_json is null or
        (evidence_protocol_version is not null and length(trim(evidence_protocol_version)) > 0)),
    release_version        varchar(32)                 not null,
    snapshot_hash          varchar(64)                 not null,
    check_statuses_json    text                        not null,
    executor_version       varchar(32)                 not null,
    blocker_count          integer                     not null default 0,
    warning_count          integer                     not null default 0,
    info_count             integer                     not null default 0,
    passed_rule_count      integer                     not null default 0,
    unknown_rule_count     integer,
    not_applicable_rule_count integer,
    manual_review_rule_count integer,
    error_rule_count       integer,
    detected_sdk_count     integer                     not null default 0,
    failed_rule_count      integer                     not null,
    remediation_count      integer                     not null,
    critical_unknown_rule_count integer,
    completion_rate        numeric(5, 2) check (completion_rate between 0 and 100),
    verified_compliance_rate numeric(5, 2) check (verified_compliance_rate between 0 and 100),
    failed_rule_codes_json text,
    target_markets_json    text,
    scanned_at             timestamp(6) with time zone not null default current_timestamp,
    check (remediation_count = blocker_count + warning_count + info_count),
    primary key (id)
);

comment on table compliance_scan_history is '合规预检扫描历史与复查趋势记录表';
comment on column compliance_scan_history.id is '主键ID';
comment on column compliance_scan_history.platform is '目标平台：ios/android';
comment on column compliance_scan_history.app_identifier is '应用包名或Bundle ID';
comment on column compliance_scan_history.app_version is '应用版本号';
comment on column compliance_scan_history.build_identifier is '待审构建标识，区分同版本多次打包';
comment on column compliance_scan_history.evidence_protocol_version is '该次采集协议版本，存在证据快照时必填';
comment on column compliance_scan_history.evidence_json is '按构建归档的脱敏证据与采集状态，不含原始文件、自由文本或凭据';
comment on column compliance_scan_history.check_statuses_json is '当次扫描的逐规则结果，仅限规则编码、六态与证据类型';
comment on column compliance_scan_history.snapshot_hash is '扫描开始时固定的发布内容摘要';
comment on column compliance_scan_history.executor_version is '本次使用的执行器版本';
comment on column compliance_scan_history.release_version is '扫描使用的规则集版本号';
comment on column compliance_scan_history.blocker_count is '归并后阻断级整改事项数';
comment on column compliance_scan_history.warning_count is '归并后警告级整改事项数';
comment on column compliance_scan_history.info_count is '归并后提示级整改事项数';
comment on column compliance_scan_history.passed_rule_count is '已通过检查项数量';
comment on column compliance_scan_history.unknown_rule_count is '证据不足的检查项数量';
comment on column compliance_scan_history.not_applicable_rule_count is '不适用的检查项数量';
comment on column compliance_scan_history.manual_review_rule_count is '需人工确认的检查项数量';
comment on column compliance_scan_history.error_rule_count is '检测异常的检查项数量';
comment on column compliance_scan_history.detected_sdk_count is '检出的第三方 SDK 模块数量';
comment on column compliance_scan_history.failed_rule_count is '未通过的原始规则数，归并前统计';
comment on column compliance_scan_history.remediation_count is '独立整改事项总数，等于阻断、警告、提示之和';
comment on column compliance_scan_history.critical_unknown_rule_count is '证据不足的阻断级规则数，属于证据不足数量的子集';
comment on column compliance_scan_history.completion_rate is '自动检测完成率（百分比），分母不含人工确认和不适用，分母为零时为空';
comment on column compliance_scan_history.verified_compliance_rate is '已验证项目合规率（百分比），通过数除以通过与未通过之和，无验证结果时为空';
comment on column compliance_scan_history.failed_rule_codes_json is '本次命中规则编码数组JSON';
comment on column compliance_scan_history.target_markets_json is '本次目标发行市场数组JSON';
comment on column compliance_scan_history.scanned_at is '扫描执行时间';

create index if not exists ix_scan_history_build_latest
    on compliance_scan_history (platform, app_identifier, build_identifier, scanned_at desc, id desc)
    where data_status = 1 and del_flag = 0 and build_identifier is not null;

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

-- PostgreSQL 发布目录。单条 SELECT 一致性读取全部工作表，明确列白名单和稳定排序。
create or replace view compliance_release_candidate as
select jsonb_build_object(
    'executorVersion', '1.4.0',
    'appleLists', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', b.id, 'edition', b.edition, 'expectedCount', b.expected_count, 'sourceUrl', b.source_url,
            'verifiedAt', to_char(b.verified_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
            'entries', (select coalesce(jsonb_agg(jsonb_build_object(
                'officialName', r.official_name, 'identifier', r.identifier, 'sdkCode', r.sdk_code
            ) order by r.id), '[]'::jsonb)
            from compliance_sdk_apple_entry r where r.edition = b.edition and r.data_status = 1 and r.del_flag = 0)
        ) order by b.id), '[]'::jsonb)
        from compliance_sdk_apple_list b where b.data_status = 1 and b.del_flag = 0),
    'sdks', (select case when exists (
            select 1 from (
                select sdk_code from compliance_sdk_source where data_status = 1 and del_flag = 0
                union all select sdk_code from compliance_sdk_fingerprint where data_status = 1 and del_flag = 0
                union all select sdk_code from compliance_sdk_version_rule where data_status = 1 and del_flag = 0
                union all select sdk_code from compliance_sdk_dependency where data_status = 1 and del_flag = 0
                union all select sdk_code from compliance_sdk_data_practice where data_status = 1 and del_flag = 0
                union all select sdk_code from compliance_sdk_policy where data_status = 1 and del_flag = 0
            ) refs where not exists (
                select 1 from compliance_sdk_module parent
                where parent.sdk_code = refs.sdk_code and parent.del_flag = 0
            )
        ) then null else coalesce(jsonb_agg(jsonb_build_object(
            'id', m.id,
            'productName', p.product_name,
            'vendor', p.vendor,
            'website', p.website,
            'productCode', m.product_code,
            'sdkCode', m.sdk_code,
            'sdkName', m.sdk_name,
            'sdkCategory', m.sdk_category,
            'sort', m.sort,
            'sources', (select coalesce(jsonb_agg(jsonb_build_object(
                    'sourceCode', r.source_code,
                    'url', r.url,
                    'applicableVersion', r.applicable_version,
                    'verifiedAt', to_char(r.verified_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"')
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_source r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0),
            'fingerprints', (select coalesce(jsonb_agg(jsonb_build_object(
                    'platform', r.platform,
                    'ecosystem', r.ecosystem,
                    'matchMode', r.match_mode,
                    'identifier', r.identifier,
                    'sourceCode', r.source_code
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_fingerprint r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0),
            'versionRules', (select coalesce(jsonb_agg(jsonb_build_object(
                    'platform', r.platform,
                    'ruleKind', r.rule_kind,
                    'versionValue', r.version_value,
                    'scope', r.scope,
                    'effectiveFrom', r.effective_from,
                    'effectiveUntil', r.effective_until,
                    'sourceCode', r.source_code
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_version_rule r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0),
            'dependencies', (select coalesce(jsonb_agg(jsonb_build_object(
                    'platform', r.platform,
                    'targetCode', r.target_code,
                    'relation', r.relation,
                    'conditionText', r.condition_text,
                    'sourceCode', r.source_code
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_dependency r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0),
            'practices', (select coalesce(jsonb_agg(jsonb_build_object(
                    'platform', r.platform,
                    'dataType', r.data_type,
                    'purposes', r.purposes,
                    'collected', r.collected,
                    'shared', r.shared,
                    'tracking', r.tracking,
                    'linked', r.linked,
                    'activation', r.activation,
                    'conditionText', r.condition_text,
                    'sourceCode', r.source_code
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_data_practice r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0),
            'policies', (select coalesce(jsonb_agg(jsonb_build_object(
                    'platform', r.platform,
                    'policyKind', r.policy_kind,
                    'policyValue', r.policy_value,
                    'reasonCodes', r.reason_codes,
                    'conditionText', r.condition_text,
                    'sourceCode', r.source_code
                ) order by r.id), '[]'::jsonb)
                from compliance_sdk_policy r
                where r.sdk_code = m.sdk_code and r.data_status = 1 and r.del_flag = 0)
        ) order by m.sort, m.id), '[]'::jsonb) end
        from compliance_sdk_module m
        left join compliance_sdk_catalog p on p.product_code = m.product_code and p.data_status = 1 and p.del_flag = 0
        where m.data_status = 1 and m.del_flag = 0),
    'categories', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'categoryCode', category_code,
            'platformScope', platform_scope, 'nameZh', name_zh,
            'nameEn', name_en, 'descriptionZh', description_zh,
            'descriptionEn', description_en, 'sort', sort
        ) order by sort, id), '[]'::jsonb)
        from compliance_rule_category where data_status = 1 and del_flag = 0),
    'rules', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'ruleCode', rule_code,
            'seoSlug', seo_slug, 'pillar', pillar,
            'platform', platform, 'severity', severity,
            'guidelineRef', guideline_ref, 'officialDocUrl', official_doc_url,
            'evaluatorType', evaluator_type, 'conditionJson', condition_json::text,
            'targetMarketsJson', target_markets_json::text, 'isFreePreview', is_free_preview,
            'sort', sort
        ) order by sort, id), '[]'::jsonb)
        from compliance_rule_definition where data_status = 1 and del_flag = 0),
    'texts', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'ruleId', rule_id,
            'locale', locale, 'title', title,
            'summary', summary, 'remediationStepsMd', remediation_steps_md,
            'appealHint', appeal_hint
        ) order by id), '[]'::jsonb)
        from compliance_rule_i18n where data_status = 1 and del_flag = 0),
    'trademarks', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'brandCode', brand_code,
            'brandName', brand_name, 'brandCategory', brand_category,
            'aliasesJson', aliases_json::text, 'ownerEntity', owner_entity,
            'riskLevel', risk_level, 'matchScope', match_scope,
            'sourceCode', source_code, 'sourceUrl', source_url,
            'verifiedAt', to_char(verified_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'), 'sort', sort
        ) order by sort, id), '[]'::jsonb)
        from compliance_trademark_catalog where data_status = 1 and del_flag = 0),
    'sources', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'sourceCode', source_code,
            'sourceName', source_name, 'official', official,
            'platform', platform, 'sourceType', source_type,
            'sourceUrl', source_url
        ) order by id), '[]'::jsonb)
        from compliance_policy_source where data_status = 1 and del_flag = 0 and official),
    'clauses', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'clauseCode', clause_code,
            'sourceCode', source_code, 'locator', locator,
            'title', title, 'verifiedAt', to_char(verified_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"')
        ) order by id), '[]'::jsonb)
        from compliance_policy_clause where data_status = 1 and del_flag = 0),
    'requirements', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'requirementCode', requirement_code,
            'clauseCode', clause_code, 'platform', platform,
            'marketCode', market_code, 'appType', app_type,
            'appliesWhen', applies_when, 'obligation', obligation,
            'exemptions', exemptions, 'effectiveOn', effective_on,
            'endsOn', ends_on, 'extensionUntil', extension_until,
            'nextChange', next_change
        ) order by id), '[]'::jsonb)
        from compliance_policy_requirement where data_status = 1 and del_flag = 0),
    'checkpoints', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'checkpointCode', checkpoint_code,
            'requirementCode', requirement_code, 'question', question,
            'evidenceNeeded', evidence_needed, 'reviewBoundary', review_boundary
        ) order by id), '[]'::jsonb)
        from compliance_policy_checkpoint where data_status = 1 and del_flag = 0),
    'links', (select coalesce(jsonb_agg(jsonb_build_object(
            'id', id, 'checkpointCode', checkpoint_code,
            'ruleCode', rule_code
        ) order by id), '[]'::jsonb)
        from compliance_policy_checkpoint_rule where data_status = 1 and del_flag = 0)
)::text as snapshot_json;

-- 版本内容一经封存只能读。生命周期操作保留独立流水，与状态更新同事务。
create or replace function compliance_record_release() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception '禁止删除已封存的版本';
    end if;
    if tg_op = 'UPDATE' and
        (new.id, new.release_version, new.snapshot_json, new.snapshot_hash, new.executor_version, new.change_summary,
         new.del_flag, new.data_status, new.create_time, new.create_by)
        is distinct from
        (old.id, old.release_version, old.snapshot_json, old.snapshot_hash, old.executor_version, old.change_summary,
         old.del_flag, old.data_status, old.create_time, old.create_by) then
        raise exception '禁止改写已封存的版本';
    end if;
    if tg_op = 'INSERT' and (new.snapshot_hash <> encode(sha256(convert_to(new.snapshot_json,'UTF8')), 'hex')
        or new.executor_version is distinct from (new.snapshot_json::jsonb ->> 'executorVersion')) then
        raise exception '快照摘要或执行器版本不匹配';
    end if;
    insert into compliance_rule_release_event(release_version, previous_status, release_status, operator_id, change_summary)
        values(new.release_version, old.release_status, new.release_status, new.update_by, coalesce(new.verification_ref, new.change_summary));
    return new;
end
$$;
create or replace trigger trg_compliance_rule_release before insert or update or delete on compliance_rule_release
    for each row execute function compliance_record_release();

-- 巡检存档独立于发布视图，首次基线和正文变化各保存一份。
create table if not exists compliance_policy_observation
(
    id               bigint generated always as identity primary key,
    source_code      varchar(128) not null,
    source_name      text not null,
    official         boolean not null,
    source_url       text not null,
    resolved_url     text not null,
    observed_at      timestamp with time zone not null,
    previous_id      bigint,
    content_hash     varchar(64) not null,
    content_text     text not null,
    release_version  varchar(128) not null,
    snapshot_hash    varchar(64) not null,
    impact_json      text,
    review_status    varchar(16),
    reviewed_at      timestamp with time zone,
    reviewed_by      bigint,
    review_note      text,
    resolved_at      timestamp with time zone,
    resolved_by      bigint,
    resolution_note  text,
    resolved_version varchar(128),
    constraint ck_observation_review check (
        (review_status is null and (previous_id is null or not official))
        or (official and previous_id is not null and impact_json is not null
            and review_status is not null and review_status in ('PENDING', 'CONFIRMED', 'DISMISSED', 'RESOLVED')))
);

create index if not exists ix_policy_observation_source on compliance_policy_observation (source_code, id desc);
create index if not exists ix_policy_observation_review on compliance_policy_observation (review_status, id desc)
    where previous_id is not null;
create unique index if not exists uk_policy_observation_previous on compliance_policy_observation (previous_id)
    where previous_id is not null;

comment on table compliance_policy_observation is '授权巡检正文基线、变化和人工复核，独立于正式政策库';
comment on column compliance_policy_observation.id is '存档序号';
comment on column compliance_policy_observation.source_code is '来源编码';
comment on column compliance_policy_observation.source_name is '来源名称';
comment on column compliance_policy_observation.official is '是否官方';
comment on column compliance_policy_observation.source_url is '授权原址';
comment on column compliance_policy_observation.resolved_url is '实际访问地址';
comment on column compliance_policy_observation.observed_at is '采集时间';
comment on column compliance_policy_observation.previous_id is '前一份存档序号';
comment on column compliance_policy_observation.content_hash is '正文摘要';
comment on column compliance_policy_observation.content_text is '规范化正文';
comment on column compliance_policy_observation.release_version is '巡检所用发布版本';
comment on column compliance_policy_observation.snapshot_hash is '发布快照摘要';
comment on column compliance_policy_observation.impact_json is '冻结影响清单';
comment on column compliance_policy_observation.review_status is '复核状态，基线和辅助线索为空';
comment on column compliance_policy_observation.reviewed_at is '复核时间';
comment on column compliance_policy_observation.reviewed_by is '复核人';
comment on column compliance_policy_observation.review_note is '复核依据';
comment on column compliance_policy_observation.resolved_at is '结案时间';
comment on column compliance_policy_observation.resolved_by is '结案人';
comment on column compliance_policy_observation.resolution_note is '验证依据';
comment on column compliance_policy_observation.resolved_version is '结案时生效的发布版本';

commit;
