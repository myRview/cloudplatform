package com.cloudplatform.backend.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.PhoneUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.cache.RedisCache;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.constant.LoginGuardConst;
import com.cloudplatform.backend.constant.OperationLogConst;
import com.cloudplatform.backend.constant.SaTokenConst;
import com.cloudplatform.backend.constant.VerifyCodeConst;
import com.cloudplatform.backend.dto.*;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.enums.PermissionCode;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import com.cloudplatform.backend.mq.LoginLogMessage;
import com.cloudplatform.backend.mq.RabbitMqHelper;
import com.cloudplatform.backend.utils.MaskUtil;
import com.cloudplatform.backend.utils.RequestInfoUtil;
import com.cloudplatform.backend.service.CaptchaService;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserAuthCacheService;
import com.cloudplatform.backend.service.UserPermissionService;
import com.cloudplatform.backend.service.UserRoleService;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.utils.EmailUtil;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.PermissionVO;
import com.cloudplatform.backend.vo.ProfileVO;
import com.cloudplatform.backend.vo.RoleVO;
import com.cloudplatform.backend.vo.UserVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 用户服务实现。
 *
 * <p>MyBatis-Plus 3.5.19 起 IService/ServiceImpl 迁移到 spring 模块，且链式查询
 * 不再提供 count()/page() 等终结方法，终结操作统一由 IRepository 的
 * exists(Wrapper)、page(Page, Wrapper) 等方法提供，故这里显式构造 Wrapper。
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, UserEntity> implements UserService {

    @Autowired
    private RoleService roleService;

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private UserPermissionService userPermissionService;

    @Autowired
    private UserRoleMapper userRoleMapper;

    @Autowired
    private RabbitMqHelper rabbitMqHelper;

    @Autowired
    private UserAuthCacheService userAuthCacheService;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private CaptchaService captchaService;

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * salt 字段 VARCHAR(32)，取 16 位随机串
     */
    private static final int SALT_LENGTH = 16;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO create(UserCreateRequest request) {
        // 用户名唯一性校验（表未建唯一索引，故在业务层兜底）
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, request.getUsername());
        if (exists(wrapper)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名已存在");
        }

        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }

        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }

        // 生成盐值并用 SHA-256(明文密码 + 盐) 加密，密文 64 位，满足 password VARCHAR(100)
        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);

        UserEntity user = new UserEntity();
        user.setUsername(request.getUsername());
        user.setPassword(encrypted);
        user.setSalt(salt);
        user.setStatus(UserStatus.enabled.getCode());
        user.setAvatarUrl(request.getAvatarUrl());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        save(user);

        RoleEntity userRole =
                roleService.getOrInitRole(RoleCode.USER.getCode(), RoleCode.USER.getDescription(), "系统默认普通用户角色");
        userRoleService.assign(user.getId(), Collections.singletonList(userRole.getId()));
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public UserVO update(Integer id, UserUpdateRequest request) {
        // 先确认存在，避免 updateById 影响 0 行却返回成功
        getOrThrow(id);

        // 防御：列表回显的是脱敏值，若原样提交则视为未修改，避免掩码写回数据库
        if (StrUtil.isNotBlank(request.getEmail()) && request.getEmail().contains("***")) {
            request.setEmail(null);
        }
        if (StrUtil.isNotBlank(request.getPhone()) && request.getPhone().contains("***")) {
            request.setPhone(null);
        }

        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }

        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }

        UserEntity user = new UserEntity();
        user.setId(id);
        user.setAvatarUrl(request.getAvatarUrl());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setStatus(request.getStatus());
        updateById(user);

        user = getById(id);
        // 账号状态等变更同步到 Redis 鉴权缓存
        userAuthCacheService.refresh(id);
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public UserVO getOrThrow(Integer id) {
        UserEntity user = getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public IPage<UserVO> page(UserQueryRequest query) {
        if (query == null) {
            query = new UserQueryRequest();
        }
        long current = query.getCurrent() > 0 ? query.getCurrent() : 1;
        long size = query.getSize() > 0 ? Math.min(query.getSize(), 200) : 10;
        boolean canViewPlain = StpUtil.hasPermission(PermissionCode.USER_SENSITIVE_VIEW);

        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .like(StrUtil.isNotBlank(query.getUsername()), UserEntity::getUsername, query.getUsername())
                .eq(query.getStatus() != null, UserEntity::getStatus, query.getStatus())
                .like(StrUtil.isNotBlank(query.getEmail()), UserEntity::getEmail, query.getEmail())
                .like(StrUtil.isNotBlank(query.getPhone()), UserEntity::getPhone, query.getPhone())
                .ge(StrUtil.isNotBlank(query.getCreateTimeStart()), UserEntity::getCreateTime,
                        parseDateTime(query.getCreateTimeStart(), true))
                .le(StrUtil.isNotBlank(query.getCreateTimeEnd()), UserEntity::getCreateTime,
                        parseDateTime(query.getCreateTimeEnd(), false))
                .orderByDesc(UserEntity::getCreateTime)
                .orderByDesc(UserEntity::getId);

        // 角色筛选（roleId / roleCode）：先定位匹配用户集合，再与主查询取交集
        if (query.getRoleId() != null || StrUtil.isNotBlank(query.getRoleCode())) {
            Integer roleId = query.getRoleId();
            if (roleId == null) {
                RoleEntity role = roleService.getByCode(query.getRoleCode());
                if (role == null) {
                    return emptyUserPage(current, size);
                }
                roleId = role.getId();
            }
            List<Integer> matchedUserIds = userRoleMapper.selectList(
                            new LambdaQueryWrapper<UserRoleEntity>()
                                    .select(UserRoleEntity::getUserId)
                                    .eq(UserRoleEntity::getRoleId, roleId))
                    .stream().map(UserRoleEntity::getUserId).collect(Collectors.toList());
            if (matchedUserIds.isEmpty()) {
                return emptyUserPage(current, size);
            }
            wrapper.in(UserEntity::getId, matchedUserIds);
        }

        Page<UserEntity> page = page(Page.of(current, size), wrapper);
        Map<Integer, List<RoleVO>> roleMap = batchRoles(page.getRecords().stream()
                .map(UserEntity::getId).collect(Collectors.toList()));

        Page<UserVO> userPage = new Page<>();
        userPage.setCurrent(page.getCurrent());
        userPage.setSize(page.getSize());
        userPage.setTotal(page.getTotal());
        userPage.setRecords(page.getRecords().stream()
                .map(item -> UserVO.from(item.getId(), item.getUsername(), item.getStatus(),
                        item.getAvatarUrl(), item.getEmail(), item.getPhone(), item.getCreateTime(),
                        roleMap.getOrDefault(item.getId(), Collections.emptyList()),
                        item.getLastLoginTime(), item.getLastLoginIp(), canViewPlain))
                .collect(Collectors.toList()));
        return userPage;
    }

    private IPage<UserVO> emptyUserPage(long current, long size) {
        Page<UserVO> empty = new Page<>();
        empty.setCurrent(current);
        empty.setSize(size);
        empty.setTotal(0);
        empty.setRecords(Collections.emptyList());
        return empty;
    }

    /**
     * 批量查询用户角色，避免列表逐行查询
     */
    private Map<Integer, List<RoleVO>> batchRoles(List<Integer> userIds) {
        Map<Integer, List<RoleVO>> result = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return result;
        }
        List<UserRoleEntity> relations = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRoleEntity>()
                        .in(UserRoleEntity::getUserId, userIds));
        if (relations.isEmpty()) {
            return result;
        }
        Set<Integer> roleIds = relations.stream().map(UserRoleEntity::getRoleId)
                .collect(Collectors.toSet());
        Map<Integer, RoleVO> roleById = roleService.listByIds(roleIds).stream()
                .filter(r -> Integer.valueOf(UserStatus.enabled.getCode()).equals(r.getStatus()))
                .collect(Collectors.toMap(RoleEntity::getId, r ->
                        RoleVO.of(r.getId(), r.getName(), r.getCode(), r.getDescription(),
                                r.getStatus(), r.getCreateTime()), (a, b) -> a));
        for (UserRoleEntity relation : relations) {
            RoleVO role = roleById.get(relation.getRoleId());
            if (role != null) {
                result.computeIfAbsent(relation.getUserId(), k -> new ArrayList<>()).add(role);
            }
        }
        return result;
    }

    private LocalDateTime parseDateTime(String value, boolean startOfDay) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        String normalized = value.trim().replace('T', ' ');
        if (normalized.length() == 10) {
            normalized += startOfDay ? " 00:00:00" : " 23:59:59";
        }
        try {
            return LocalDateTime.parse(normalized, DATE_TIME_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "时间格式不正确，应为 yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss");
        }
    }

    @Override
    public Boolean updatePassword(PasswordRequest request) {
        UserEntity user = getById(request.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }

        String encrypted = SecureUtil.sha256(request.getPassword() + user.getSalt());
        if (encrypted.equals(user.getPassword())) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "新密码不能与旧密码相同");
        }
        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        encrypted = SecureUtil.sha256(request.getPassword() + salt);
        UserEntity update = new UserEntity();
        update.setSalt(salt);
        update.setId(request.getId());
        update.setPassword(encrypted);
        boolean updated = this.updateById(update);
        if (updated) {
            StpUtil.logout(user.getId());
        }
        return updated;
    }


    @Override
    public LoginUserVO login(LoginRequest request) {
        if (isCodeLogin(request)) {
            return loginByCode(request);
        }
        return loginByPassword(request);
    }

    /**
     * 是否为验证码登录：显式指定 loginType=code，或未指定 loginType 但携带了 code。
     */
    private boolean isCodeLogin(LoginRequest request) {
        if ("code".equalsIgnoreCase(request.getLoginType())) {
            return true;
        }
        if ("password".equalsIgnoreCase(request.getLoginType())) {
            return false;
        }
        return StrUtil.isNotBlank(request.getCode());
    }

    /**
     * 账号密码登录：身份与 IP 双维度失败计数，连续失败触发图形验证码与临时锁定，防止暴力破解。
     */
    private LoginUserVO loginByPassword(LoginRequest request) {
        String identify = StrUtil.isNotBlank(request.getUsername()) ? request.getUsername()
                : StrUtil.isNotBlank(request.getEmail()) ? request.getEmail() : request.getPhone();
        String maskedIdentify = identify == null ? "" : MaskUtil.maskText(identify);
        String clientIp = RequestInfoUtil.getClientIp();
        String userAgent = RequestInfoUtil.getUserAgent();
        Integer logUserId = null;
        String logUsername = maskedIdentify;

        try {
            boolean flag = false;
            LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
            if (StrUtil.isNotBlank(request.getUsername())) {
                queryWrapper.eq(UserEntity::getUsername, request.getUsername());
                flag = true;
            }
            if (!flag && StrUtil.isNotBlank(request.getEmail())) {
                if (!EmailUtil.isValidEmail(request.getEmail())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
                }
                queryWrapper.eq(UserEntity::getEmail, request.getEmail());
                flag = true;
            }
            if (!flag && StrUtil.isNotBlank(request.getPhone())) {
                if (!PhoneUtil.isPhone(request.getPhone())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
                }
                queryWrapper.eq(UserEntity::getPhone, request.getPhone());
                flag = true;
            }
            if (!flag) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "用户名、邮箱或手机号不能为空");
            }
            if (StrUtil.isBlank(request.getPassword())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "密码不能为空");
            }

            String identityKey = null;
            if (identify != null) {
                identityKey = identify.trim().toLowerCase(Locale.ROOT);
            }
            String ipKey = StrUtil.isBlank(clientIp) ? "unknown" : clientIp;
            // 锁定优先判断，锁定期间直接拒绝，避免继续探测账号或密码
            checkLoginLocked(identityKey, ipKey);
            // 密码登录必须提供正确的一次性图形验证码
            captchaService.verifyAndConsume(request.getCaptchaKey(), request.getCaptchaCode());

            UserEntity user = this.getOne(queryWrapper);
            if (user == null) {
                throw recordPasswordFailure(identityKey, ipKey);
            }
            logUserId = user.getId();
            logUsername = user.getUsername();
            if (!Integer.valueOf(UserStatus.enabled.getCode()).equals(user.getStatus())) {
                throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用");
            }

            String sha256 = SecureUtil.sha256(request.getPassword() + user.getSalt());
            if (!user.getPassword().equals(sha256)) {
                throw recordPasswordFailure(identityKey, ipKey);
            }

            clearLoginFailure(identityKey);
            return completeLogin(user, maskedIdentify, clientIp, userAgent);
        } catch (BusinessException e) {
            writeLoginLog(logUserId, logUsername, maskedIdentify, clientIp, userAgent, 0, e.getMessage());
            throw e;
        }
    }

    /** 检查身份维度与 IP 维度是否处于 15 分钟锁定期 */
    private void checkLoginLocked(String identityKey, String ipKey) {
        if (Boolean.TRUE.equals(redisCache.hasKey(LoginGuardConst.LOCK_KEY_PREFIX + identityKey))) {
            log.warn("登录身份已锁定, identity={}, ip={}", identityKey, ipKey);
            throw new BusinessException(ResultCode.ACCOUNT_LOCKED, "密码错误次数过多，账号已锁定 15 分钟");
        }
        if (Boolean.TRUE.equals(redisCache.hasKey(LoginGuardConst.IP_LOCK_KEY_PREFIX + ipKey))) {
            log.warn("登录 IP 已锁定, ip={}", ipKey);
            throw new BusinessException(ResultCode.ACCOUNT_LOCKED, "当前网络登录尝试过于频繁，请 15 分钟后再试");
        }
    }

    /** 记录一次密码错误并返回应抛出的业务异常；达到阈值时写入 15 分钟锁定键 */
    private BusinessException recordPasswordFailure(String identityKey, String ipKey) {
        Duration window = Duration.ofSeconds(LoginGuardConst.LOCK_WINDOW_SECONDS);
        Long identityFails = incrementWithWindow(LoginGuardConst.FAIL_KEY_PREFIX + identityKey, window);
        Long ipFails = incrementWithWindow(LoginGuardConst.IP_FAIL_KEY_PREFIX + ipKey, window);
        if (identityFails == null || ipFails == null) {
            return new BusinessException(ResultCode.INTERNAL_ERROR, "登录服务暂时不可用，请稍后重试");
        }
        if (identityFails >= LoginGuardConst.MAX_FAIL_ATTEMPTS) {
            redisCache.set(LoginGuardConst.LOCK_KEY_PREFIX + identityKey, "1", window);
            log.warn("账号密码连续失败达上限，临时锁定, identity={}, ip={}", identityKey, ipKey);
            return new BusinessException(ResultCode.ACCOUNT_LOCKED, "密码错误次数过多，账号已锁定 15 分钟");
        }
        if (ipFails >= LoginGuardConst.MAX_IP_FAIL_ATTEMPTS) {
            redisCache.set(LoginGuardConst.IP_LOCK_KEY_PREFIX + ipKey, "1", window);
            log.warn("同 IP 登录失败达上限，临时锁定, ip={}", ipKey);
            return new BusinessException(ResultCode.ACCOUNT_LOCKED, "当前网络登录尝试过于频繁，请 15 分钟后再试");
        }
        if (identityFails >= LoginGuardConst.CAPTCHA_REQUIRED_AFTER_FAILS) {
            return new BusinessException(ResultCode.CAPTCHA_REQUIRED, "账号或密码错误，请输入图形验证码后重试");
        }
        return new BusinessException(ResultCode.UNAUTHORIZED, "账号或密码错误");
    }

    private Long incrementWithWindow(String key, Duration window) {
        Long count = redisCache.increment(key, 1);
        if (count != null && count == 1L) {
            redisCache.expire(key, window);
        }
        return count;
    }

    /** 登录成功仅清理该身份的失败计数与锁定；IP 计数保留以持续防范同 IP 轮换账号爆破 */
    private void clearLoginFailure(String identityKey) {
        redisCache.delete(LoginGuardConst.FAIL_KEY_PREFIX + identityKey);
        redisCache.delete(LoginGuardConst.LOCK_KEY_PREFIX + identityKey);
    }

    /**
     * 手机号 / 邮箱验证码登录
     */
    private LoginUserVO loginByCode(LoginRequest request) {
        boolean isPhone = StrUtil.isNotBlank(request.getPhone());
        boolean isEmail = !isPhone && StrUtil.isNotBlank(request.getEmail());
        String identify = isPhone ? request.getPhone() : isEmail ? request.getEmail() : null;
        String maskedIdentify = identify == null ? "" : MaskUtil.maskText(identify);
        String clientIp = RequestInfoUtil.getClientIp();
        String userAgent = RequestInfoUtil.getUserAgent();
        Integer logUserId = null;
        String logUsername = maskedIdentify;

        try {
            if (StrUtil.isNotBlank(request.getUsername())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "验证码登录仅支持手机号或邮箱");
            }
            if (identify == null) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "手机号或邮箱不能为空");
            }

            VerifyCodeConst.CodeType codeType;
            if (isPhone) {
                if (!PhoneUtil.isPhone(identify)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
                }
                codeType = VerifyCodeConst.CodeType.PHONE;
            } else {
                if (!EmailUtil.isValidEmail(identify)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
                }
                codeType = VerifyCodeConst.CodeType.EMAIL;
            }

            String code = StrUtil.trim(request.getCode());
            if (StrUtil.isBlank(code)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入验证码");
            }
            if (!code.matches("\\d{" + VerifyCodeConst.CODE_LENGTH + "}")) {
                throw new BusinessException(ResultCode.PARAM_ERROR,
                        "请输入 " + VerifyCodeConst.CODE_LENGTH + " 位数字验证码");
            }
            verifyCode(codeType, identify, code);

            LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
            if (codeType == VerifyCodeConst.CodeType.PHONE) {
                queryWrapper.eq(UserEntity::getPhone, identify);
            } else {
                queryWrapper.eq(UserEntity::getEmail, identify);
            }
            UserEntity user = this.getOne(queryWrapper);
            if (user == null) {
                throw new BusinessException(ResultCode.UNAUTHORIZED, "账号不存在");
            }
            logUserId = user.getId();
            logUsername = user.getUsername();
            if (!Integer.valueOf(UserStatus.enabled.getCode()).equals(user.getStatus())) {
                throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用");
            }

            return completeLogin(user, maskedIdentify, clientIp, userAgent);
        } catch (BusinessException e) {
            writeLoginLog(logUserId, logUsername, maskedIdentify, clientIp, userAgent, 0, e.getMessage());
            throw e;
        }
    }

    /**
     * 校验 Redis 中的验证码：一次性使用，校验通过立即删除；连续错误达到上限后作废当前验证码。
     */
    private void verifyCode(VerifyCodeConst.CodeType type, String target, String inputCode) {
        String codeKey = VerifyCodeConst.CODE_KEY_PREFIX + type + ":" + target;
        String failKey = VerifyCodeConst.FAIL_KEY_PREFIX + type + ":" + target;
        String cachedCode = redisCache.get(codeKey);
        if (StrUtil.isBlank(cachedCode)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "验证码已过期");
        }
        if (!cachedCode.equals(inputCode)) {
            Long failCount = redisCache.increment(failKey, 1);
            if (failCount != null && failCount == 1L) {
                redisCache.expire(failKey, Duration.ofSeconds(VerifyCodeConst.CODE_TTL_SECONDS));
            }
            if (failCount != null && failCount >= VerifyCodeConst.MAX_VERIFY_ATTEMPTS) {
                redisCache.delete(codeKey);
                redisCache.delete(failKey);
                throw new BusinessException(ResultCode.UNAUTHORIZED, "验证码错误次数过多，请重新获取验证码");
            }
            throw new BusinessException(ResultCode.UNAUTHORIZED, "验证码错误");
        }
        Boolean removed = redisCache.delete(codeKey);
        if (!Boolean.TRUE.equals(removed)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "验证码错误或已过期");
        }
        redisCache.delete(failKey);
    }

    /**
     * 登录成功后的公共处理：更新登录信息、签发 Token、刷新权限缓存并写成功日志
     */
    private LoginUserVO completeLogin(UserEntity user, String maskedIdentify, String clientIp, String userAgent) {
        // 回写最后登录时间与 IP（供用户列表展示）
        UserEntity loginUpdate = new UserEntity();
        loginUpdate.setId(user.getId());
        loginUpdate.setLastLoginTime(LocalDateTime.now());
        loginUpdate.setLastLoginIp(clientIp);
        updateById(loginUpdate);
        user.setLastLoginTime(loginUpdate.getLastLoginTime());
        user.setLastLoginIp(clientIp);

        // Sa-Token 签发登录态，并把用户角色与权限刷新到 Redis 供各服务鉴权共享
        StpUtil.login(user.getId());
        userAuthCacheService.refresh(user.getId());
        List<String> roles = StpUtil.getRoleList();
        // SaSession 仅保留兼容信息，鉴权以 Redis 的 rbac:user:auth:{userId} 为准
        StpUtil.getSession().set(SaTokenConst.SESSION_USERNAME, user.getUsername());
        StpUtil.getSession().set(SaTokenConst.SESSION_ROLES, roles);
        writeLoginLog(user.getId(), user.getUsername(), maskedIdentify, clientIp, userAgent, 1, null);

        LoginUserVO loginUser = new LoginUserVO();
        loginUser.setId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setToken(StpUtil.getTokenValue());
        loginUser.setRoles(roles);
        loginUser.setPermissions(StpUtil.getPermissionList());
        return loginUser;
    }

    /**
     * 投递登录日志消息到 MQ（异步落库，失败不影响主流程，登录标识必须为脱敏值）
     */
    private void writeLoginLog(Integer userId, String username, String maskedIdentify,
                               String clientIp, String userAgent, int status, String failureReason) {
        LoginLogMessage message = new LoginLogMessage(
                UUID.randomUUID().toString(), userId, username, maskedIdentify,
                clientIp, userAgent, status, failureReason, System.currentTimeMillis());
        try {
            rabbitMqHelper.send(OperationLogConst.EXCHANGE, OperationLogConst.LOGIN_LOG_ROUTING_KEY,
                    message, message.getMessageId());
        } catch (Exception e) {
            log.warn("登录日志消息投递失败，已忽略：userId={}, ip={}, messageId={}",
                    userId, clientIp, message.getMessageId(), e);
        }
    }

    @Override
    public void logout(String token) {
        if (StrUtil.isNotBlank(token)) {
            StpUtil.logoutByTokenValue(token);
        } else {
            StpUtil.logout();
        }
    }


    @Override
    public void register(RegisterRequest request) {
        boolean flag = false;
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(request.getUsername())) {
            queryWrapper.eq(UserEntity::getUsername, request.getUsername());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getEmail())) {
            if (!EmailUtil.isValidEmail(request.getEmail())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
            }
            queryWrapper.eq(UserEntity::getEmail, request.getEmail());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getPhone())) {
            if (!PhoneUtil.isPhone(request.getPhone())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
            }
            queryWrapper.eq(UserEntity::getPhone, request.getPhone());
            flag = true;
        }
        if (!flag) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名、邮箱或手机号不能为空");
        }
        long count = this.count(queryWrapper);
        if (count > 0) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "用户已存在");
        }


        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);

        UserEntity userEntity = new UserEntity();
        userEntity.setUsername(request.getUsername());
        userEntity.setEmail(request.getEmail());
        userEntity.setPhone(request.getPhone());
        userEntity.setSalt(salt);
        userEntity.setStatus(UserStatus.enabled.getCode());
        userEntity.setPassword(encrypted);
        boolean save = save(userEntity);
        if (!save) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "用户注册失败");
        }
        // 注册用户默认绑定普通用户角色
        RoleEntity userRole =
                roleService.getOrInitRole(RoleCode.USER.getCode(), RoleCode.USER.getDescription(), "系统默认普通用户角色");
        userRoleService.assign(userEntity.getId(), Collections.singletonList(userRole.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO createAdmin(AdminCreateRequest request) {
        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }
        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, request.getUsername());
        if (exists(wrapper)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名已存在");
        }

        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);
        UserEntity admin = new UserEntity();
        admin.setUsername(request.getUsername());
        admin.setPassword(encrypted);
        admin.setSalt(salt);
        admin.setStatus(UserStatus.enabled.getCode());
        admin.setEmail(request.getEmail());
        admin.setPhone(request.getPhone());
        save(admin);

        // 绑定管理员角色（拥有系统全部权限）
        RoleEntity adminRole =
                roleService.getOrInitRole(RoleCode.ADMIN.getCode(), RoleCode.ADMIN.getDescription(), "系统默认管理员角色");
        userRoleService.assign(admin.getId(), Collections.singletonList(adminRole.getId()));

        return UserVO.of(admin.getId(), admin.getUsername(), admin.getStatus(),
                admin.getAvatarUrl(), admin.getEmail(), admin.getPhone(), admin.getCreateTime());
    }

    @Override
    public ProfileVO getProfile() {
        return toProfileVO(currentUserEntity());
    }

    @Override
    public ProfileVO updateProfile(ProfileUpdateRequest request) {
        UserEntity user = currentUserEntity();
        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }
        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }
        UserEntity update = new UserEntity();
        update.setId(user.getId());
        update.setEmail(request.getEmail());
        update.setPhone(request.getPhone());
        update.setAvatarUrl(request.getAvatarUrl());
        updateById(update);
        return toProfileVO(getById(user.getId()));
    }

    @Override
    public void changePassword(PasswordChangeRequest request) {
        UserEntity user = currentUserEntity();
        String oldHash = SecureUtil.sha256(request.getOldPassword() + user.getSalt());
        if (!oldHash.equals(user.getPassword())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "当前密码不正确");
        }
        if (request.getOldPassword().equals(request.getNewPassword())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新密码不能与当前密码相同");
        }
        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        UserEntity update = new UserEntity();
        update.setId(user.getId());
        update.setSalt(salt);
        update.setPassword(SecureUtil.sha256(request.getNewPassword() + salt));
        boolean updated = updateById(update);
        if (!updated) {
            StpUtil.logout(user.getId());
        }
    }

    private UserEntity currentUserEntity() {
        LoginUserVO current = LoginUserContext.getCurrentUser();
        if (current == null || current.getId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        UserEntity user = getById(current.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private ProfileVO toProfileVO(UserEntity user) {
        ProfileVO vo = new ProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setStatus(user.getStatus());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setCreateTime(user.getCreateTime());
        vo.setRoles(roleService.listRolesByUserId(user.getId()).stream()
                .map(RoleVO::getCode).collect(Collectors.toList()));
        vo.setPermissions(userPermissionService.listPermissionsByUserId(user.getId()).stream()
                .map(PermissionVO::getCode).collect(Collectors.toList()));
        return vo;
    }
}
