package com.cloudplatform.backend.dto;

import lombok.Data;

@Data
public class AgentChatRequest {


    private String sessionId;

    private String title;

    private String message;

    private String model;

    private Double temperature;

}
