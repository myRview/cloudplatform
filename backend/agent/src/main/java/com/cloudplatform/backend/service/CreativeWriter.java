//package com.cloudplatform.backend.service;
//
//import dev.langchain4j.agentic.Agent;
//import dev.langchain4j.service.UserMessage;
//import dev.langchain4j.service.V;
//
///**
// * Agentic 系统 测试
// * 创意写作代理接口。
// * 根据给定的主题，利用大语言模型生成一段不超过3句话的创意故事草稿。
// */
//public interface CreativeWriter {
//
//    @UserMessage("""
//            You are a creative writer.
//            Generate a draft of a story no more than
//            3 sentences long around the given topic.
//            Return only the story and nothing else.
//            The topic is {{topic}}.
//            """)
//    @Agent(outputKey = "story", description = "Generates a story based on the given topic")
//    String generateStory(@V("topic") String topic);
//}