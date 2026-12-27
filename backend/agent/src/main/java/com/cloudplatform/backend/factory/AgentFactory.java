//package com.cloudplatform.backend.factory;
//
//import com.cloudplatform.backend.memory.MysqlChatMemoryStore;
//import com.cloudplatform.backend.service.AgentService;
//import com.cloudplatform.backend.tools.ImageGenerateTool;
//import dev.langchain4j.data.segment.TextSegment;
//import dev.langchain4j.memory.chat.MessageWindowChatMemory;
//import dev.langchain4j.model.chat.ChatModel;
//import dev.langchain4j.model.chat.StreamingChatModel;
//import dev.langchain4j.model.embedding.EmbeddingModel;
//import dev.langchain4j.service.AiServices;
//import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
//import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
//import dev.langchain4j.store.embedding.EmbeddingStore;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//@Deprecated
//@Configuration
//public class AgentFactory {
//    @Autowired
//    private ChatModel chatModel;
//
//    @Autowired
//    private EmbeddingModel embeddingModel;
//
//    @Autowired
//    private EmbeddingStore<TextSegment> embeddingStore;
//
//    @Autowired
//    private MysqlChatMemoryStore mysqlChatMemoryStore;
//    //    @Autowired
////    private McpToolProvider mcpToolProvider;
//    @Autowired
//    private StreamingChatModel streamingChatModel;
//    @Autowired
//    private ImageGenerateTool imageGenerateTool;
//
//    @Bean
//    public AgentService createAgentService() {
//        return AiServices.builder(AgentService.class)
//                .chatModel(chatModel)
//                .streamingChatModel(streamingChatModel)
//                // 按 sessionId 隔离：每个会话创建独立的窗口记忆，底层持久化到 MySQL
//                .chatMemoryProvider(sessionId -> MessageWindowChatMemory.builder()
//                        .id(sessionId)
//                        .maxMessages(10)
//                        .chatMemoryStore(mysqlChatMemoryStore)
//                        .build())
//                //内容检索
////                .contentRetriever(contentRetriever())
//                .tools(imageGenerateTool)
//                // 参数错误：让 LLM 看到错误信息并自行修正
//                .toolArgumentsErrorHandler(ToolArgumentsErrorHandler.sendExceptionMessageToLlm())
//                // 执行错误：只有实现了 ToolErrorVisibleToLlm 的异常才会传给 LLM，其余直接失败
//                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocationUnlessVisibleToLlm())
////                .toolProvider(mcpToolProvider)
//                .build();
//    }
//
//
//    /**
//     * 创建并配置内容检索器 (ContentRetriever)。
//     * <p>
//     * 该方法负责从本地文件系统加载文档，将文档按段落进行切割，
//     * 并通过向量模型将文档片段转换为向量后存入向量存储中。
//     * 最终构建并返回一个基于向量存储的内容检索器，用于在对话中提供相关上下文。
//     *
//     * @return
//     * @return 配置好的 ContentRetriever 实例
//     */
///*    @Bean
//    public ContentRetriever contentRetriever() {
//
//        //加载文档
//        List<Document> documents = FileSystemDocumentLoader.loadDocuments("src/main/resources/doc");
//
//        //文档切割
//        DocumentByParagraphSplitter splitter = new DocumentByParagraphSplitter(500, 100);
//        //文档加载器将文档加载到向量模型
//        EmbeddingStoreIngestor ingestor = EmbeddingStoreIngestor.builder()
//                .documentSplitter(splitter)
//                .textSegmentTransformer(textSegment ->
//                        TextSegment.from(textSegment.metadata().getString("file_name") + "\n" + textSegment.text(), textSegment.metadata()))
//                .embeddingModel(embeddingModel)
//                .embeddingStore(embeddingStore)
//                .build();
//
//        //加载文档
//        ingestor.ingest(documents);
//
//        EmbeddingStoreContentRetriever retriever = EmbeddingStoreContentRetriever.builder()
//                .embeddingStore(embeddingStore)
//                .embeddingModel(embeddingModel)
//                .maxResults(5)
//                .minScore(0.5)
//                .build();
//        return retriever;
//    }*/
//}
