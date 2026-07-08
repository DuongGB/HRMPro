package com.hrmpro.module.recruitment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.recruitment.dto.GenerateJdRequest;
import com.hrmpro.module.recruitment.dto.GeneratedJdDto;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecruitmentAiService {

    private static final String REQUEST_TYPE = "JD_GENERATOR";
    private static final String FEATURE_NAME = "jd-generator";
    private static final Set<String> ALLOWED_ROLES = Set.of("RECRUITER");
    private static final int MAX_EXAMPLES = 3;

    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final JobPostingRepository jobPostingRepository;
    private final ObjectMapper objectMapper;

    public GeneratedJdDto generateJobDescription(GenerateJdRequest request, Long requesterEmployeeId, String requesterRole) {
        validateRequest(request);

        AiGenerationRequest aiRequest = AiGenerationRequest.builder()
                .type(REQUEST_TYPE)
                .featureName(FEATURE_NAME)
                .prompt(buildPrompt(request))
                .requesterEmployeeId(requesterEmployeeId)
                .requesterRole(requesterRole)
                .allowedRoles(ALLOWED_ROLES)
                .metadata(Map.of(
                        "title", request.title().trim(),
                        "departmentName", request.departmentName().trim(),
                        "positionName", safeValue(request.positionName()),
                        "salaryRange", safeValue(request.salaryRange()),
                        "headcount", request.headcount() == null ? 1 : request.headcount()
                ))
                .build();

        try {
            AiGenerationResult result = aiPromptService.generate(aiRequest);
            return parseStructuredResult(result.content());
        } catch (AppException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new AppException("Không thể tạo mô tả công việc bằng AI", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void validateRequest(GenerateJdRequest request) {
        if (request == null) {
            throw new AppException("Yêu cầu tạo mô tả công việc không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        if (isBlank(request.title())) {
            throw new AppException("Tiêu đề công việc không được để trống", HttpStatus.BAD_REQUEST);
        }
        if (isBlank(request.departmentName())) {
            throw new AppException("Phòng ban không được để trống", HttpStatus.BAD_REQUEST);
        }
    }

    private String buildPrompt(GenerateJdRequest request) {
        String examples = loadMaskedPreviousExamples();
        StringBuilder prompt = new StringBuilder();
        prompt.append("Bạn là chuyên gia tuyển dụng cho hệ thống HRMPro. ")
                .append("Hãy tạo nội dung JD bằng tiếng Việt, rõ ràng, chuyên nghiệp và có thể chỉnh sửa. ")
                .append("Chỉ trả về JSON hợp lệ với các key: description, requirements, suggestedTags.\n\n")
                .append("Thông tin cần tạo:\n")
                .append("- Tiêu đề: ").append(request.title().trim()).append('\n')
                .append("- Phòng ban: ").append(request.departmentName().trim()).append('\n')
                .append("- Vị trí: ").append(displayValue(request.positionName())).append('\n')
                .append("- Khoảng lương: ").append(displayValue(request.salaryRange())).append('\n')
                .append("- Số lượng tuyển: ").append(request.headcount() == null ? 1 : request.headcount()).append("\n\n")
                .append("Ví dụ JD nội bộ đã ẩn dữ liệu nhạy cảm, chỉ dùng tham khảo văn phong:\n")
                .append(examples.isBlank() ? "- Không có ví dụ phù hợp." : examples);
        return prompt.toString();
    }

    private String loadMaskedPreviousExamples() {
        return jobPostingRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(job -> !isBlank(job.getDescription()) || !isBlank(job.getRequirements()))
                .limit(MAX_EXAMPLES)
                .map(this::toMaskedExample)
                .filter(example -> !isBlank(example))
                .collect(Collectors.joining("\n\n"));
    }

    private String toMaskedExample(JobPosting job) {
        String rawExample = String.format(
                "Tin: %s%nMô tả: %s%nYêu cầu: %s",
                safeValue(job.getTitle()),
                safeValue(job.getDescription()),
                safeValue(job.getRequirements())
        );
        return maskingService.maskSensitiveText(rawExample);
    }

    private GeneratedJdDto parseStructuredResult(String content) {
        try {
            GeneratedJdDto dto = objectMapper.readValue(extractJsonObject(content), GeneratedJdDto.class);
            if (isBlank(dto.description()) || isBlank(dto.requirements())) {
                throw new AppException("AI trả về JD không đúng định dạng", HttpStatus.BAD_GATEWAY);
            }
            return new GeneratedJdDto(dto.description(), dto.requirements(), dto.suggestedTags());
        } catch (JsonProcessingException ex) {
            throw new AppException("AI trả về JD không đúng định dạng", HttpStatus.BAD_GATEWAY);
        }
    }

    private String extractJsonObject(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        int firstBrace = trimmed.indexOf('{');
        int lastBrace = trimmed.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1);
        }
        return trimmed;
    }

    private String displayValue(String value) {
        return isBlank(value) ? "Chưa cung cấp" : value.trim();
    }

    private String safeValue(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
