# 🤖 Đề Xuất Tính Năng AI Cho HRMPro

> Dựa trên phân tích chi tiết toàn bộ 11 module backend + 10 module frontend, data model thực tế, business logic hiện có.

## Tổng Quan Hiện Trạng

| Khía cạnh | Hiện tại |
|-----------|----------|
| **AI/ML Dependencies** | **Chưa có** — không có Spring AI, LangChain, hay bất kỳ thư viện AI nào |
| **Analytics** | Chỉ có aggregation cơ bản (count, average, group by). Turnover rate **hardcoded 4.2%** |
| **Dashboard** | 4 views theo role (HR, Recruiter, Manager, Employee), chỉ mô tả — không dự đoán |
| **Chat** | STOMP WebSocket, lưu trên MongoDB, 1-1 messaging, chưa có phân tích nội dung |
| **Tuyển dụng** | Kanban 6 stages, interview approval flow, 3 luồng email tự động — nhưng sàng lọc CV thủ công |
| **Hiệu suất** | Review cycle (DRAFT→ACTIVE→COMPLETED), KPI records, rating 5 bậc — nhưng viết review thủ công |
| **Chấm công** | Single-button check, tính LATE/ON_TIME/EARLY_LEAVE tự động, Excel import — nhưng không phát hiện pattern |
| **Lương** | Tính lương lũy tiến 7 bậc VN, BHXH/BHYT/BHTN, PDF payslip — nhưng không có anomaly detection |

---

## Phân Loại Tính Năng Theo Mức Độ Phức Tạp

```mermaid
graph LR
    A["🟢 Tier 1<br/>Tích hợp LLM API<br/>2-4 tuần"] --> B["🟡 Tier 2<br/>ML cơ bản + RAG<br/>4-8 tuần"]
    B --> C["🔴 Tier 3<br/>ML nâng cao<br/>8-16 tuần"]
    
    style A fill:#22c55e,color:#fff
    style B fill:#eab308,color:#fff
    style C fill:#ef4444,color:#fff
```

---

## 🟢 Tier 1 — Tích Hợp LLM API (ROI Cao, Triển Khai Nhanh)

### 1. AI HR Chatbot — Trợ Lý Nhân Sự Thông Minh

> **Module ảnh hưởng**: Chat (MongoDB), Employee, Leave, Attendance, Payroll
> **Tận dụng data có sẵn**: Chat messages trên MongoDB (`chat_messages` collection), toàn bộ HR data trên PostgreSQL

**Mô tả**: Chatbot nội bộ tích hợp vào hệ thống chat STOMP hiện có. Nhân viên chat với "AI Assistant" như chat với đồng nghiệp bình thường.

**Use cases thực tế** (mapped trực tiếp vào service/data hiện có):

| Câu hỏi nhân viên | Data source | Service gọi |
|-------------------|-------------|-------------|
| *"Tôi còn bao nhiêu ngày phép năm?"* | `leave_balances` (employee, leaveType, year) | `LeaveService` |
| *"Tạo đơn xin nghỉ ngày 15-17/7"* | Tạo `LeaveRequest` với status PENDING | `LeaveService.createLeaveRequest()` |
| *"Lương tháng trước của tôi?"* | `payslips` (netSalary, baseSalary, allowances) | `PayrollService` |
| *"Tôi đi muộn mấy lần tháng này?"* | `attendance_summary` (lateCount) | `AttendanceService` |
| *"Ai trong phòng tôi chưa check-in?"* | `attendance_logs` + `employees` (department) | `AttendanceService` |
| *"Chính sách nghỉ thai sản?"* | RAG từ tài liệu nội quy (Tier 2) | `KnowledgeService` |

**Kiến trúc đề xuất — tích hợp vào chat hiện có**:

