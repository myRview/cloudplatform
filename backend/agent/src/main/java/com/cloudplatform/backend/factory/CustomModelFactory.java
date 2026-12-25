package com.cloudplatform.backend.factory;

import com.cloudplatform.backend.config.CustomModelConfig;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.memory.MysqlChatMemoryStore;
import com.cloudplatform.backend.service.ModelChatService;
import com.cloudplatform.backend.tools.ImageGenerateTool;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.service.AiServices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class CustomModelFactory {

    @Autowired
    private CustomModelConfig customModelConfig;

    @Autowired
    private MysqlChatMemoryStore mysqlChatMemoryStore;
    @Autowired
    private ImageGenerateTool imageGenerateTool;


    public ModelChatService createModelChatService(String modelName, Double temperature) {
        ModelEnum modelEnum = ModelEnum.getEnumByCode(modelName);
        Double effectiveTemperature = modelEnum != null && modelEnum.isTemperatureSupported()
                ? temperature : null;
        return AiServices.builder(ModelChatService.class)
                .chatModel(createModel(modelName, effectiveTemperature))
                .streamingChatModel(createStreamingModel(modelName, effectiveTemperature))
                .chatMemoryProvider(sessionId -> MessageWindowChatMemory.builder()
                        .id(sessionId)
                        .maxMessages(10)
                        .chatMemoryStore(mysqlChatMemoryStore)
                        .build())
//                .tools(imageGenerateTool)
                .build();
    }

    private ChatModel createModel(String modelName, Double temperature) {
        OpenAiChatModel.OpenAiChatModelBuilder builder = OpenAiChatModel.builder()
                .baseUrl(customModelConfig.getApiUrl())
                .apiKey(customModelConfig.getApiKey())
                .modelName(modelName)
                //开启结构化输出
//                .supportedCapabilities(RESPONSE_FORMAT_JSON_SCHEMA)
//                .strictJsonSchema(true)
                ;
        if (temperature != null) {
            builder.temperature(temperature);
        }
        return builder.build();
    }

    private StreamingChatModel createStreamingModel(String modelName, Double temperature) {
        OpenAiStreamingChatModel.OpenAiStreamingChatModelBuilder builder = OpenAiStreamingChatModel.builder()
                .baseUrl(customModelConfig.getApiUrl())
                .apiKey(customModelConfig.getApiKey())
                .modelName(modelName);
        if (temperature != null) {
            builder.temperature(temperature);
        }
        return builder.build();
    }


}
