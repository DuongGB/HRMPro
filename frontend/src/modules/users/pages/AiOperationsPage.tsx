import React from "react";
import {
  Activity,
  AlertTriangle,
  Bot,
  BrainCircuit,
  CheckCircle2,
  DatabaseZap,
  FileSearch,
  Gauge,
  LockKeyhole,
  Mail,
  MessageSquareText,
  Settings2,
  ShieldCheck,
  Sparkles,
} from "lucide-react";
import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Progress } from "@/components/ui/progress";
import { Separator } from "@/components/ui/separator";

interface AiWorkflow {
  title: string;
  description: string;
  module: string;
  roles: string[];
  status: "active" | "guarded" | "fallback";
  icon: React.ReactNode;
  iconBg: string;
}

interface ControlItem {
  title: string;
  description: string;
  signal: string;
  icon: React.ReactNode;
}

interface ChecklistItem {
  label: string;
  value: string;
  done: boolean;
}

const workflows: AiWorkflow[] = [
  {
    title: "Soạn JD tuyển dụng",
    description:
      "Gợi ý mô tả công việc, yêu cầu năng lực và quyền lợi theo vị trí, phòng ban và cấp bậc tuyển dụng.",
    module: "Tuyển dụng",
    roles: ["HR_ADMIN", "RECRUITER"],
    status: "active",
    icon: <Sparkles className="h-6 w-6 text-violet-500" />,
    iconBg: "bg-violet-500/10 dark:bg-violet-500/20",
  },
  {
    title: "Sàng lọc CV",
    description:
      "Tóm tắt hồ sơ ứng viên, đối chiếu tiêu chí tuyển dụng và cảnh báo thiếu dữ liệu trước khi HR ra quyết định.",
    module: "Tuyển dụng",
    roles: ["HR_ADMIN", "RECRUITER", "MANAGER"],
    status: "guarded",
    icon: <FileSearch className="h-6 w-6 text-cyan-600" />,
    iconBg: "bg-cyan-500/10 dark:bg-cyan-500/20",
  },
  {
    title: "Email thông minh",
    description:
      "Tạo nháp email phản hồi ứng viên, mời phỏng vấn và thông báo kết quả với giọng văn nhất quán.",
    module: "Tuyển dụng",
    roles: ["HR_ADMIN", "RECRUITER"],
    status: "active",
    icon: <Mail className="h-6 w-6 text-emerald-500" />,
    iconBg: "bg-emerald-500/10 dark:bg-emerald-500/20",
  },
  {
    title: "Nháp đánh giá hiệu suất",
    description:
      "Tổng hợp mục tiêu, phản hồi và kết quả làm việc để tạo bản nháp đánh giá cho quản lý kiểm duyệt.",
    module: "Hiệu suất",
    roles: ["HR_ADMIN", "MANAGER"],
    status: "fallback",
    icon: <BrainCircuit className="h-6 w-6 text-amber-500" />,
    iconBg: "bg-amber-500/10 dark:bg-amber-500/20",
  },
  {
    title: "Gợi ý dashboard",
    description:
      "Phân tích dữ liệu nhân sự, nghỉ phép, tuyển dụng và rủi ro nghỉ việc để sinh insight ngắn gọn cho lãnh đạo HR.",
    module: "Dashboard",
    roles: ["SUPER_ADMIN", "HR_ADMIN"],
    status: "active",
    icon: <Gauge className="h-6 w-6 text-blue-500" />,
    iconBg: "bg-blue-500/10 dark:bg-blue-500/20",
  },
  {
    title: "Trợ lý HR nội bộ",
    description:
      "Hỗ trợ hỏi đáp nhanh về quy trình nhân sự trong phạm vi quyền truy cập của người dùng đăng nhập.",
    module: "Toàn hệ thống",
    roles: ["SUPER_ADMIN", "HR_ADMIN", "HR_STAFF"],
    status: "guarded",
    icon: <MessageSquareText className="h-6 w-6 text-rose-500" />,
    iconBg: "bg-rose-500/10 dark:bg-rose-500/20",
  },
];

