package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 当前用户的 token 消耗汇总统计，便于后续按模型、按时间做用量分析。
 */
@Data
public class ChatUsageStatsVO {

    @Schema(description = "问答总次数")
    private long totalRequests = 0;

    @Schema(description = "模型返回了用量的次数")
    private long usageReportedCount = 0;

    @Schema(description = "累计输入 token")
    private long totalInputTokens = 0;

    @Schema(description = "累计输出 token")
    private long totalOutputTokens = 0;

    @Schema(description = "累计总 token")
    private long totalTokens = 0;

    @Schema(description = "按模型分组的用量")
    private List<ModelUsage> byModel = new ArrayList<>();

    @Data
    public static class ModelUsage {
        private String modelName;
        private long requests;
        private long inputTokens;
        private long outputTokens;
        private long totalTokens;
    }
}
