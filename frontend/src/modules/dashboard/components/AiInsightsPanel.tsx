import React from "react";
import { AlertTriangle, CheckCircle2, Loader2, Sparkles } from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import type { AiInsightResponse } from "../api/reportApi";

interface AiInsightsPanelProps {
  insight?: AiInsightResponse;
  isLoading: boolean;
}

const AiInsightsPanel: React.FC<AiInsightsPanelProps> = ({ insight, isLoading }) => {
  return (
    <Card>
      <CardHeader className="pb-3">
        <div className="flex items-center justify-between gap-3">
          <div>
            <CardTitle className="text-base font-bold flex items-center gap-1.5">
              <Sparkles className="h-5 w-5 text-sky-500" /> Gợi ý AI
            </CardTitle>
            <CardDescription>Gợi ý vận hành được tạo từ dữ liệu dashboard hiện có.</CardDescription>
          </div>
          {insight?.generatedBy && (
            <Badge variant="secondary" className="shrink-0">
              {insight.generatedBy}
            </Badge>
          )}
        </div>
      </CardHeader>
      <CardContent>
        {isLoading ? (
          <div className="flex items-center gap-2 text-sm text-muted-foreground py-6">
            <Loader2 className="h-4 w-4 animate-spin" />
            Đang tổng hợp gợi ý...
          </div>
        ) : (
          <div className="grid gap-4 md:grid-cols-[1.2fr_1fr]">
            <div className="space-y-3">
              <p className="text-sm leading-6 text-foreground">
                {insight?.summary || "Chưa có gợi ý dashboard."}
              </p>
              <div className="space-y-2">
                {(insight?.recommendations || []).map((item, index) => (
                  <div key={index} className="flex items-start gap-2 text-sm">
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-500" />
                    <span className="text-muted-foreground">{item}</span>
                  </div>
                ))}
              </div>
            </div>
            <div className="rounded-md border border-border bg-muted/30 p-3">
              <div className="flex items-center gap-2 text-xs font-semibold uppercase text-muted-foreground">
                <AlertTriangle className="h-4 w-4 text-amber-500" />
                Điểm cần theo dõi
              </div>
              <div className="mt-3 space-y-2">
                {(insight?.riskHighlights?.length ? insight.riskHighlights : ["Chưa có cảnh báo nổi bật."]).map((item, index) => (
                  <div key={index} className="text-sm text-foreground">
                    {item}
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
};

export default AiInsightsPanel;
