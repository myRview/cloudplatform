package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.entity.UserPermissionEntity;
import com.cloudplatform.backend.vo.PermissionVO;

import java.util.List;

/**
 * 用户权限关联服务接口。
 */
public interface UserPermissionService extends IService<UserPermissionEntity> {

	/** 全量分配权限：先清空再写入，传空列表表示清空 */
	void assign(Integer userId, List<Integer> permissionIds);

	/** 撤销用户的单个权限 */
	void revoke(Integer userId, Integer permissionId);

	/** 清空用户的全部权限 */
	void clear(Integer userId);

	/** 查询用户拥有的权限列表（仅启用状态） */
	List<PermissionVO> listPermissionsByUserId(Integer userId);

	/** 判断用户是否拥有指定权限标识（仅启用状态） */
	boolean hasPermission(Integer userId, String code);

	/** 基于当前请求上下文的登录用户判断权限 */
	boolean hasPermission(String code);
}