```mermaid
flowchart TD
    User["Nhân viên<br/>(Chat UI)"] -->|"STOMP /app/chat.sendMessage"| ChatCtrl["ChatController<br/>(hiện có, 295 dòng)"]
    ChatCtrl --> Router{"receiverId == AI_BOT_ID?"}
    Router -->|"Có"| AIService["AIAssistantService<br/>(mới)"]
    Router -->|"Không"| Normal["Xử lý chat bình thường<br/>(MongoDB)"]
    
    AIService --> FnCall["Spring AI + Function Calling"]
    FnCall --> Tools["Tool Definitions"]
    Tools --> LeaveAPI["LeaveService<br/>(balance, create request)"]
    Tools --> AttAPI["AttendanceService<br/>(monthly report, today)"]
    Tools --> PayAPI["PayrollService<br/>(payslip lookup)"]
    Tools --> EmpAPI["EmployeeService<br/>(profile, department)"]
    
    FnCall -->|"AI Response"| ChatCtrl
    ChatCtrl -->|"convertAndSendToUser<br/>/user/{username}/queue/chat"| User
```

**Điểm mạnh**: Tận dụng **100% infra chat hiện có** (STOMP WebSocket, MongoDB history, ChatController, frontend Chat UI). Chỉ cần thêm `AIAssistantService` + route messages có `receiverId` là AI bot.

**Permission check quan trọng**: AI chỉ truy cập data mà user có quyền xem (dựa trên `principal.getEmployeeId()` hiện có trong SecurityContext).

**Ước tính effort**: 2-3 tuần

---

### 2. AI Job Description Generator — Tự Động Tạo JD Tuyển Dụng

> **Module ảnh hưởng**: Recruitment (`JobPosting`)
> **Tận dụng data có sẵn**: `job_postings.title`, `departments.name`, `positions.name`, các JD đã tạo trước đó

**Mô tả**: Khi Recruiter tạo `JobPosting` mới, click "Tạo bằng AI" để sinh `description` và `requirements` tự động.

**Flow**:
1. Recruiter chọn Department, Position, nhập Title và Salary range trên Dialog tạo tin
2. Click "✨ Tạo bằng AI"
3. AI sinh JD chuyên nghiệp tiếng Việt, bao gồm mô tả công việc và yêu cầu ứng viên
4. Recruiter review, chỉnh sửa trên textarea và lưu

**Backend changes**:

```diff
// RecruitmentController.java — thêm endpoint
+ @PostMapping("/jobs/generate-jd")
+ @PreAuthorize("hasRole('RECRUITER')")
+ public ResponseEntity<GeneratedJdDto> generateJobDescription(
+     @RequestBody GenerateJdRequest request) { ... }

// GenerateJdRequest.java
+ public record GenerateJdRequest(
+     String title, String departmentName, 
+     String positionName, String salaryRange) {}
```

