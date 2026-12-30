package com.hrmpro.module.recruitment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record GenerateJdRequest(
        @NotBlank(message = "Tiêu đề công việc không được để trống")
        String title,

        @NotBlank(message = "Phòng ban không được để trống")
        String departmentName,

        String positionName,
        String salaryRange,

        @Min(value = 1, message = "Số lượng tuyển phải lớn hơn 0")
        Integer headcount
) {
}
