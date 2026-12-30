package com.hrmpro.module.recruitment.service;

import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.organization.entity.Department;
import com.hrmpro.module.recruitment.dto.InterviewSuggestionDto;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.Interview;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.enums.InterviewResult;
import com.hrmpro.module.recruitment.enums.InterviewType;
import com.hrmpro.module.recruitment.repository.ApplicationRepository;
import com.hrmpro.module.recruitment.repository.InterviewRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("InterviewOptimizerService Unit Tests")
class InterviewOptimizerServiceTest {

    @Mock private ApplicationRepository applicationRepository;
    @Mock private InterviewRepository interviewRepository;
    @Mock private EmployeeRepository employeeRepository;

    @InjectMocks
    private InterviewOptimizerService interviewOptimizerService;

    @Test
    @DisplayName("suggestInterviewSlots — loại conflict và ưu tiên interviewer cùng department")
    void suggestInterviewSlots_excludesConflictsAndRanksDepartmentMatch() {
        Department engineering = Department.builder().id(10L).name("Engineering").build();
        Department sales = Department.builder().id(20L).name("Sales").build();
        JobPosting job = JobPosting.builder().id(1L).title("Backend Engineer").department(engineering).build();
        Application application = Application.builder().id(100L).candidateName("Candidate A").jobPosting(job).build();

        Employee engineeringInterviewer = employee(2L, "ENG002", "Lan", engineering);
        Employee busyEngineeringInterviewer = employee(3L, "ENG003", "Minh", engineering);
        Employee salesInterviewer = employee(4L, "SAL004", "Nam", sales);

        LocalDateTime conflictingSlot = LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Interview conflict = Interview.builder()
                .id(200L)
                .scheduledAt(conflictingSlot)
                .durationMinutes(60)
                .interviewers("3")
                .interviewType(InterviewType.TECHNICAL)
                .build();
        Interview pastPass = Interview.builder()
                .id(201L)
                .scheduledAt(LocalDateTime.now().minusDays(10))
                .durationMinutes(60)
                .interviewers("2")
                .result(InterviewResult.PASSED)
                .build();
        Interview pastNoShow = Interview.builder()
                .id(202L)
                .scheduledAt(LocalDateTime.now().minusDays(8))
                .durationMinutes(60)
                .interviewers("4")
                .result(InterviewResult.NO_SHOW)
                .build();

        when(applicationRepository.findById(100L)).thenReturn(Optional.of(application));
        when(employeeRepository.findAll()).thenReturn(List.of(engineeringInterviewer, busyEngineeringInterviewer, salesInterviewer));
        when(interviewRepository.findAllByOrderByScheduledAtDesc()).thenReturn(List.of(conflict, pastPass, pastNoShow));

        List<InterviewSuggestionDto> suggestions = interviewOptimizerService.suggestInterviewSlots(100L);

        assertThat(suggestions).isNotEmpty();
        assertThat(suggestions.get(0).getInterviewerId()).isEqualTo(2L);
        assertThat(suggestions.get(0).getInterviewerName()).contains("Lan");
        assertThat(suggestions)
                .noneMatch(suggestion -> suggestion.getInterviewerId().equals(3L)
                        && suggestion.getScheduledAt().equals(conflictingSlot));
        assertThat(suggestions.get(0).getReason()).contains("department match");
    }

    private Employee employee(Long id, String code, String firstName, Department department) {
        return Employee.builder()
                .id(id)
                .employeeCode(code)
                .firstName(firstName)
                .lastName("Nguyen")
                .email(code.toLowerCase() + "@hrmpro.test")
                .status("ACTIVE")
                .department(department)
                .build();
    }
}
