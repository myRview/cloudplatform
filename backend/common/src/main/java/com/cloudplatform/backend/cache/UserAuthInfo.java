package com.cloudplatform.backend.cache;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 *  Redis 中缓存的用户鉴权信息。
 *
 * <p>鉴权（角色、权限）与请求上下文均以该对象为准，不再依赖登录瞬时写入的 SaSession 快照。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserAuthInfo {

    /** 用户 ID */
    private Integer userId;

    /** 用户名 */
    private String username;

    /** 角色码列表（如 ADMIN、USER） */
    private List<String> roles;

    /** 权限码列表（管理员含通配符 "*"） */
    private List<String> permissions;

    /** 缓存写入时间戳（毫秒） */
    private Long updateTime;
}
