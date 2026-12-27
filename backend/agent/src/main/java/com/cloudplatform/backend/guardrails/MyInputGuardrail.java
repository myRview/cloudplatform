package com.cloudplatform.backend.guardrails;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailResult;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MyInputGuardrail implements InputGuardrail {



    @Override
    public InputGuardrailResult validate(UserMessage userMessage) {
        if (userMessage.singleText().contains("不合法输入")) {
            log.error("用户输入不合法，用户输入：{}", userMessage.singleText());
            return failure("用户输入不合法");
        }
        return success();
    }
}
