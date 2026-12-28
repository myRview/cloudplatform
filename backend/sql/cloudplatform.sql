create table if not exists c_chat_message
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

create table if not exists c_chat_session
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

create table if not exists c_permission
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

create table if not exists c_role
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

create table if not exists c_role_permission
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

create table if not exists c_user
(
    id          int auto_increment comment '用户ID，主键，自增'
        primary key,
    username    varchar(50)                        not null comment '用户名',
    password    varchar(100)                       not null comment '密码（加密后）',
    salt        varchar(32)                        not null comment '盐值（用于密码加密）',
    status      int      default 1                 null comment '状态：1-启用，0-禁用',
    avatar_url  varchar(255)                       null comment '头像URL',
    email       varchar(100)                       null comment '邮箱',
    phone       varchar(20)                        null comment '手机号',
    create_time datetime default CURRENT_TIMESTAMP null comment '创建时间',
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint idx_user_email
        unique (email),
    constraint idx_user_phone
        unique (phone),
    constraint idx_user_username
        unique (username)
)
    comment '用户表';

create table if not exists c_user_permission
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

create table if not exists c_user_role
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

