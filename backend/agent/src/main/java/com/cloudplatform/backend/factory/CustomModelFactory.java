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
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class CustomModelFactory {

    @Autowired
    private CustomModelConfig customModelConfig;

    @Autowired
    private MysqlChatMemoryStore mysqlChatMemoryStore;
    @Autowired
    private ImageGenerateTool imageGenerateTool;
    @Autowired
    private PgVectorEmbeddingStore pgSqlVectorEmbeddingStore;
//    @Autowired
//    private EmbeddingModel embeddingModel;

/*    @PostConstruct
    public void init() {
        String docDir = "D:/project/cloudplatform/backend/agent/src/main/resources/doc";
        if (!StringUtils.hasText(docDir)) {
            return;
        }
        Path path = Paths.get(docDir);
        if (!Files.isDirectory(path)) {
            log.warn("向量文档目录不存在，跳过入库：{}", docDir);
            return;
        }
        try {
//            List<Document> documents = FileSystemDocumentLoader.loadDocuments(path);
            List<Document> documents = ClassPathDocumentLoader.loadDocuments("doc", new TextDocumentParser());
            if (!documents.isEmpty()) {
                DocumentByParagraphSplitter splitter = new DocumentByParagraphSplitter(500, 100);
//                EmbeddingStoreIngestor.builder()
//                        .documentSplitter(splitter)
//                        .textSegmentTransformer(textSegment -> TextSegment.from(textSegment.metadata().getString("file_name") + "\n" + textSegment.text(), textSegment.metadata()))
//                        .build()
//                        .ingest(documents, pgSqlVectorEmbeddingStore);
                IngestionResult ingest = EmbeddingStoreIngestor.ingest(documents, pgSqlVectorEmbeddingStore);
                TokenUsage tokenUsage = ingest.tokenUsage();
                Integer inputToken = tokenUsage.inputTokenCount();
                Integer outputToken = tokenUsage.outputTokenCount();
                Integer totalToken = tokenUsage.totalTokenCount();
                log.info("向量文档入库完成，数量：{},inputToken:{},outputToken:{},totalToken:{}", documents.size(),inputToken,outputToken,totalToken);
            }
        } catch (Exception e) {
            log.warn("向量文档入库失败，跳过（不影响普通对话）：{}", e.getMessage());
        }

    }*/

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
                .tools(imageGenerateTool)
                .build();
    }

    private ChatModel createModel(String modelName, Double temperature) {
        OpenAiChatModel.OpenAiChatModelBuilder builder = OpenAiChatModel.builder()
                .baseUrl(customModelConfig.getApiUrl())
                .apiKey(customModelConfig.getApiKey())
                .modelName(modelName)
                .logRequests(customModelConfig.isRequestLog())
                .logResponses(customModelConfig.isResponseLog())
//                //开启结构化输出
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
                .modelName(modelName)
                .logRequests(customModelConfig.isRequestLog())
                .logResponses(customModelConfig.isResponseLog());
        if (temperature != null) {
            builder.temperature(temperature);
        }
        return builder.build();
    }


    public OpenAiImageModel imageModel(String modelName) {
        OpenAiImageModel imageModel = OpenAiImageModel.builder()
                .apiKey(customModelConfig.getApiKey())
                .baseUrl(customModelConfig.getImageSDKUrl())
                .modelName(modelName)
                .quality("low")
                .logRequests(customModelConfig.isRequestLog())
                .logResponses(customModelConfig.isResponseLog())
                .build();
        return imageModel;
    }
}
