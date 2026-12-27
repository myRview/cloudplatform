package com.cloudplatform.backend.enums;

import lombok.Getter;

@Getter
public enum ModelEnum {
    QWEN4_MAX("qwen4-max", "qwen4-max", true),
    GLM_5_4("glm-5.4", "glm-5.4", true),
    KIMI_K3_1_PRO("kimi-k3.1-pro", "kimi-k3.1-pro", false),
    DEEPSEEK_V4_1_FLASH_1017("deepseek-v4.1-flash-1017", "deepseek-v4.1-flash-1017", true),
    //qwen-image-2.1-pro 
    QWEN_IMAGE_2_1_PRO("qwen-image-2.1-pro", "qwen-image-2.1-pro", false),
//    qwen-image-2.1-turbo  
    QWEN_IMAGE_2_1_TURBO("qwen-image-2.1-turbo", "qwen-image-2.1-turbo", false),
    ;

    private final String modeCode;
    private final String modelName;
    /** 模型是否支持自定义 temperature 参数 */
    private final boolean temperatureSupported;

    ModelEnum(String modeCode, String modelName, boolean temperatureSupported) {
        this.modeCode = modeCode;
        this.modelName = modelName;
        this.temperatureSupported = temperatureSupported;
    }

    public static ModelEnum getEnumByCode(String code) {
        for (ModelEnum value : ModelEnum.values()) {
            if (value.getModeCode().equals(code)) {
                return value;
            }
        }
        return null;
    }
}
