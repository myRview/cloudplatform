package com.cloudplatform.backend.factory;

import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.service.ModelChatService;
import dev.langchain4j.model.openai.OpenAiImageModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 按前端传入的 modelName / temperature 解析对应的同步对话服务。
 * 未指定 modelName 时返回默认模型实例；相同组合复用已装配实例，避免每轮请求重建。
 */
@Component
public class ModelChatServiceRegistry {

    private static final int MAX_CACHED_MODELS = 32;

    private final ConcurrentHashMap<String, ModelChatService> cache = new ConcurrentHashMap<>();

    @Autowired
    private CustomModelFactory customModelFactory;

    public ModelChatService resolve(String modelName, Double temperature) {

        if (temperature != null && (temperature < 0 || temperature >= 2)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "temperature 必须在 [0,2) 之间");
        }
        if (StrUtil.isBlank(modelName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "modelName 不能为空");
        }
        ModelEnum enumByCode = ModelEnum.getEnumByCode(modelName);
        if (enumByCode == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "暂不支持该模型调用");
        }
        String name = modelName.trim();
        Double effectiveTemperature = enumByCode.isTemperatureSupported() ? temperature : null;
        String key = name + "@" + (effectiveTemperature == null ? "default" : effectiveTemperature);
        if (cache.size() >= MAX_CACHED_MODELS) {
            cache.clear();
        }
        return cache.computeIfAbsent(key, ignored -> customModelFactory.createModelChatService(name, effectiveTemperature));
    }


    public OpenAiImageModel getImageModel(String modelName) {
        ModelEnum enumByCode = ModelEnum.getEnumByCode(modelName);
        if (enumByCode == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "暂不支持该模型调用");
        }
        return customModelFactory.imageModel(modelName);
    }
}
