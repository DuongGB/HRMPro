package com.hrmpro.module.recruitment.controller;

import com.hrmpro.config.TestSecurityConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.config.SecurityConfig;
import com.hrmpro.config.HrmSecurityEvaluator;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.auth.entity.UserPrincipal;
import com.hrmpro.module.recruitment.dto.ApplicationDto;
import com.hrmpro.module.recruitment.dto.GenerateJdRequest;
import com.hrmpro.module.recruitment.dto.GeneratedJdDto;
import com.hrmpro.module.recruitment.dto.InterviewDto;
import com.hrmpro.module.recruitment.dto.InterviewSuggestionDto;
import com.hrmpro.module.recruitment.dto.JobPostingDto;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.Interview;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.recruitment.enums.InterviewApprovalStatus;
import com.hrmpro.module.recruitment.enums.InterviewType;
import com.hrmpro.module.recruitment.service.RecruitmentAiService;
import com.hrmpro.module.recruitment.service.RecruitmentService;
import com.hrmpro.module.recruitment.service.InterviewOptimizerService;
import com.hrmpro.module.recruitment.service.ResumeScreeningService;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.organization.repository.DepartmentRepository;
import com.hrmpro.module.organization.repository.PositionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecruitmentController.class)
@Import({SecurityConfig.class, TestSecurityConfig.class})
@ActiveProfiles("test")
@DisplayName("RecruitmentController Integration Tests (MockMvc)")
class RecruitmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean private RecruitmentService recruitmentService;
    @MockBean private RecruitmentAiService recruitmentAiService;
    @MockBean private InterviewOptimizerService interviewOptimizerService;
    @MockBean private ResumeScreeningService resumeScreeningService;
    @MockBean private DepartmentRepository departmentRepository;
    @MockBean private PositionRepository positionRepository;
    @MockBean private EmployeeRepository employeeRepository;


    @MockBean(name = "hrmSecurity") private HrmSecurityEvaluator hrmSecurity;

    @Test
    @DisplayName("POST /api/v1/recruitment/jobs/generate-jd — recruiter tạo JD AI → 200")
    void generateJobDescription_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("recruiter1")
                .employeeId(7L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                "30.000.000 - 45.000.000 VND",
                2
        );
        GeneratedJdDto generated = new GeneratedJdDto(
                "Xay dung dich vu backend cho HRMPro.",
                "Thanh thao Java va Spring Boot.",
                List.of("Java", "Spring Boot")
        );

        when(recruitmentAiService.generateJobDescription(any(GenerateJdRequest.class), eq(7L), eq("RECRUITER")))
                .thenReturn(generated);

        mockMvc.perform(post("/api/v1/recruitment/jobs/generate-jd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").value("Xay dung dich vu backend cho HRMPro."))
                .andExpect(jsonPath("$.data.requirements").value("Thanh thao Java va Spring Boot."))
                .andExpect(jsonPath("$.data.suggestedTags[0]").value("Java"));
    }

    @Test
    @DisplayName("POST /api/v1/recruitment/jobs/generate-jd — non-recruiter bị chặn → 403")
    void generateJobDescription_NonRecruiter_Forbidden() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("hr1")
                .employeeId(9L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_HR_STAFF")))
                .build();
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                null,
                2
        );

        mockMvc.perform(post("/api/v1/recruitment/jobs/generate-jd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(recruitmentAiService);
    }

    @Test
    @DisplayName("POST /api/v1/recruitment/jobs/generate-jd — request thiếu title/department → 400")
    void generateJobDescription_InvalidRequest_ReturnsBadRequest() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("recruiter1")
                .employeeId(7L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();
        GenerateJdRequest request = new GenerateJdRequest(" ", " ", null, null, 1);

        mockMvc.perform(post("/api/v1/recruitment/jobs/generate-jd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(recruitmentAiService);
    }

    @Test
    @DisplayName("POST /api/v1/recruitment/jobs/generate-jd — provider lỗi → trả lỗi có kiểm soát")
    void generateJobDescription_ProviderFailure_ReturnsControlledError() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("recruiter1")
                .employeeId(7L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                null,
                2
        );

        when(recruitmentAiService.generateJobDescription(any(GenerateJdRequest.class), eq(7L), eq("RECRUITER")))
                .thenThrow(new AppException("AI provider timeout", HttpStatus.SERVICE_UNAVAILABLE));

        mockMvc.perform(post("/api/v1/recruitment/jobs/generate-jd")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("AI provider timeout"));
    }

    @Test
    @DisplayName("POST /api/v1/recruitment/applications/{id}/screen — recruiter sàng lọc CV AI → 200")
    void screenApplication_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("recruiter1")
                .employeeId(7L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();
        JobPosting job = JobPosting.builder().id(1L).title("Java Dev").build();
        Application app = Application.builder()
                .id(100L)
                .jobPosting(job)
                .candidateName("John Doe")
                .candidateEmail("john@mail.com")
                .candidatePhone("0901234567")
                .cvUrl("resumes/john.pdf")
                .aiMatchScore(91)
                .aiRecommendation("STRONG_MATCH")
                .aiAnalysis("{\"skills\":[\"Java\",\"Spring Boot\"],\"summary\":\"Good match\"}")
                .build();

        when(resumeScreeningService.screenApplication(eq(100L), eq(7L), eq("RECRUITER")))
                .thenReturn(app);

        mockMvc.perform(post("/api/v1/recruitment/applications/100/screen")
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.aiMatchScore").value(91))
                .andExpect(jsonPath("$.data.aiRecommendation").value("STRONG_MATCH"))
                .andExpect(jsonPath("$.data.aiAnalysis").value("{\"skills\":[\"Java\",\"Spring Boot\"],\"summary\":\"Good match\"}"));
    }

    @Test
    @DisplayName("GET /api/v1/recruitment/jobs — lấy danh sách tin tuyển dụng công khai → 200")
    void getAllJobs_Success() throws Exception {
        JobPosting job = JobPosting.builder().id(1L).title("Java Developer").status("OPEN").build();
        when(recruitmentService.getAllJobs()).thenReturn(List.of(job));

        mockMvc.perform(get("/api/v1/recruitment/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Java Developer"));
    }

    @Test
    @DisplayName("POST /api/v1/recruitment/applications — tạo application công khai → 200")
    void createApplication_Success() throws Exception {
        ApplicationDto dto = ApplicationDto.builder()
                .jobPostingId(1L)
                .candidateName("John Doe")
                .candidateEmail("john@mail.com")
                .build();

        JobPosting job = JobPosting.builder().id(1L).title("Java Dev").build();
        Application app = Application.builder()
                .id(100L)
                .jobPosting(job)
                .candidateName("John Doe")
                .candidateEmail("john@mail.com")
                .build();

        when(recruitmentService.createApplication(any(Application.class))).thenReturn(app);

        mockMvc.perform(post("/api/v1/recruitment/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidateName").value("John Doe"));
    }

    @Test
    @DisplayName("GET /api/v1/recruitment/applications/{id}/interview-suggestions — recruiter lấy gợi ý lịch → 200")
    void getInterviewSuggestions_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("recruiter1")
                .employeeId(7L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();
        InterviewSuggestionDto suggestion = InterviewSuggestionDto.builder()
                .scheduledAt(LocalDateTime.of(2026, 7, 8, 9, 0))
                .durationMinutes(60)
                .interviewerId(2L)
                .interviewerName("Nguyen Lan")
                .score(85)
                .reason("department match, low current load")
                .build();

        when(interviewOptimizerService.suggestInterviewSlots(100L)).thenReturn(List.of(suggestion));

        mockMvc.perform(get("/api/v1/recruitment/applications/100/interview-suggestions")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].interviewerId").value(2L))
                .andExpect(jsonPath("$.data[0].reason").value("department match, low current load"));
    }

    @Test
    @DisplayName("PUT /api/v1/recruitment/interviews/{id}/approve — phê duyệt lịch phỏng vấn → 200")
    void approveInterviewSchedule_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("manager1")
                .employeeId(15L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_MANAGER")))
                .build();

        Application app = Application.builder().id(100L).candidateName("John Doe").build();
        Interview interview = Interview.builder()
                .id(200L)
                .application(app)
                .round(1)
                .scheduledAt(LocalDateTime.of(2026, 6, 25, 10, 0))
                .interviewType(InterviewType.ONLINE)
                .approvalStatus(InterviewApprovalStatus.APPROVED)
                .build();

        when(recruitmentService.approveInterviewSchedule(eq(200L), eq(InterviewApprovalStatus.APPROVED), eq("Lịch OK"), eq(15L), eq(false)))
                .thenReturn(interview);

        mockMvc.perform(put("/api/v1/recruitment/interviews/200/approve")
                        .param("status", "APPROVED")
                        .param("feedback", "Lịch OK")
                        .with(user(principal))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));
    }
}
