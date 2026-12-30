import React from "react";
import { useMutation } from "@tanstack/react-query";
import { Check, Loader2, Sparkles } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { recruitmentApi, type GeneratedJdResponse } from "../api/recruitmentApi";

interface JobDescriptionAiButtonProps {
  title: string;
  departmentName: string;
  positionName?: string;
  salaryRange?: string;
  headcount: number;
  disabled?: boolean;
  onApply: (generated: GeneratedJdResponse) => void;
}

const JobDescriptionAiButton: React.FC<JobDescriptionAiButtonProps> = ({
  title,
  departmentName,
  positionName,
  salaryRange,
  headcount,
  disabled,
  onApply,
}) => {
  const [preview, setPreview] = React.useState<GeneratedJdResponse | null>(null);
  const [isPreviewOpen, setIsPreviewOpen] = React.useState(false);

  const generateMutation = useMutation({
    mutationFn: recruitmentApi.generateJobDescription,
    onSuccess: (data) => {
      setPreview(data);
      setIsPreviewOpen(true);
    },
    onError: (error: Error) => {
      toast.error(error.message || "Không thể tạo JD bằng AI.");
    },
  });

  const handleGenerate = () => {
    if (!title.trim() || !departmentName.trim()) {
      toast.error("Vui lòng nhập tiêu đề và chọn phòng ban trước khi tạo JD.");
      return;
    }

    generateMutation.mutate({
      title: title.trim(),
      departmentName: departmentName.trim(),
      positionName: positionName?.trim() || null,
      salaryRange: salaryRange?.trim() || null,
      headcount: Number.isFinite(headcount) && headcount > 0 ? headcount : 1,
    });
  };

  const handleApply = () => {
    if (!preview) return;
    onApply(preview);
    setIsPreviewOpen(false);
    toast.success("Đã áp dụng JD AI vào form.");
  };

  return (
    <>
      <div className="flex justify-end">
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled || generateMutation.isPending}
          onClick={handleGenerate}
          className="h-8 border-teal-500/30 text-teal-700 hover:bg-teal-50 hover:text-teal-800 dark:text-teal-300 dark:hover:bg-teal-950/30"
        >
          {generateMutation.isPending ? (
            <Loader2 className="h-3.5 w-3.5 mr-1.5 animate-spin" />
          ) : (
            <Sparkles className="h-3.5 w-3.5 mr-1.5" />
          )}
          Tạo JD bằng AI
        </Button>
      </div>

      <Dialog open={isPreviewOpen} onOpenChange={setIsPreviewOpen}>
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle>Nội Dung JD Đề Xuất</DialogTitle>
            <DialogDescription>
              Xem lại mô tả và yêu cầu trước khi áp dụng vào tin tuyển dụng.
            </DialogDescription>
          </DialogHeader>

          {preview && (
            <div className="space-y-4">
              <div className="space-y-2">
                <div className="text-sm font-semibold text-foreground">Mô tả công việc</div>
                <div className="max-h-48 overflow-y-auto whitespace-pre-line rounded-lg border border-border bg-muted/20 p-3 text-sm text-foreground">
                  {preview.description}
                </div>
              </div>

              <div className="space-y-2">
                <div className="text-sm font-semibold text-foreground">Yêu cầu ứng viên</div>
                <div className="max-h-48 overflow-y-auto whitespace-pre-line rounded-lg border border-border bg-muted/20 p-3 text-sm text-foreground">
                  {preview.requirements}
                </div>
              </div>

              {preview.suggestedTags.length > 0 && (
                <div className="flex flex-wrap gap-2">
                  {preview.suggestedTags.map((tag) => (
                    <Badge key={tag} variant="secondary" className="border border-teal-500/20 bg-teal-500/10 text-teal-700 dark:text-teal-300">
                      {tag}
                    </Badge>
                  ))}
                </div>
              )}
            </div>
          )}

          <DialogFooter className="pt-2">
            <Button type="button" variant="outline" onClick={() => setIsPreviewOpen(false)}>
              Hủy
            </Button>
            <Button type="button" onClick={handleApply} className="bg-primary text-white">
              <Check className="h-4 w-4 mr-1" />
              Áp dụng vào form
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
};

export default JobDescriptionAiButton;
