package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色实体，对应表 c_role。
 *
 * <p>id / createTime / updateTime 由 {@link BaseEntity} 统一提供。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_role")
public class RoleEntity extends BaseEntity {

	/** 角色名称 */
	private String name;

	/** 角色标识，如 ADMIN、USER */
	private String code;

	/** 角色描述 */
	private String description;

	/** 状态：1-启用，0-禁用 */
	private Integer status;
}
