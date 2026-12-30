package com.hrmpro.module.recruitment.service;

import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.recruitment.dto.InterviewSuggestionDto;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.Interview;
import com.hrmpro.module.recruitment.enums.InterviewResult;
import com.hrmpro.module.recruitment.repository.ApplicationRepository;
import com.hrmpro.module.recruitment.repository.InterviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class InterviewOptimizerService {

    private static final int DEFAULT_DURATION_MINUTES = 60;
    private static final List<LocalTime> DAILY_SLOTS = List.of(
            LocalTime.of(9, 0),
            LocalTime.of(10, 30),
            LocalTime.of(14, 0),
            LocalTime.of(15, 30)
    );

    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final EmployeeRepository employeeRepository;

    public List<InterviewSuggestionDto> suggestInterviewSlots(Long applicationId) {
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ ứng viên ID: " + applicationId));
        List<Interview> existingInterviews = interviewRepository.findAllByOrderByScheduledAtDesc();
        List<Employee> candidates = employeeRepository.findAll().stream()
                .filter(employee -> "ACTIVE".equals(employee.getStatus()) || "PROBATION".equals(employee.getStatus()))
                .toList();

        List<ScoredInterviewer> rankedInterviewers = candidates.stream()
                .map(employee -> scoreInterviewer(employee, application, existingInterviews))
                .sorted(Comparator.comparingInt(ScoredInterviewer::score).reversed())
                .toList();

        List<InterviewSuggestionDto> suggestions = new ArrayList<>();
        for (LocalDateTime slot : generateCandidateSlots()) {
            for (ScoredInterviewer interviewer : rankedInterviewers) {
                if (hasConflict(interviewer.employee(), slot, DEFAULT_DURATION_MINUTES, existingInterviews)) {
                    continue;
                }
                suggestions.add(InterviewSuggestionDto.builder()
                        .scheduledAt(slot)
                        .durationMinutes(DEFAULT_DURATION_MINUTES)
                        .interviewerId(interviewer.employee().getId())
                        .interviewerName(interviewer.employee().getFullName())
                        .score(interviewer.score())
                        .reason(interviewer.reason())
                        .build());
                if (suggestions.size() >= 5) {
                    return suggestions;
                }
                break;
            }
        }
        return suggestions;
    }

    private ScoredInterviewer scoreInterviewer(Employee employee, Application application, List<Interview> interviews) {
        int score = 50;
        List<String> reasons = new ArrayList<>();

        Long jobDepartmentId = application.getJobPosting() != null && application.getJobPosting().getDepartment() != null
                ? application.getJobPosting().getDepartment().getId()
                : null;
        Long employeeDepartmentId = employee.getDepartment() != null ? employee.getDepartment().getId() : null;
        if (jobDepartmentId != null && jobDepartmentId.equals(employeeDepartmentId)) {
            score += 30;
            reasons.add("department match");
        }

        long activeLoad = interviews.stream()
                .filter(interview -> interview.getResult() == null)
                .filter(interview -> containsInterviewer(interview, employee.getId()))
                .count();
        score -= (int) Math.min(activeLoad * 5, 20);
        if (activeLoad == 0) {
            reasons.add("low current load");
        }

        long passes = interviews.stream()
                .filter(interview -> InterviewResult.PASSED == interview.getResult())
                .filter(interview -> containsInterviewer(interview, employee.getId()))
                .count();
        long noShows = interviews.stream()
                .filter(interview -> InterviewResult.NO_SHOW == interview.getResult())
                .filter(interview -> containsInterviewer(interview, employee.getId()))
                .count();
        score += (int) Math.min(passes * 3, 9);
        score -= (int) Math.min(noShows * 8, 16);
        if (passes > 0) {
            reasons.add("positive interview history");
        }
        if (noShows > 0) {
            reasons.add("recent no-show history penalty");
        }

        if (reasons.isEmpty()) {
            reasons.add("available interviewer");
        }
        return new ScoredInterviewer(employee, score, String.join(", ", reasons));
    }

    private List<LocalDateTime> generateCandidateSlots() {
        List<LocalDateTime> slots = new ArrayList<>();
        LocalDate date = LocalDate.now().plusDays(1);
        while (slots.size() < 20) {
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                for (LocalTime time : DAILY_SLOTS) {
                    slots.add(LocalDateTime.of(date, time));
                }
            }
            date = date.plusDays(1);
        }
        return slots;
    }

    private boolean hasConflict(Employee employee, LocalDateTime slot, int durationMinutes, List<Interview> interviews) {
        LocalDateTime slotEnd = slot.plusMinutes(durationMinutes);
        return interviews.stream()
                .filter(interview -> interview.getScheduledAt() != null)
                .filter(interview -> containsInterviewer(interview, employee.getId()))
                .anyMatch(interview -> {
                    int existingDuration = interview.getDurationMinutes() != null ? interview.getDurationMinutes() : DEFAULT_DURATION_MINUTES;
                    LocalDateTime existingStart = interview.getScheduledAt();
                    LocalDateTime existingEnd = existingStart.plusMinutes(existingDuration);
                    return slot.isBefore(existingEnd) && slotEnd.isAfter(existingStart);
                });
    }

    private boolean containsInterviewer(Interview interview, Long employeeId) {
        if (interview.getInterviewers() == null || employeeId == null) {
            return false;
        }
        return Arrays.stream(interview.getInterviewers().replace("[", "").replace("]", "").replace("\"", "").split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .anyMatch(value -> value.equals(employeeId.toString()));
    }

    private record ScoredInterviewer(Employee employee, int score, String reason) {
    }
}
