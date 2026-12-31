package com.cloudplatform.backend.factory;

import com.cloudplatform.backend.config.CustomModelConfig;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.memory.MysqlChatMemoryStore;
import com.cloudplatform.backend.service.ModelChatService;
import com.cloudplatform.backend.tools.ImageGenerateTool;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.model.output.TokenUsage;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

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
        return createModelChatService(modelName, temperature, null);
    }

    /**
     * @param onTokenUsage 本次请求独立的 token 用量回调（仅流式/同步响应完成时触发一次）
     */
    public ModelChatService createModelChatService(String modelName, Double temperature,
                                                   Consumer<TokenUsage> onTokenUsage) {
        ModelEnum modelEnum = ModelEnum.getEnumByCode(modelName);
        Double effectiveTemperature = modelEnum != null && modelEnum.isTemperatureSupported()
                ? temperature : null;
        ChatModelListener listener = onTokenUsage == null ? null : new ChatModelListener() {
            @Override
            public void onResponse(ChatModelResponseContext context) {
                TokenUsage usage = context.chatResponse() == null ? null : context.chatResponse().tokenUsage();
                if (usage != null) {
                    onTokenUsage.accept(usage);
                }
            }
        };
        return AiServices.builder(ModelChatService.class)
                .chatModel(createModel(modelName, effectiveTemperature, listener))
                .streamingChatModel(createStreamingModel(modelName, effectiveTemperature, listener))
                .chatMemoryProvider(sessionId -> MessageWindowChatMemory.builder()
                        .id(sessionId)
                        .maxMessages(10)
                        .chatMemoryStore(mysqlChatMemoryStore)
                        .build())
                // 关键：RAG 检索内容只注入发送给 LLM 的临时消息，ChatMemory 仅持久化用户原始输入
                .storeRetrievedContentInChatMemory(false)
                .contentRetriever(createContentRetriever())
                .tools(imageGenerateTool)
                // 参数错误：让 LLM 看到错误信息并自行修正
                .toolArgumentsErrorHandler(ToolArgumentsErrorHandler.sendExceptionMessageToLlm())
                // 执行错误：只有实现了 ToolErrorVisibleToLlm 的异常才会传给 LLM，其余直接失败
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm())
                .build();
    }


    private ChatModel createModel(String modelName, Double temperature, ChatModelListener listener) {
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
        if (listener != null) {
            builder.listeners(listener);
        }
        return builder.build();
    }

    private StreamingChatModel createStreamingModel(String modelName, Double temperature, ChatModelListener listener) {
        OpenAiStreamingChatModel.OpenAiStreamingChatModelBuilder builder = OpenAiStreamingChatModel.builder()
                .baseUrl(customModelConfig.getApiUrl())
                .apiKey(customModelConfig.getApiKey())
                .modelName(modelName)
                .logRequests(customModelConfig.isRequestLog())
                .logResponses(customModelConfig.isResponseLog());
        if (temperature != null) {
            builder.temperature(temperature);
        }
        if (listener != null) {
            builder.listeners(listener);
        }
        return builder.build();
    }

    /**
     * 创建内容检索器
     *
     * @return
     */
    private ContentRetriever createContentRetriever() {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingStore(pgSqlVectorEmbeddingStore)
                .minScore(0.8)
                .maxResults(5)
                .build();
    }


    public OpenAiImageModel imageModel(String modelName) {
        return OpenAiImageModel.builder()
                .apiKey(customModelConfig.getApiKey())
                .baseUrl(customModelConfig.getImageSDKUrl())
                .modelName(modelName)
                .quality("low")
                .logRequests(customModelConfig.isRequestLog())
                .logResponses(customModelConfig.isResponseLog())
                .build();
    }
}
