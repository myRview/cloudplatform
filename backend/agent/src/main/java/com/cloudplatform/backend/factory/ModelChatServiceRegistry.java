package com.cloudplatform.backend.factory;

import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.service.ModelChatService;
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.output.TokenUsage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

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
        ModelEnum enumByCode = validate(modelName, temperature);
        String name = modelName.trim();
        Double effectiveTemperature = enumByCode.isTemperatureSupported() ? temperature : null;
        String key = name + "@" + (effectiveTemperature == null ? "default" : effectiveTemperature);
        if (cache.size() >= MAX_CACHED_MODELS) {
            cache.clear();
        }
        return cache.computeIfAbsent(key, ignored -> customModelFactory.createModelChatService(name, effectiveTemperature));
    }

    /**
     * 为单次对话请求装配带 token 用量监听器的模型服务。
     * <p>监听器与本次请求绑定，避免缓存实例上的监听器被并发请求串用。
     */
    public ModelChatService resolveWithUsageListener(String modelName, Double temperature,
                                                     Consumer<TokenUsage> onTokenUsage) {
        ModelEnum enumByCode = validate(modelName, temperature);
        String name = modelName.trim();
        Double effectiveTemperature = enumByCode.isTemperatureSupported() ? temperature : null;
        return customModelFactory.createModelChatService(name, effectiveTemperature, onTokenUsage);
    }

    private ModelEnum validate(String modelName, Double temperature) {
        if (temperature != null && (temperature < 0 || temperature >= 2)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "temperature 必须在 [0,2) 之间");
        }
        if (StrUtil.isBlank(modelName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "modelName 不能为空");
        }
        ModelEnum enumByCode = ModelEnum.getEnumByCode(modelName.trim());
        if (enumByCode == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "暂不支持该模型调用");
        }
        return enumByCode;
    }


    public OpenAiImageModel getImageModel(String modelName) {
        ModelEnum enumByCode = ModelEnum.getEnumByCode(modelName);
        if (enumByCode == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "暂不支持该模型调用");
        }
        return customModelFactory.imageModel(modelName);
    }
}
