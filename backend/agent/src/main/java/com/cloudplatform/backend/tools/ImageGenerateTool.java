package com.cloudplatform.backend.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Slf4j
@Component
public class ImageGenerateTool {

    @Value("${aliyun.imageModelUrl}")
    private String baseUrl;

    @Value("${aliyun.apiKey}")
    private String apiKey;
    @Value("${aliyun.imageModelName}")
    private String model;

    @Tool(name = "ImageGenerateTool", description = """
            Generate an image from a text prompt using Aliyun DashScope's qwen-image-3.0-pro model,
            download the generated image to the local filesystem, and return its absolute local file path.
            Use this tool whenever the user asks to create, draw, illustrate, or visualize an image
            from a written description. Accepts a detailed prompt describing the subject, composition,
            style, lighting, and colors.
            """)
    public String generateImage(@P(value = """
            A detailed text description of the image to generate, including the subject,
            composition, pose, background, lighting, color palette, and artistic style.
            """) String message) {

        if (StrUtil.isBlank(message)) {
            return "Image generation failed: the prompt must not be empty.";
        }


        String authorization = StrUtil.startWithIgnoreCase(apiKey, "Bearer ")
                ? apiKey
                : "Bearer " + apiKey;

        JSONArray content = new JSONArray();
        content.add(new JSONObject().set("text", message.trim()));

        JSONObject userMessage = new JSONObject();
        userMessage.set("role", "user");
        userMessage.set("content", content);

        JSONArray messages = new JSONArray();
        messages.add(userMessage);

        JSONObject input = new JSONObject();
        input.set("messages", messages);

        JSONObject parameters = new JSONObject();
        parameters.set("prompt_extend", true);
        parameters.set("watermark", false);
        parameters.set("size", "1024*1024");

        JSONObject requestBody = new JSONObject();
        requestBody.set("model", model);
        requestBody.set("input", input);
        requestBody.set("parameters", parameters);

        log.warn("Image generation request: {}", requestBody);

        try {
            HttpResponse response = HttpUtil.createPost(baseUrl)
                    .header("Content-Type", "application/json")
                    .header("Authorization", authorization)
                    .body(JSONUtil.toJsonStr(requestBody))
                    .timeout(120_000)
                    .execute();

            String responseBody = response.body();
            log.warn("Image generation response: {}", responseBody);
            if (!response.isOk()) {
                log.error("Image generation API returned HTTP {}: {}", response.getStatus(), responseBody);
                return "Image generation failed (HTTP " + response.getStatus() + "): " + responseBody;
            }
            return "Image generation failed: the response contained no image URL or base64 data. Response: " + responseBody;
        } catch (Exception e) {
            log.error("Failed to call the image generation API", e);
            return "Image generation failed: " + e.getMessage();
        }
    }
}