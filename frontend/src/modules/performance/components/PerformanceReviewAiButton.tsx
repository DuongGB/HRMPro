import { Check, Loader2, Sparkles, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import type { GeneratedReviewDraftResponse } from "../api/performanceApi";

type Props = {
  draft: GeneratedReviewDraftResponse | null;
  isGenerating: boolean;
  onGenerate: () => void;
  onApply: () => void;
  onDismiss: () => void;
};

export function PerformanceReviewAiButton({
  draft,
  isGenerating,
  onGenerate,
  onApply,
  onDismiss,
}: Props) {
  return (
    <div className="space-y-3 rounded-lg border border-border bg-muted/20 p-3">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="text-sm font-semibold text-foreground">AI draft</div>
          <div className="text-xs text-muted-foreground">Tạo nháp nhận xét để xem lại trước khi áp dụng.</div>
        </div>
        <Button type="button" size="sm" variant="outline" onClick={onGenerate} disabled={isGenerating}>
          {isGenerating ? <Loader2 className="mr-1 h-4 w-4 animate-spin" /> : <Sparkles className="mr-1 h-4 w-4" />}
          Tạo nháp
        </Button>
      </div>

      {draft && (
        <div className="space-y-3 rounded-md border border-border bg-background p-3">
          <div className="grid gap-3 md:grid-cols-3">
            <div className="space-y-1">
              <div className="text-xs font-medium text-muted-foreground">Nhận xét</div>
              <Textarea value={draft.reviewerCommentDraft} readOnly rows={4} className="text-xs" />
            </div>
            <div className="space-y-1">
              <div className="text-xs font-medium text-muted-foreground">Mục tiêu kỳ tới</div>
              <Textarea value={draft.goalsNextDraft} readOnly rows={4} className="text-xs" />
            </div>
            <div className="space-y-1">
              <div className="text-xs font-medium text-muted-foreground">Ghi chú rủi ro</div>
              <Textarea value={draft.riskNotes || ""} readOnly rows={4} className="text-xs" />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <Button type="button" size="sm" variant="ghost" onClick={onDismiss}>
              <X className="mr-1 h-4 w-4" />
              Bỏ qua
            </Button>
            <Button type="button" size="sm" onClick={onApply}>
              <Check className="mr-1 h-4 w-4" />
              Áp dụng vào nháp
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
