import React from "react";
import { AlertTriangle, ShieldCheck, TrendingDown, Users } from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import type { TurnoverRiskItemResponse, TurnoverRiskReadinessResponse } from "../api/reportApi";

interface TurnoverRiskPanelProps {
  readiness?: TurnoverRiskReadinessResponse;
  risks?: TurnoverRiskItemResponse[];
  isLoading?: boolean;
  showReadiness?: boolean;
}

const levelClass: Record<string, string> = {
  CRITICAL: "bg-rose-500/10 text-rose-600 border-rose-500/20",
  HIGH: "bg-orange-500/10 text-orange-600 border-orange-500/20",
  MEDIUM: "bg-amber-500/10 text-amber-600 border-amber-500/20",
  LOW: "bg-emerald-500/10 text-emerald-600 border-emerald-500/20",
};

const levelLabel: Record<string, string> = {
  CRITICAL: "Rất cao",
  HIGH: "Cao",
  MEDIUM: "Trung bình",
  LOW: "Thấp",
};

const TurnoverRiskPanel: React.FC<TurnoverRiskPanelProps> = ({
  readiness,
  risks = [],
  isLoading,
  showReadiness = false,
}) => {
  const topRisks = risks.slice(0, 5);

  return (
    <Card className="border-border">
      <CardHeader className="pb-3">
        <div className="flex items-start justify-between gap-3">
          <div>
            <CardTitle className="text-base font-bold flex items-center gap-2">
              <TrendingDown className="h-5 w-5 text-rose-500" />
              Rủi ro nghỉ việc
            </CardTitle>
            {readiness && (
              <p className="text-xs text-muted-foreground mt-1">
                {readiness.predictiveEnabled
                  ? "Đủ dữ liệu cho mô hình dự báo, vẫn hiển thị yếu tố giải thích."
                  : "Chưa đủ dữ liệu dự báo, đang dùng chỉ báo rule-based."}
              </p>
            )}
          </div>
          <Badge className={readiness?.predictiveEnabled ? levelClass.LOW : levelClass.MEDIUM}>
            {readiness?.predictiveEnabled ? "Predictive enabled" : "Rule-based"}
          </Badge>
        </div>
      </CardHeader>
      <CardContent className="space-y-4">
        {isLoading ? (
          <div className="text-sm text-muted-foreground py-8 text-center">Đang tải dữ liệu rủi ro...</div>
        ) : (
          <>
            {showReadiness && readiness && readiness.missingSignals.length > 0 && (
              <div className="rounded-md border border-amber-500/20 bg-amber-500/5 p-3">
                <div className="flex items-center gap-2 text-sm font-semibold text-amber-700">
                  <AlertTriangle className="h-4 w-4" />
                  Điều kiện dữ liệu còn thiếu
                </div>
                <div className="mt-2 grid gap-1 text-xs text-muted-foreground sm:grid-cols-2">
                  {readiness.missingSignals.map(signal => (
                    <span key={signal}>{signal}</span>
                  ))}
                </div>
              </div>
            )}

            {readiness && (
              <div className="grid gap-3 sm:grid-cols-3">
                <div className="rounded-md border border-border p-3">
                  <div className="text-xs text-muted-foreground">Tháng lịch sử</div>
                  <div className="mt-1 text-xl font-bold">{readiness.historicalMonths}</div>
                </div>
                <div className="rounded-md border border-border p-3">
                  <div className="text-xs text-muted-foreground">Đang làm việc</div>
                  <div className="mt-1 text-xl font-bold">{readiness.activeEmployees}</div>
                </div>
                <div className="rounded-md border border-border p-3">
                  <div className="text-xs text-muted-foreground">Đã nghỉ</div>
                  <div className="mt-1 text-xl font-bold">{readiness.terminatedEmployees}</div>
                </div>
              </div>
            )}

            {topRisks.length === 0 ? (
              <div className="flex flex-col items-center gap-2 py-8 text-center text-sm text-muted-foreground">
                <ShieldCheck className="h-8 w-8 text-emerald-500" />
                <span>Chưa có nhân viên trong danh sách rủi ro cần theo dõi.</span>
              </div>
            ) : (
              <div className="space-y-2">
                {topRisks.map(item => (
                  <div key={item.employeeId} className="rounded-md border border-border p-3">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <Users className="h-4 w-4 text-muted-foreground" />
                          <span className="font-semibold truncate">{item.employeeName || item.employeeCode || `#${item.employeeId}`}</span>
                        </div>
                        <div className="text-xs text-muted-foreground mt-1">
                          {item.departmentName || "Chưa gán phòng ban"} · Kỳ {item.period}
                        </div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        <span className="text-sm font-bold">{item.riskScore}</span>
                        <Badge className={levelClass[item.riskLevel] || levelClass.LOW}>
                          {levelLabel[item.riskLevel] || item.riskLevel}
                        </Badge>
                      </div>
                    </div>
                    {item.topFactors.length > 0 && (
                      <div className="mt-3 flex flex-wrap gap-2">
                        {item.topFactors.map(factor => (
                          <Badge key={factor} variant="outline" className="text-[11px] font-normal">
                            {factor}
                          </Badge>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </>
        )}
      </CardContent>
    </Card>
  );
};

export default TurnoverRiskPanel;
