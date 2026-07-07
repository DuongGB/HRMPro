import api from "../../../config/api";

export interface DeptHeadcount {
  departmentName: string;
  headcount: number;
}

export interface MonthlyPayroll {
  monthYear: string;
  totalCost: number;
}

export interface DeptAttendanceStats {
  employeeName: string;
  lateCount: number;
  absentCount: number;
}

export interface RecruitmentFunnel {
  stage: string;
  stageLabel: string;
  count: number;
}

export interface RecruitmentSource {
  source: string;
  count: number;
}

export interface DashboardReportResponse {
  deptHeadcounts: DeptHeadcount[] | null;
  monthlyPayrolls: MonthlyPayroll[] | null;
  deptAttendanceStats: DeptAttendanceStats[] | null;
  recruitmentFunnels: RecruitmentFunnel[] | null;
  recruitmentSources: RecruitmentSource[] | null;
  totalEmployees: number;
  activeJobs: number;
  totalApplications: number;
  currentMonthPayrollCost: number;
  turnoverRate: number;
}

export interface EmployeeDashboardResponse {
  totalLeaveDays: number;
  usedLeaveDays: number;
  remainingLeaveDays: number;
  currentMonthWorkDays: number;
  currentMonthLateCount: number;
  currentMonthAbsentCount: number;
  standardWorkDays: number;
  latestPayslip: {
    id: number;
    year: number;
    month: number;
    netSalary: number;
    pdfUrl: string | null;
  } | null;
  pendingLeaveRequests: number;
  pendingAttendanceAdjustments: number;
}

export interface AiInsightResponse {
  summary: string;
  recommendations: string[];
  riskHighlights: string[];
  generatedBy: string;
}

export interface AttendanceAnomalyResponse {
  id: number;
  employeeId: number;
  employeeCode: string | null;
  employeeName: string | null;
  ruleCode: string;
  severity: string;
  periodStart: string;
  periodEnd: string;
  message: string;
  status: string;
  detectedAt: string;
}

export const reportApi = {
  getDashboardReport: async (): Promise<DashboardReportResponse> => {
    const response = (await api.get("/dashboard/reports")) as any;
    return response.data;
  },
  getEmployeeDashboard: async (): Promise<EmployeeDashboardResponse> => {
    const response = (await api.get("/dashboard/employee")) as any;
    return response.data;
  },
  getAiInsights: async (): Promise<AiInsightResponse> => {
    const response = (await api.get("/dashboard/ai-insights")) as { data: AiInsightResponse };
    return response.data;
  },
  getAttendanceAnomalies: async (): Promise<AttendanceAnomalyResponse[]> => {
    const response = (await api.get("/dashboard/attendance-anomalies")) as { data: AttendanceAnomalyResponse[] };
    return response.data;
  },
};
