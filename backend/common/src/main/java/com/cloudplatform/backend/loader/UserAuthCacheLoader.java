package com.cloudplatform.backend.loader;

import com.cloudplatform.backend.vo.UserAuthInfo;

import java.util.Optional;

/**
 * 用户鉴权缓存的数据库回源加载器。
 *
 * <p>仅由具备业务库的 user 模块实现；agent 等模块不提供该 Bean，
 * 鉴权完全从 Redis 读取，不回源数据库。
 */
public interface UserAuthCacheLoader {

    /** 从数据库构建指定用户的鉴权信息；用户不存在或已禁用时返回 Optional.empty() */
    Optional<UserAuthInfo> load(Integer userId);
}
