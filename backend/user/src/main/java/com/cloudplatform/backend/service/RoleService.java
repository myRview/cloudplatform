package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.dto.RoleCreateRequest;
import com.cloudplatform.backend.dto.RoleUpdateRequest;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.vo.PermissionVO;
import com.cloudplatform.backend.vo.RoleVO;

import java.util.List;

/**
 * 角色服务接口。
 */
public interface RoleService extends IService<RoleEntity> {

	/** 新增角色：校验角色标识唯一 */
	RoleVO create(RoleCreateRequest request);

	/** 更新角色：仅更新请求中非 null 的字段，内置 ADMIN 角色不可禁用 */
	RoleVO update(Integer id, RoleUpdateRequest request);

	/** 删除角色，并级联清理用户角色与角色权限关联；内置角色不可删除 */
	void delete(Integer id);

	RoleVO getOrThrow(Integer id);

	/** 按角色标识查询，不存在返回 null */
	RoleEntity getByCode(String code);

	/** 查询或初始化内置角色（用于注册/建管理员时绑定） */
	RoleEntity getOrInitRole(String code, String name, String description);

	IPage<RoleVO> page(long current, long size, String keyword);

	List<RoleVO> listAll();

	/** 查询用户拥有的角色列表 */
	List<RoleVO> listRolesByUserId(Integer userId);

	/** 判断用户是否拥有指定角色标识 */
	boolean hasRole(Integer userId, String roleCode);

	/** 基于当前请求上下文判断角色 */
	boolean hasRole(String roleCode);

	/** 查询角色已配置的权限列表 */
	List<PermissionVO> listPermissionsByRoleId(Integer roleId);

	/** 全量配置角色权限 */
	void assignPermissions(Integer roleId, List<Integer> permissionIds);
}
