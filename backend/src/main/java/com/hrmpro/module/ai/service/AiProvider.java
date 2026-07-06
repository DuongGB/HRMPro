package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;

public interface AiProvider {

    AiGenerationResult generate(AiGenerationRequest request);
}
