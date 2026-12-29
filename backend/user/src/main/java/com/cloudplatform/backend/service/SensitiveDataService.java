package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.vo.SensitiveAccessLogVO;
import com.cloudplatform.backend.vo.SensitivePlainVO;

/**
 * 敏感信息明文查看与留痕服务。
 */
public interface SensitiveDataService {

    /** 查看指定用户的手机号/邮箱明文，并写入审计留痕 */
    SensitivePlainVO getPlain(Integer targetUserId);

    /** 分页查询明文访问留痕记录 */
    IPage<SensitiveAccessLogVO> pageAccessLogs(Integer targetUserId, Integer operatorId,
                                               long current, long size);
}
