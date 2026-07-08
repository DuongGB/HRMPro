import React from "react";
import { AlertTriangle, Loader2 } from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import type { AttendanceAnomalyResponse } from "../api/reportApi";

interface AttendanceWarningsPanelProps {
  anomalies?: AttendanceAnomalyResponse[];
  isLoading: boolean;
}

const severityVariant = (severity: string) => {
  return severity === "HIGH" ? "destructive" : "secondary";
};

const AttendanceWarningsPanel: React.FC<AttendanceWarningsPanelProps> = ({ anomalies, isLoading }) => {
  const items = anomalies || [];

  return (
    <Card>
      <CardHeader className="pb-3">
        <CardTitle className="text-base font-bold flex items-center gap-1.5">
          <AlertTriangle className="h-5 w-5 text-amber-500" /> Cảnh báo chấm công
        </CardTitle>
        <CardDescription>Các bất thường đang mở được phát hiện bằng quy tắc có thể giải thích.</CardDescription>
      </CardHeader>
      <CardContent>
        {isLoading ? (
          <div className="flex items-center gap-2 py-6 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Đang tải cảnh báo...
          </div>
        ) : items.length === 0 ? (
          <div className="rounded-md border border-dashed border-border py-6 text-center text-sm text-muted-foreground">
            Chưa có cảnh báo chấm công đang mở.
          </div>
        ) : (
          <div className="space-y-3">
            {items.slice(0, 6).map(item => (
              <div key={item.id} className="rounded-md border border-border p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="font-semibold text-sm text-foreground">
                    {item.employeeName || item.employeeCode || `Nhân viên #${item.employeeId}`}
                  </div>
                  <div className="flex items-center gap-2">
                    <Badge variant={severityVariant(item.severity)}>{item.severity}</Badge>
                    <Badge variant="outline">{item.ruleCode}</Badge>
                  </div>
                </div>
                <p className="mt-2 text-sm text-muted-foreground">{item.message}</p>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
};

export default AttendanceWarningsPanel;
