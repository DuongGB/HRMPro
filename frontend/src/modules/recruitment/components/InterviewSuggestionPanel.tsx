import { CalendarClock, CheckCircle2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import type { InterviewSuggestionResponse } from "../api/recruitmentApi";

interface InterviewSuggestionPanelProps {
  suggestions: InterviewSuggestionResponse[];
  isLoading: boolean;
  onApply: (suggestion: InterviewSuggestionResponse) => void;
}

export function InterviewSuggestionPanel({ suggestions, isLoading, onApply }: InterviewSuggestionPanelProps) {
  if (isLoading) {
    return (
      <div className="rounded-md border border-purple-500/20 bg-purple-500/5 p-3 text-sm text-muted-foreground">
        Đang tải gợi ý lịch phỏng vấn...
      </div>
    );
  }

  if (suggestions.length === 0) {
    return (
      <div className="rounded-md border border-dashed p-3 text-sm text-muted-foreground">
        Chưa có gợi ý lịch phù hợp cho ứng viên này.
      </div>
    );
  }

  return (
    <div className="rounded-md border border-purple-500/20 bg-purple-500/5 p-3 space-y-3">
      <div className="flex items-center gap-2 text-sm font-semibold text-purple-700 dark:text-purple-300">
        <CalendarClock size={16} />
        Gợi ý lịch phỏng vấn
      </div>
      <div className="space-y-2">
        {suggestions.slice(0, 3).map((suggestion) => (
          <div key={`${suggestion.scheduledAt}-${suggestion.interviewerId}`} className="rounded-md border bg-background/80 p-3 text-sm">
            <div className="flex flex-col gap-2 md:flex-row md:items-center md:justify-between">
              <div>
                <div className="font-medium">
                  {new Date(suggestion.scheduledAt).toLocaleString("vi-VN", { dateStyle: "short", timeStyle: "short" })}
                </div>
                <div className="text-muted-foreground">{suggestion.interviewerName}</div>
              </div>
              <div className="flex items-center gap-2">
                <Badge variant="outline">Score {suggestion.score}</Badge>
                <Button type="button" size="sm" onClick={() => onApply(suggestion)} className="gap-1.5">
                  <CheckCircle2 size={14} />
                  Áp dụng
                </Button>
              </div>
            </div>
            <p className="mt-2 text-xs text-muted-foreground">{suggestion.reason}</p>
          </div>
        ))}
      </div>
    </div>
  );
}