**Frontend changes**: Thêm button "✨ Tạo bằng AI" trên Dialog "Đăng Tin Tuyển Dụng" trong [RecruitmentPage.tsx](file:///e:/HRMPro/frontend/src/modules/recruitment/pages/RecruitmentPage.tsx), với loading spinner và streaming response.

**Bonus**: Sử dụng JD của các `JobPosting` đã đăng trước đó làm few-shot examples để AI sinh JD consistent với phong cách công ty.

**Ước tính effort**: 1-2 tuần

---

### 3. AI Performance Review Writer — Hỗ Trợ Viết Đánh Giá

> **Module ảnh hưởng**: Performance (`PerformanceReview`, `KpiRecord`)
> **Tận dụng data có sẵn**: KPI records (weight, target, actual, score), `AttendanceSummary` (lateCount, absentCount, actualDays), `LeaveBalance`, review history

**Mô tả**: Khi Manager thực hiện `managerEvaluate`, AI gợi ý nội dung đánh giá dựa trên data thực tế.

**AI nhận context** (data đã có sẵn trong hệ thống):

| Data | Source | Ý nghĩa |
|------|--------|---------|
| KPI records | `kpi_records` (score, weight, target, actual) | Hiệu suất công việc |
| Self-evaluation | `performance_reviews` (selfScore, strengths, improvements) | Tự đánh giá của NV |
| Attendance | `attendance_summary` (lateCount, absentCount, actualDays) | Kỷ luật thời gian |
| Leave history | `leave_requests` count trong kỳ | Tình hình nghỉ phép |
| Previous reviews | `performance_reviews` (finalScore, rating) | Xu hướng qua các kỳ |

**Output**: AI sinh draft cho phần reviewer comments, gợi ý `goalsNext` cho kỳ tiếp theo. Manager review và chỉnh sửa trước khi submit.

**Tích hợp vào UI**: Trên Dialog "Manager Đánh Giá & KPI" (Dialog 3 trong PerformancePage), thêm button "✨ Gợi ý đánh giá" bên cạnh textarea feedback.

**Đảm bảo công bằng**: AI chỉ dựa trên data khách quan (KPI scores, attendance), không dựa trên gender, age hay personal info.

**Ước tính effort**: 2 tuần

---

### 4. Smart Email Composer — Nâng Cấp Email Tự Động

> **Module ảnh hưởng**: Notification (`EmailService`)
> **Tận dụng data có sẵn**: 3 luồng email hiện có (interview approval, interview invitation, payroll notification)

**Mô tả**: Nâng cấp 3 luồng email hiện có từ template cố định sang AI-personalized:

| Luồng email hiện tại | Nâng cấp AI |
|----------------------|-------------|
| Email mời phỏng vấn → Ứng viên | Cá nhân hóa theo position, interview type, tên ứng viên |
| Email phê duyệt lịch → Manager | Tóm tắt profile ứng viên, highlight skills matching |
| Email payslip ready → Employee | Tóm tắt thay đổi so với tháng trước (tăng/giảm, lý do) |

**Bonus**: Thêm email onboarding tự động cho nhân viên mới (khi Employee.status chuyển sang PROBATION), với checklist ngày đầu, thông tin phòng ban, người quản lý.

**Ước tính effort**: 1 tuần

---

## 🟡 Tier 2 — ML Cơ Bản + RAG (ROI Tốt, Cần Thêm Infra)

### 5. Resume Screening AI — Sàng Lọc CV Tự Động

> **Module ảnh hưởng**: Recruitment (`Application`)
> **Tận dụng data có sẵn**: `Application.cvUrl` (file trên MinIO, hiện chỉ lưu link), `JobPosting.requirements`, `Application.stage`

**Mô tả**: Khi Recruiter tạo Application mới hoặc khi có `cvUrl`, AI tự động:
1. Download CV (PDF) từ MinIO
2. Parse text bằng Apache PDFBox
3. Extract thông tin: kỹ năng, kinh nghiệm, học vấn (structured JSON)
4. So sánh với `JobPosting.requirements`
5. Sinh match score (0-100) + phân tích chi tiết
6. Hiển thị trên card ứng viên trong Kanban board

**Data model mở rộng**:

```diff
// Application entity — thêm fields AI
+ @Column(name = "ai_match_score")
+ private Integer aiMatchScore;           // 0-100
+
+ @Column(name = "ai_analysis", columnDefinition = "TEXT")
+ private String aiAnalysis;              // JSON: {skills: [], experience_years: N, education: "...", summary: "..."}
+
+ @Column(name = "ai_recommendation", length = 20)
+ private String aiRecommendation;        // STRONG_MATCH | POTENTIAL | WEAK_MATCH
```

**Kiến trúc**:

```mermaid
flowchart LR
    Upload["Recruiter nộp CV"] --> MinIO["MinIO<br/>(hrmpro-documents)"]
    MinIO --> Parser["Apache PDFBox<br/>(PDF → Text)"]
    Parser --> LLM["LLM Analysis<br/>Structured Output"]
    LLM --> Result["Match Score 85%<br/>Skills: Java, Spring<br/>Exp: 5 years"]
    Result --> DB["Update Application<br/>(aiMatchScore, aiAnalysis)"]
    Result --> Notify["Notify Recruiter<br/>type: CV_SCREENED"]
    
    subgraph "Kanban UI Enhancement"
    Card["Ứng viên Card<br/>+ Match Score Badge<br/>+ Skills Tags"]
    end
```

**Frontend**: Trên Kanban card, hiển thị match score badge (🟢 >70, 🟡 40-70, 🔴 <40) + extracted skills tags. Cho phép sort ứng viên theo score.

**Ước tính effort**: 3-4 tuần

---

### 6. HR Knowledge Base (RAG) — Tra Cứu Nội Quy Thông Minh

> **Module ảnh hưởng**: Chat (tích hợp với AI Chatbot #1), mới (Knowledge module)
> **Infra bổ sung**: **pgvector** extension cho PostgreSQL 16 hiện có

**Mô tả**: HR upload tài liệu nội quy, handbook, chính sách → AI chunk, embed, lưu vào vector store. Nhân viên hỏi qua chat, AI trả lời kèm trích dẫn nguồn.

**Ví dụ**:
- *"Chính sách làm việc từ xa?"* → "Theo Nội quy lao động, Chương 5, Mục 2: Nhân viên được phép WFH tối đa 2 ngày/tuần sau khi hoàn thành thử việc..."
- *"Quy trình xin tăng lương?"* → Trích từ "HR Policy - Compensation Review Process, trang 12"

**Tại sao pgvector thay vì vector database riêng**:
- Tận dụng PostgreSQL 16 hiện có, không cần thêm infra
- Spring AI có sẵn `PgVectorStore` integration
- Dễ quản lý permissions (dùng chung security layer)
- Đủ hiệu năng cho scale 200-500 nhân viên

**Data model mới**:
```sql
-- Flyway migration
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE knowledge_documents (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    file_url VARCHAR(500),  -- MinIO
    category VARCHAR(50),   -- POLICY, HANDBOOK, FAQ, PROCEDURE
    uploaded_by UUID REFERENCES employees(id),
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE knowledge_chunks (
    id UUID PRIMARY KEY,
    document_id UUID REFERENCES knowledge_documents(id),
    content TEXT NOT NULL,
    embedding vector(1536),  -- OpenAI text-embedding-3-small
    chunk_index INTEGER,
    metadata JSONB  -- {page: 5, section: "Chapter 3"}
);
```

**Ước tính effort**: 4-5 tuần

---

### 7. Attendance Anomaly Detection — Phát Hiện Bất Thường Chấm Công

> **Module ảnh hưởng**: Attendance, Dashboard, Notification
> **Tận dụng data có sẵn**: `attendance_logs` (checkIn, checkOut, status), `attendance_summary` (lateCount, absentCount, overtimeHours)

**Mô tả**: Phân tích pattern chấm công hàng ngày/tuần và phát hiện bất thường, gửi notification tự động.

| Pattern | Ngưỡng phát hiện | Notification type | Người nhận |
|---------|-------------------|-------------------|------------|
| Đi muộn liên tục | `lateCount >= 5` trong 1 tháng | `ATTENDANCE_WARNING` | Manager |
| OT bất thường | `overtimeHours > 20h/tuần` × 2 tuần liên tục | `BURNOUT_RISK` | HR + Manager |
| Absent pattern | Nghỉ Thứ 2 hoặc Thứ 6 ≥ 3 lần/tháng | `ABSENCE_PATTERN` | HR |
| Ghost attendance | CheckIn có nhưng `workingHours < 2h` (no checkOut) | `ATTENDANCE_ALERT` | Manager |
| Trend thay đổi | `actualDays` giảm > 20% so với trung bình 3 tháng trước | `PERFORMANCE_DECLINE` | Manager |

**Approach**: Rule-based + statistical analysis (z-score cho outlier detection). **Không cần ML phức tạp** — chạy batch job hàng ngày lúc 18:00 (cron, tương tự `APP_PAYROLL_CRON` hiện có).

**Tích hợp notification**: Sử dụng `NotificationService` + `RealtimeNotificationService` hiện có để push WebSocket + lưu DB.

**Dashboard widget mới**: Thêm card "⚠️ Cảnh báo chấm công" vào Dashboard HR/Manager view.

**Ước tính effort**: 3 tuần

---

### 8. Smart Dashboard Insights — Dashboard Phân Tích AI

> **Module ảnh hưởng**: Dashboard
> **Tận dụng data có sẵn**: `DashboardReportDto` hiện có (headcount, payroll trend, attendance stats, recruitment funnel)

**Mô tả**: Thêm widget "AI Insights" sinh nhận xét bằng ngôn ngữ tự nhiên từ data dashboard hiện có.

**Hiện tại** ([DashboardPage.tsx](file:///e:/HRMPro/frontend/src/modules/dashboard/pages/DashboardPage.tsx) — 805 lines, chỉ có số liệu):
```
Total Employees: 150 | Active Jobs: 5 | Applications: 42 | Payroll Cost: 2.1B
```

**Với AI Insights** (widget mới trên Dashboard):
```
📊 Nhân sự: 150 nhân viên, tăng 3 so với tháng trước. Phòng Engineering 
chiếm 35% headcount — cân nhắc tuyển thêm cho QA (chỉ 5 người).

💰 Lương tháng 6: 2.1 tỷ, tăng 8% so với tháng 5 (do OT Engineering tăng).
Chi phí lương/nhân viên trung bình: 14 triệu — phù hợp thị trường.

🎯 Tuyển dụng: 42 ứng viên mới, nhưng conversion SCREENING → INTERVIEW 
chỉ 25% — thấp hơn trung bình 35%. Kiểm tra lại yêu cầu JD Senior Backend.

⚠️ Chấm công: Phòng Sales có 3 nhân viên trong top 5 đi muộn — 
cần trao đổi với trưởng phòng.
```

**Cách hoạt động**: Backend aggregate data từ `ReportService` → gửi prompt cho LLM với structured data → cache response trong Redis (TTL 1 giờ) → frontend hiển thị.

**Ước tính effort**: 2-3 tuần

---

## 🔴 Tier 3 — ML Nâng Cao (Giá Trị Chiến Lược, Cần Nhiều Data)

### 9. Employee Turnover Prediction — Dự Đoán Nghỉ Việc

> **Module ảnh hưởng**: Employee, Attendance, Leave, Performance, Payroll, Dashboard
> **Thay thế**: `turnoverRate` hiện đang **hardcoded 4.2%** trong [ReportService](file:///e:/HRMPro/backend/src/main/java/com/hrmpro/module/dashboard/service/ReportService.java) → tính toán thực

**Mô tả**: Model ML dự đoán xác suất nhân viên nghỉ việc trong 3-6 tháng tới.

**Features đầu vào** (tất cả đã có trong DB):

| Feature | Table | Field |
|---------|-------|-------|
| Tỷ lệ đi làm | `attendance_summary` | `actualDays / workDays` |
| Số lần đi muộn | `attendance_summary` | `lateCount` trend |
| Nghỉ phép bất thường | `leave_requests` | Frequency + pattern |
| Performance trend | `performance_reviews` | `finalScore` qua các kỳ |
| Tenure | `employees` | `hireDate` → thời gian làm việc |
| Salary stagnation | `contracts` | Thời gian từ lần tăng lương gần nhất |
| Department turnover | `employees` | Tỷ lệ nghỉ việc trong phòng ban |
| Employment type | `employees` | `PROBATION` có risk cao hơn |

**Output**: Risk score (Low/Medium/High) + top 3 contributing factors cho từng nhân viên.

**Dashboard widget**: Thay thế `turnoverRate = 4.2%` hardcoded bằng calculated value + danh sách "⚠️ At-risk employees" (chỉ HR/Manager xem).

> [!WARNING]
> Tính năng này cần **≥ 6 tháng data** và **≥ 50+ employees** (có cả terminated employees) để model có ý nghĩa. Nếu data chưa đủ, có thể bắt đầu bằng rule-based scoring trước.

**Ước tính effort**: 8-12 tuần (bao gồm data collection + model training)

---

### 10. Interview Scheduling Optimizer — Tối Ưu Lịch Phỏng Vấn

> **Module ảnh hưởng**: Recruitment (`Interview`)
> **Tận dụng data có sẵn**: `interviews` (scheduledAt, interviewers, result, approvalStatus), `attendance_logs` (biết interviewer availability)

**Mô tả**: Khi Recruiter tạo Interview schedule, AI gợi ý:

1. **Thời gian phù hợp**: Cross-reference `attendance_logs` của interviewers (ai đã checkIn, ai đang nghỉ phép) + `interviews` đã schedule (tránh xung đột)
2. **Interviewer phù hợp**: Dựa trên department match, interview history (PASSED rate), workload hiện tại
3. **Dự đoán NO_SHOW**: Dựa trên `Application.source` (Referral có show-up rate cao hơn) và interview type (ONSITE vs ONLINE)

**Tích hợp UI**: Trên Dialog "Lên Lịch Phỏng Vấn" (Dialog 3 trong RecruitmentPage), thêm panel "💡 Đề xuất AI" hiển thị suggested time slots và interviewers.

**Ước tính effort**: 4-6 tuần

---

### 11. Payroll Anomaly Detection — Phát Hiện Bất Thường Lương

> **Module ảnh hưởng**: Payroll
> **Tận dụng data có sẵn**: `payslips`, `payslip_allowances`, `payslip_deductions`, `attendance_summary`, `contracts`

**Mô tả**: Trước khi `PayrollRun` chuyển từ `COMPLETED` → `PUBLISHED`, AI review toàn bộ payslips:

| Check | Logic | Severity |
|-------|-------|----------|
| Net salary spike/drop | `netSalary` thay đổi > 15% so với tháng trước, không có lý do (OT, nghỉ không lương) | ⚠️ Warning |
| Attendance mismatch | `actualWorkDays` trên payslip ≠ `actualDays` trên `attendance_summary` | 🔴 Critical |
| Duplicate payslip | 2 payslips cùng employee trong cùng payroll_run | 🔴 Critical |
| OT outlier | `overtimeHours` > 3σ so với team average | ⚠️ Warning |
| Missing insurance | Employee ACTIVE nhưng không có BHXH/BHYT/BHTN deduction | 🔴 Critical |
| New employee missed | Employee ACTIVE/PROBATION nhưng không có payslip trong kỳ | 🔴 Critical |

**Output**: Report dạng checklist với severity levels, HR review và confirm trước khi PUBLISH.

**Ước tính effort**: 3-4 tuần

---

## Lộ Trình Triển Khai Đề Xuất

```mermaid
gantt
    title Lộ Trình Tích Hợp AI cho HRMPro
    dateFormat  YYYY-MM-DD
    
    section Foundation
    Thêm Spring AI dependency + Config   :f1, 2026-07-14, 3d
    Setup AI Provider (OpenAI/Gemini)     :f2, after f1, 2d
    Tạo AiService base + error handling  :f3, after f2, 2d
    
    section Tier 1 — Quick Wins
    JD Generator (#2)                     :t2, after f3, 10d
    Smart Email (#4)                      :t4, after f3, 5d
    Performance Review Writer (#3)        :t3, after t2, 10d
    AI HR Chatbot (#1)                    :t1, after t3, 15d
    
    section Tier 2 — Medium Term
    Dashboard Insights (#8)               :t8, after t1, 15d
    Attendance Anomaly (#7)               :t7, after t8, 15d
    Resume Screening (#5)                 :t5, after t7, 20d
    HR Knowledge Base RAG (#6)            :t6, after t5, 25d
    
    section Tier 3 — Long Term
    Payroll Anomaly (#11)                 :t11, after t6, 20d
    Interview Optimizer (#10)             :t10, after t11, 30d
    Turnover Prediction (#9)              :t9, after t10, 60d
```

---

## Tech Stack AI Đề Xuất

| Component | Lựa chọn | Lý do |
|-----------|----------|-------|
| **AI Framework** | [Spring AI](https://docs.spring.io/spring-ai/reference/) | Tích hợp native với Spring Boot 3.3, function calling, vector store, structured output |
| **LLM Provider** | OpenAI GPT-4o-mini hoặc Google Gemini 2.0 Flash | GPT-4o-mini: rẻ + function calling mạnh. Gemini Flash: rẻ hơn nữa, good enough cho text generation |
| **Vector Store** | pgvector (PostgreSQL extension) | Tận dụng PostgreSQL 16 hiện có, Spring AI có sẵn `PgVectorStore` |
| **PDF Parsing** | Apache PDFBox | Java-native, miễn phí, mature |
| **Embedding** | `text-embedding-3-small` (OpenAI) hoặc Gemini embedding | Chi phí thấp (~$0.02/1M tokens) |
| **Cache AI Response** | Redis (hiện có) | Cache kết quả AI insights, JD generation — giảm cost + tăng tốc |
| **Batch Jobs** | Spring `@Scheduled` | Anomaly detection chạy daily, tương tự `APP_PAYROLL_CRON` hiện có |

**Maven dependency cần thêm**:

```xml
<!-- Spring AI BOM -->
<dependencyManagement>
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-bom</artifactId>
        <version>1.0.0</version>
        <type>pom</type>
        <scope>import</scope>
    </dependency>
</dependencyManagement>

<!-- Core -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
</dependency>

<!-- Vector Store (cho RAG - Tier 2) -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-pgvector-store-spring-boot-starter</artifactId>
</dependency>

<!-- PDF Parsing (cho Resume Screening - Tier 2) -->
<dependency>
    <groupId>org.apache.pdfbox</groupId>
    <artifactId>pdfbox</artifactId>
    <version>3.0.2</version>
</dependency>
```

---

## Ước Tính Chi Phí API (Tham Khảo)

> [!NOTE]
> Ước tính cho công ty ~200 nhân viên, sử dụng GPT-4o-mini ($0.15/1M input, $0.60/1M output).

| Tính năng | Tần suất sử dụng | Tokens/request | Chi phí/tháng |
|-----------|-------------------|----------------|---------------|
| JD Generator | ~20 JD/tháng | ~2K input + 1K output | ~$0.02 |
| AI Chatbot | ~500 câu hỏi/tháng | ~1K input + 0.5K output | ~$0.40 |
| Resume Screening | ~100 CV/tháng | ~3K input + 1K output | ~$0.10 |
| Performance Review Writer | ~50 reviews/quý | ~2K input + 1K output | ~$0.05 |
| Dashboard Insights | 1x/ngày, cache 1h | ~3K input + 1K output | ~$0.03 |
| Smart Email | ~200 emails/tháng | ~1K input + 0.5K output | ~$0.07 |
| **Subtotal GPT-4o-mini** | | | **~$0.67/tháng** |
| **Embedding (RAG)** | ~500 queries + 1000 chunks | text-embedding-3-small | **~$0.05/tháng** |
| **Tổng ước tính** | | | **< $1/tháng** |

> [!TIP]
> Với GPT-4o-mini, chi phí API **cực kỳ thấp** (< $1/tháng cho 200 nhân viên). Nếu cần chất lượng cao hơn, dùng GPT-4o (~$5-10/tháng) hoặc Claude Sonnet (~$3-6/tháng). Chi phí chính là **thời gian phát triển**, không phải API cost.

---

## Câu Hỏi Cần Làm Rõ Trước Khi Triển Khai

> [!IMPORTANT]
> Xin hãy trả lời các câu hỏi dưới đây để tôi có thể tạo implementation plan chi tiết cho các tính năng được chọn.

1. **LLM Provider**: Bạn muốn dùng **OpenAI** (phổ biến, function calling tốt), **Google Gemini** (giá rẻ hơn, tích hợp tốt nếu dùng GCP), hay **self-hosted** (Ollama — miễn phí nhưng cần GPU server, đảm bảo data privacy)?

2. **Ưu tiên tính năng**: Trong 11 tính năng trên, bạn muốn bắt đầu với tính năng nào? Tôi đề xuất Tier 1 trước (#1 Chatbot, #2 JD Generator, #3 Review Writer).

3. **Data privacy**: Dữ liệu lương, đánh giá hiệu suất rất nhạy cảm. Bạn chấp nhận gửi lên cloud API (OpenAI/Gemini) hay yêu cầu **self-hosted LLM** + **data masking**?

4. **Dữ liệu hiện có**: Hệ thống đã có bao nhiêu nhân viên, bao lâu data? Turnover prediction (#9) cần ≥ 6 tháng data + employees đã nghỉ việc (terminated) để train.

5. **Budget infrastructure**: Có sẵn GPU server cho self-hosted LLM không? Hay chỉ dùng cloud API?
