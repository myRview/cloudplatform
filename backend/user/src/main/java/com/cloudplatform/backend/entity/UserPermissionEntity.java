package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户权限关联实体，对应表 c_user_permission。
 *
 * <p>id / createTime / updateTime 由 {@link BaseEntity} 统一提供。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_user_permission")
public class UserPermissionEntity extends BaseEntity {

	/** 用户 ID */
	private Integer userId;

	/** 权限 ID */
	private Integer permissionId;
}
