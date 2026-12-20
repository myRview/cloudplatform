package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.entity.UserRoleEntity;

import java.util.List;

/**
 * 用户角色关联服务接口。
 */
public interface UserRoleService extends IService<UserRoleEntity> {

	/** 全量分配角色：先清空再写入，传空列表表示清空 */
	void assign(Integer userId, List<Integer> roleIds);

	/** 清空用户全部角色 */
	void clear(Integer userId);

	/** 查询用户已关联的角色 ID */
	List<Integer> listRoleIdsByUserId(Integer userId);
}
