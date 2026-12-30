package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 指定月份每日 token 消耗统计。
 */
@Data
@Schema(description = "指定月份每日 token 消耗统计")
public class ChatDailyUsageVO {

    @Schema(description = "统计月份，格式 yyyy-MM")
    private String month;

    @Schema(description = "当月总消耗 token 数")
    private long totalTokens;

    @Schema(description = "当月输入 token 数")
    private long inputTokens;

    @Schema(description = "当月输出 token 数")
    private long outputTokens;

    @Schema(description = "当月问答次数")
    private long requests;

    @Schema(description = "当月每日消耗（含无消耗的日期，按日期升序）")
    private List<DayUsage> days;

    @Data
    @Schema(description = "单日 token 消耗")
    public static class DayUsage {

        @Schema(description = "日期，格式 yyyy-MM-dd")
        private String date;

        @Schema(description = "当月第几天，1-31")
        private int day;

        @Schema(description = "当日总消耗 token 数")
        private long totalTokens;

        @Schema(description = "当日输入 token 数")
        private long inputTokens;

        @Schema(description = "当日输出 token 数")
        private long outputTokens;

        @Schema(description = "当日问答次数")
        private long requests;

        public static DayUsage of(String date, int day) {
            DayUsage usage = new DayUsage();
            usage.setDate(date);
            usage.setDay(day);
            return usage;
        }
    }
}
