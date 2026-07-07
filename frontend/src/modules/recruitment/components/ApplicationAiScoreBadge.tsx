import { Sparkles } from "lucide-react";
import { Badge } from "@/components/ui/badge";

interface ApplicationAiScoreBadgeProps {
  score?: number | null;
  recommendation?: string | null;
  compact?: boolean;
}

const RECOMMENDATION_LABELS: Record<string, string> = {
  STRONG_MATCH: "Phu hop cao",
  POTENTIAL: "Tiem nang",
  WEAK_MATCH: "Can xem lai",
};

const scoreClass = (score?: number | null) => {
  if (score == null) return "bg-muted text-muted-foreground border-border";
  if (score >= 80) return "bg-emerald-500/10 text-emerald-600 border-emerald-500/20";
  if (score >= 60) return "bg-amber-500/10 text-amber-600 border-amber-500/20";
  return "bg-rose-500/10 text-rose-600 border-rose-500/20";
};

const ApplicationAiScoreBadge = ({ score, recommendation, compact = false }: ApplicationAiScoreBadgeProps) => {
  if (score == null) {
    return null;
  }

  const label = recommendation ? RECOMMENDATION_LABELS[recommendation] || recommendation : "AI";

  return (
    <Badge className={`${scoreClass(score)} border font-semibold ${compact ? "text-[10px] px-1.5 py-0" : ""}`}>
      <Sparkles className={compact ? "h-3 w-3 mr-1" : "h-3.5 w-3.5 mr-1"} />
      {score}% {compact ? "" : label}
    </Badge>
  );
};

export default ApplicationAiScoreBadge;
