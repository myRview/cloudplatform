package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 权限实体，对应表 c_permission。
 *
 * <p>id / createTime / updateTime 由 {@link BaseEntity} 统一提供。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_permission")
public class PermissionEntity extends BaseEntity {

	/** 权限名称 */
	private String name;

	/** 权限标识，如 system:user:list */
	private String code;

	/** 权限类型：1-菜单，2-按钮，3-接口 */
	private Integer type;

	/** 父级 ID，0 表示顶级 */
	private Integer parentId;

	/** 资源路径 / 前端路由 */
	private String path;

	/** 权限描述 */
	private String description;

	/** 状态：1-启用，0-禁用 */
	private Integer status;
}
