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
              <Sparkles className="h-5 w-5 text-sky-500" /> AI Insights
            </CardTitle>
            <CardDescription>Goi y van hanh duoc tao tu du lieu dashboard hien co.</CardDescription>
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
            Dang tong hop insight...
          </div>
        ) : (
          <div className="grid gap-4 md:grid-cols-[1.2fr_1fr]">
            <div className="space-y-3">
              <p className="text-sm leading-6 text-foreground">
                {insight?.summary || "Chua co insight dashboard."}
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
                Diem can theo doi
              </div>
              <div className="mt-3 space-y-2">
                {(insight?.riskHighlights?.length ? insight.riskHighlights : ["Chua co canh bao noi bat."]).map((item, index) => (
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
