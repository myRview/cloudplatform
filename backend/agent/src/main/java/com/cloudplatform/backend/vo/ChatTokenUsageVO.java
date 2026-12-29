package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单轮问答 token 用量（SSE 末尾事件与列表返回共用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatTokenUsageVO {

    @Schema(description = "模型名称")
    private String modelName;

    @Schema(description = "输入 token 数，模型未返回时为 null")
    private Integer inputTokens;

    @Schema(description = "输出 token 数，模型未返回时为 null")
    private Integer outputTokens;

    @Schema(description = "总 token 数，模型未返回时为 null")
    private Integer totalTokens;

    @Schema(description = "耗时（毫秒）")
    private Integer latencyMs;

    public static ChatTokenUsageVO of(String modelName, Integer inputTokens, Integer outputTokens,
                                      Integer totalTokens, Integer latencyMs) {
        return new ChatTokenUsageVO(modelName, inputTokens, outputTokens, totalTokens, latencyMs);
    }
}
