import { AlertTriangle, CheckCircle, ShieldAlert } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import type { PayrollAnomalyResponse } from "../api/payrollApi";

interface PayrollAnomalyReviewPanelProps {
  anomalies: PayrollAnomalyResponse[];
  canConfirmWarnings: boolean;
  isPublishing: boolean;
  onConfirmWarnings: () => void;
}

const RULE_LABELS: Record<string, string> = {
  ATTENDANCE_MISMATCH: "Lệch ngày công",
  DUPLICATE_PAYSLIP: "Trùng phiếu lương",
  MISSING_INSURANCE_DEDUCTION: "Thiếu bảo hiểm",
  MISSING_PAYSLIP: "Thiếu phiếu lương",
  SALARY_CHANGE_OVER_15_PERCENT: "Biến động lương",
  OVERTIME_OUTLIER: "Tăng ca bất thường",
};

export function PayrollAnomalyReviewPanel({
  anomalies,
  canConfirmWarnings,
  isPublishing,
  onConfirmWarnings,
}: PayrollAnomalyReviewPanelProps) {
  const criticalCount = anomalies.filter(a => a.severity === "CRITICAL").length;
  const warningCount = anomalies.filter(a => a.severity === "WARNING").length;

  if (anomalies.length === 0) {
    return (
      <div className="rounded-md border border-emerald-500/20 bg-emerald-500/5 p-4">
        <div className="flex items-center gap-2 text-sm font-semibold text-emerald-700 dark:text-emerald-300">
          <CheckCircle size={16} />
          Không có cảnh báo payroll đang mở cho kỳ lương này.
        </div>
      </div>
    );
  }

  return (
    <div className="rounded-md border border-amber-500/25 bg-amber-500/5 p-4 space-y-4">
      <div className="flex flex-col gap-3 md:flex-row md:items-start md:justify-between">
        <div className="space-y-1">
          <div className="flex items-center gap-2 text-sm font-semibold">
            <ShieldAlert size={16} className={criticalCount > 0 ? "text-destructive" : "text-amber-600"} />
            Rà soát bất thường trước khi phát hành
          </div>
          <div className="flex flex-wrap gap-2">
            <Badge variant={criticalCount > 0 ? "destructive" : "outline"}>{criticalCount} critical</Badge>
            <Badge className="bg-amber-500/10 text-amber-700 border-amber-500/20" variant="outline">{warningCount} warning</Badge>
          </div>
        </div>
        {canConfirmWarnings && warningCount > 0 && criticalCount === 0 && (
          <Button size="sm" onClick={onConfirmWarnings} disabled={isPublishing} className="gap-1.5 bg-emerald-600 hover:bg-emerald-700">
            {isPublishing ? <AlertTriangle size={14} className="animate-pulse" /> : <CheckCircle size={14} />}
            Xác nhận cảnh báo & phát hành
          </Button>
        )}
      </div>

      <div className="space-y-2">
        {anomalies.map((anomaly) => (
          <div key={anomaly.id ?? `${anomaly.ruleCode}-${anomaly.employeeId}`} className="rounded-md border bg-background/80 p-3 text-sm">
            <div className="flex flex-col gap-2 md:flex-row md:items-center md:justify-between">
              <div className="font-medium">
                {RULE_LABELS[anomaly.ruleCode] || anomaly.ruleCode}
                {anomaly.employeeCode && <span className="text-muted-foreground"> · {anomaly.employeeCode}</span>}
              </div>
              <Badge variant={anomaly.severity === "CRITICAL" ? "destructive" : "outline"}>
                {anomaly.severity}
              </Badge>
            </div>
            <p className="mt-2 text-muted-foreground">{anomaly.message}</p>
          </div>
        ))}
      </div>
    </div>
  );
}