const controls: ControlItem[] = [
  {
    title: "Chính sách sử dụng",
    description:
      "Kiểm tra vai trò, tính năng được bật và hạn mức trước khi cho phép gọi AI.",
    signal: "Role gate + feature flag",
    icon: <Settings2 className="h-5 w-5 text-slate-600 dark:text-slate-300" />,
  },
  {
    title: "Bảo vệ dữ liệu",
    description:
      "Ẩn dữ liệu nhạy cảm trước khi gửi prompt và không dùng AI để tự động ra quyết định nhân sự.",
    signal: "Masking + human review",
    icon: <LockKeyhole className="h-5 w-5 text-emerald-600 dark:text-emerald-300" />,
  },
  {
    title: "Theo dõi vận hành",
    description:
      "Ghi nhận usage, lỗi provider, trạng thái fallback và thời điểm sinh nội dung.",
    signal: "Audit log + metrics",
    icon: <Activity className="h-5 w-5 text-blue-600 dark:text-blue-300" />,
  },
  {
    title: "Khả năng dự phòng",
    description:
      "Khi AI tắt hoặc provider lỗi, màn hình nghiệp vụ trả về nội dung dự phòng thay vì làm gián đoạn quy trình.",
    signal: "Fallback response",
    icon: <ShieldCheck className="h-5 w-5 text-violet-600 dark:text-violet-300" />,
  },
];

const checklist: ChecklistItem[] = [
  { label: "Bật cấu hình AI", value: "app.ai.enabled", done: true },
  { label: "Giới hạn theo vai trò", value: "AiUsagePolicyService", done: true },
  { label: "Fallback khi AI không khả dụng", value: "Dashboard & nghiệp vụ HR", done: true },
  { label: "Khóa API provider", value: "OPENAI_API_KEY / provider key", done: false },
  { label: "Giám sát chi phí theo tháng", value: "Usage quota dashboard", done: false },
];

const statusLabel: Record<AiWorkflow["status"], string> = {
  active: "Sẵn sàng",
  guarded: "Có kiểm soát",
  fallback: "Có dự phòng",
};

const statusClass: Record<AiWorkflow["status"], string> = {
  active: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
  guarded: "border-blue-500/30 bg-blue-500/10 text-blue-700 dark:text-blue-300",
  fallback: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
};

