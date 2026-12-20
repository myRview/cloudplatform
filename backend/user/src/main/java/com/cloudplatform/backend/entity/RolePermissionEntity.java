package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色权限关联实体，对应表 c_role_permission。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_role_permission")
public class RolePermissionEntity extends BaseEntity {

	/** 角色 ID */
	private Integer roleId;

	/** 权限 ID */
	private Integer permissionId;
}
