package com.cloudplatform.backend.controller;

import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.dto.SendVerifyCodeRequest;
import com.cloudplatform.backend.service.VerifyCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "验证码", description = "短信/邮箱验证码发送")
@RestController
@RequestMapping
public class VerifyCodeController {

    @Autowired
    private VerifyCodeService verifyCodeService;

    @PostMapping("/send/code")
    @Operation(summary = "发送验证码", description = "异步投递 MQ，由消费端生成验证码写入 Redis，有效期 5 分钟，同一目标 60 秒内仅可发送一次")
    public Result<Void> send(@Valid @RequestBody SendVerifyCodeRequest request) {
        verifyCodeService.sendCode(request);
        return Result.ok(null);
    }
}
