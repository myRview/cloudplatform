package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户角色关联实体，对应表 c_user_role。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_user_role")
public class UserRoleEntity extends BaseEntity {

	/** 用户 ID */
	private Integer userId;

	/** 角色 ID */
	private Integer roleId;
}