const AiOperationsPage: React.FC = () => {
  const completedChecklist = checklist.filter((item) => item.done).length;
  const readiness = Math.round((completedChecklist / checklist.length) * 100);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 md:flex-row md:items-start md:justify-between">
        <div>
          <h2 className="text-2xl font-bold tracking-tight text-foreground">
            Trung tâm vận hành AI
          </h2>
          <p className="max-w-3xl text-muted-foreground">
            Theo dõi phạm vi sử dụng, kiểm soát an toàn và trạng thái triển khai các tính năng AI trong HRMPro.
          </p>
        </div>
        <Badge variant="outline" className="w-fit px-3 py-1 text-xs">
          <Bot className="mr-1.5 h-3.5 w-3.5" />
          HR AI Governance
        </Badge>
      </div>

      <Card className="border-l-4 border-l-primary bg-muted/40 shadow-sm">
        <CardContent className="flex gap-3 pt-4">
          <ShieldCheck className="mt-0.5 h-5 w-5 shrink-0 text-primary" />
          <div className="space-y-1">
            <h4 className="text-sm font-semibold text-foreground">
              Nguyên tắc vận hành AI
            </h4>
            <p className="text-xs leading-relaxed text-muted-foreground">
              AI trong HRMPro chỉ hỗ trợ soạn thảo, tóm tắt và gợi ý. Mọi quyết định liên quan đến tuyển dụng,
              đánh giá, lương thưởng hoặc rủi ro nhân sự cần được người phụ trách kiểm duyệt trước khi áp dụng.
            </p>
          </div>
        </CardContent>
      </Card>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-4">
        <Card className="shadow-sm">
          <CardContent className="space-y-2 pt-5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-muted-foreground">Workflow AI</span>
              <BrainCircuit className="h-4 w-4 text-violet-500" />
            </div>
            <div className="text-2xl font-bold">{workflows.length}</div>
            <p className="text-xs text-muted-foreground">Đang được quản trị theo module</p>
          </CardContent>
        </Card>

        <Card className="shadow-sm">
          <CardContent className="space-y-2 pt-5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-muted-foreground">Mức sẵn sàng</span>
              <CheckCircle2 className="h-4 w-4 text-emerald-500" />
            </div>
            <div className="text-2xl font-bold">{readiness}%</div>
            <Progress value={readiness} className="h-2" />
          </CardContent>
        </Card>

        <Card className="shadow-sm">
          <CardContent className="space-y-2 pt-5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-muted-foreground">Kiểm soát dữ liệu</span>
              <LockKeyhole className="h-4 w-4 text-blue-500" />
            </div>
            <div className="text-2xl font-bold">Bật</div>
            <p className="text-xs text-muted-foreground">Masking và phân quyền trước prompt</p>
          </CardContent>
        </Card>

        <Card className="shadow-sm">
          <CardContent className="space-y-2 pt-5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-muted-foreground">Dự phòng nghiệp vụ</span>
              <DatabaseZap className="h-4 w-4 text-amber-500" />
            </div>
            <div className="text-2xl font-bold">Có</div>
            <p className="text-xs text-muted-foreground">Không chặn màn hình khi provider lỗi</p>
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
        <div className="space-y-4">
          <div>
            <h3 className="text-lg font-semibold text-foreground">Luồng AI đang hỗ trợ</h3>
            <p className="text-sm text-muted-foreground">
              Các luồng dưới đây cần giữ nguyên cơ chế kiểm duyệt của người dùng trước khi nội dung được gửi ra ngoài.
            </p>
          </div>

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            {workflows.map((workflow) => (
              <Card key={workflow.title} className="border bg-background shadow-sm transition-shadow hover:shadow-md">
                <CardHeader className="pb-3">
                  <div className="flex items-start gap-3">
                    <div className={`rounded-lg p-2.5 ${workflow.iconBg}`}>
                      {workflow.icon}
                    </div>
                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <CardTitle className="text-base font-bold text-foreground">
                          {workflow.title}
                        </CardTitle>
                        <Badge variant="outline" className={`text-[10px] ${statusClass[workflow.status]}`}>
                          {statusLabel[workflow.status]}
                        </Badge>
                      </div>
                      <p className="text-xs text-muted-foreground">Phân hệ: {workflow.module}</p>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="space-y-3 text-xs">
                  <p className="leading-relaxed text-muted-foreground">{workflow.description}</p>
                  <Separator />
                  <div className="flex items-start justify-between gap-3">
                    <span className="font-medium text-muted-foreground">Vai trò:</span>
                    <div className="flex max-w-[72%] flex-wrap justify-end gap-1">
                      {workflow.roles.map((role) => (
                        <Badge key={role} variant="outline" className="px-1.5 py-0 text-[9px]">
                          {role}
                        </Badge>
                      ))}
                    </div>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
        </div>

        <div className="space-y-6">
          <Card className="shadow-sm">
            <CardHeader>
              <CardTitle className="text-base font-bold text-foreground">
                Kiểm soát vận hành
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              {controls.map((control) => (
                <div key={control.title} className="flex gap-3">
                  <div className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-muted">
                    {control.icon}
                  </div>
                  <div className="space-y-1">
                    <div className="text-sm font-semibold text-foreground">{control.title}</div>
                    <p className="text-xs leading-relaxed text-muted-foreground">{control.description}</p>
                    <Badge variant="secondary" className="text-[10px]">
                      {control.signal}
                    </Badge>
                  </div>
                </div>
              ))}
            </CardContent>
          </Card>

          <Card className="shadow-sm">
            <CardHeader>
              <CardTitle className="text-base font-bold text-foreground">
                Checklist triển khai
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-3">
              {checklist.map((item) => (
                <div key={item.label} className="flex items-start gap-3">
                  {item.done ? (
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-500" />
                  ) : (
                    <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-500" />
                  )}
                  <div className="min-w-0 space-y-0.5">
                    <div className="text-sm font-medium text-foreground">{item.label}</div>
                    <div className="break-words text-xs text-muted-foreground">{item.value}</div>
                  </div>
                </div>
              ))}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
};

export default AiOperationsPage;
