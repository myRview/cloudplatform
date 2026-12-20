package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.dto.PermissionCreateRequest;
import com.cloudplatform.backend.dto.PermissionUpdateRequest;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.vo.PermissionVO;

import java.util.List;

/**
 * 权限服务接口。
 */
public interface PermissionService extends IService<PermissionEntity> {

	/** 新增权限：校验权限标识唯一 */
	PermissionVO create(PermissionCreateRequest request);

	/** 更新权限：仅更新请求中非 null 的字段 */
	PermissionVO update(Integer id, PermissionUpdateRequest request);

	/** 删除权限，并级联移除用户权限关联 */
	void delete(Integer id);

	/** 按 ID 查询，不存在时抛业务异常 */
	PermissionVO getOrThrow(Integer id);

	/** 分页查询，支持按名称/标识模糊匹配与类型筛选 */
	IPage<PermissionVO> page(long current, long size, String keyword, Integer type);

	/** 查询全部权限 */
	List<PermissionVO> listAll();
}
