import { ReactNode } from "react";
import { Link } from "react-router-dom";
import type { JourneyLink } from "@/lib/clinical-context";
import "./ProtocolLineageBar.css";

type ProtocolLineageBarProps = {
  lineageTag?: string;
  title: string;
  metrics?: string[];
  action?: ReactNode;
  journeyLinks?: JourneyLink[];
  variant?: "light" | "dark";
};

export function ProtocolLineageBar({
  lineageTag,
  title,
  metrics,
  action,
  journeyLinks,
  variant = "light",
}: ProtocolLineageBarProps) {
  return (
    <section
      className={`pc-lineage-bar${variant === "dark" ? " pc-lineage-bar--dark" : ""}`}
      aria-label="Contexto clínico do protocolo"
    >
      <div className="pc-lineage-bar__top">
        <div className="pc-lineage-bar__left">
          {lineageTag && <span className="pc-lineage-bar__tag">{lineageTag}</span>}
          <div className="pc-lineage-bar__info">
            <h2 className="pc-lineage-bar__title">{title}</h2>
            {metrics && metrics.length > 0 && (
              <p className="pc-lineage-bar__metrics">{metrics.join(" · ")}</p>
            )}
          </div>
        </div>
        {action && <div className="pc-lineage-bar__action">{action}</div>}
      </div>

      {journeyLinks && journeyLinks.length > 0 && (
        <nav className="pc-lineage-bar__journey" aria-label="Jornada clínica do atleta">
          {journeyLinks.map((item) => (
            <Link
              key={item.to}
              to={item.to}
              aria-current={item.active ? "page" : undefined}
              className={`pc-lineage-bar__journey-link${
                item.active ? " pc-lineage-bar__journey-link--active" : ""
              }`}
            >
              {item.label}
            </Link>
          ))}
        </nav>
      )}
    </section>
  );
}
