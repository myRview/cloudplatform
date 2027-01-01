create table c_chat_message
(
    id            int auto_increment comment '主键'
        primary key,
    session_id    varchar(128)                       not null comment '会话ID，对应 ChatMemory.id()',
    message_index int      default 0                 not null comment '消息序号，保证对话顺序',
    message_type  varchar(32)                        null comment '消息类型：USER/AI/SYSTEM/TOOL_EXECUTION_RESULT 等（冗余列，便于检索）',
    message_json  json                               null,
    create_time   datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time   datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间'
)
    comment 'Agent 对话消息存储表';

create index idx_session_index
    on c_chat_message (session_id, message_index);

create index idx_session_type
    on c_chat_message (session_id, message_type);

create table c_chat_session
(
    id          int auto_increment comment '主键'
        primary key,
    session_id  varchar(128)                       not null comment '会话ID，对应 ChatMemory.id() 与 c_chat_message.session_id',
    user_id     int                                not null comment '所属用户ID，对应 c_user.id',
    title       varchar(255)                       null comment '会话标题（对话列表展示用）',
    create_time datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_session_id
        unique (session_id)
)
    comment 'Agent 用户对话会话（对话列表）表';

create index idx_user_update
    on c_chat_session (user_id, update_time);

create table c_chat_token_usage
(
    id            int auto_increment comment '主键'
        primary key,
    session_id    varchar(128)                       not null comment '会话ID，对应 c_chat_session.session_id',
    user_id       int                                not null comment '用户ID，对应 c_user.id',
    model_name    varchar(64)                        not null comment '本次问答使用的模型名称',
    input_tokens  int                                null comment '输入 token 数（模型未返回用量时为 NULL）',
    output_tokens int                                null comment '输出 token 数（模型未返回用量时为 NULL）',
    total_tokens  int                                null comment '总消耗 token 数（模型未返回用量时为 NULL）',
    latency_ms    int                                null comment '本轮问答耗时（毫秒）',
    create_time   datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time   datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间'
)
    comment '用户每次问答 token 消耗记录表';

create index idx_token_usage_model_time
    on c_chat_token_usage (model_name, create_time);

create index idx_token_usage_session
    on c_chat_token_usage (session_id, create_time);

create index idx_token_usage_user_time
    on c_chat_token_usage (user_id, create_time);

create table c_login_log
(
    id             int auto_increment comment '主键'
        primary key,
    message_id     varchar(64)                        null comment '消息ID（MQ异步日志幂等键）',
    user_id        int                                null comment '用户ID，登录失败且未匹配到用户时为空',
    username       varchar(50)                        null comment '登录用户名',
    login_identify varchar(100)                       null comment '登录标识（脱敏后的用户名/邮箱/手机号）',
    client_ip      varchar(64)                        null comment '客户端IP',
    user_agent     varchar(255)                       null comment 'User-Agent',
    status         tinyint  default 1                 not null comment '登录结果：1-成功，0-失败',
    failure_reason varchar(255)                       null comment '失败原因',
    create_time    datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time    datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间'
)
    comment '用户登录日志表';

create index idx_login_log_time
    on c_login_log (create_time);

create index idx_login_log_user_time
    on c_login_log (user_id, create_time);

create unique index uk_login_log_message_id
    on c_login_log (message_id);

create table c_permission
(
    id          int auto_increment comment '主键'
        primary key,
    name        varchar(64)                        not null comment '权限名称',
    code        varchar(128)                       not null comment '权限标识，如 system:user:list',
    type        tinyint  default 3                 not null comment '权限类型：1-菜单，2-按钮，3-接口',
    parent_id   int      default 0                 not null comment '父级 ID，0 表示顶级',
    path        varchar(255)                       null comment '资源路径 / 前端路由',
    description varchar(255)                       null comment '权限描述',
    status      tinyint  default 1                 not null comment '状态：1-启用，0-禁用',
    create_time datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_permission_code
        unique (code)
)
    comment '权限表';

create index idx_permission_type
    on c_permission (type);

create table c_role
(
    id          int auto_increment comment '主键'
        primary key,
    name        varchar(64)                        not null comment '角色名称',
    code        varchar(64)                        not null comment '角色标识，如 ADMIN、USER',
    description varchar(255)                       null comment '角色描述',
    status      tinyint  default 1                 not null comment '状态：1-启用，0-禁用',
    create_time datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_role_code
        unique (code)
)
    comment '角色表';

create table c_role_permission
(
    id            int auto_increment comment '主键'
        primary key,
    role_id       int                                not null comment '角色 ID',
    permission_id int                                not null comment '权限 ID',
    create_time   datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time   datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_role_permission
        unique (role_id, permission_id)
)
    comment '角色权限关联表';

create index idx_permission_id
    on c_role_permission (permission_id);

create table c_sensitive_access_log
(
    id                int auto_increment comment '主键'
        primary key,
    message_id        varchar(64)                        null comment '消息ID（MQ异步留痕编号/幂等键）',
    operator_id       int                                not null comment '操作人ID',
    operator_username varchar(50)                        not null comment '操作人用户名',
    target_user_id    int                                not null comment '被查看用户ID',
    target_username   varchar(50)                        null comment '被查看用户名',
    fields            varchar(128)                       not null comment '查看的敏感字段，如 phone,email',
    client_ip         varchar(64)                        null comment '操作人IP',
    user_agent        varchar(255)                       null comment 'User-Agent',
    create_time       datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time       datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间'
)
    comment '敏感信息明文访问留痕表';

create index idx_sensitive_access_operator
    on c_sensitive_access_log (operator_id, create_time);

create index idx_sensitive_access_target
    on c_sensitive_access_log (target_user_id, create_time);

create unique index uk_sensitive_access_message_id
    on c_sensitive_access_log (message_id);

create table c_user
(
    id              int auto_increment comment '用户ID，主键，自增'
        primary key,
    username        varchar(50)                        not null comment '用户名',
    password        varchar(100)                       not null comment '密码（加密后）',
    salt            varchar(32)                        not null comment '盐值（用于密码加密）',
    status          int      default 1                 null comment '状态：1-启用，0-禁用',
    avatar_url      varchar(255)                       null comment '头像URL',
    email           varchar(100)                       null comment '邮箱',
    phone           varchar(20)                        null comment '手机号',
    create_time     datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time     datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    last_login_time datetime                           null comment '最后登录时间',
    last_login_ip   varchar(64)                        null comment '最后登录IP',
    constraint idx_user_email
        unique (email),
    constraint idx_user_phone
        unique (phone),
    constraint idx_user_username
        unique (username)
)
    comment '用户表';

create table c_user_permission
(
    id            int auto_increment comment '主键'
        primary key,
    user_id       int                                not null comment '用户 ID',
    permission_id int                                not null comment '权限 ID',
    create_time   datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time   datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_user_permission
        unique (user_id, permission_id)
)
    comment '用户权限关联表';

create index idx_permission_id
    on c_user_permission (permission_id);

create table c_user_role
(
    id          int auto_increment comment '主键'
        primary key,
    user_id     int                                not null comment '用户 ID',
    role_id     int                                not null comment '角色 ID',
    create_time datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_user_role
        unique (user_id, role_id)
)
    comment '用户角色关联表';

create index idx_role_id
    on c_user_role (role_id);

