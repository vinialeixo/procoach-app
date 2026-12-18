import { useEffect, useState } from "react";
import "./CopyableIdBadge.css";

type CopyableIdBadgeProps = {
  value: string;
  prefix?: string;
  className?: string;
};

function shortenId(value: string): string {
  return value.length > 8 ? `${value.slice(0, 8)}…` : value;
}

export function CopyableIdBadge({ value, prefix, className = "" }: CopyableIdBadgeProps) {
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!copied) return;
    const timer = window.setTimeout(() => setCopied(false), 1800);
    return () => window.clearTimeout(timer);
  }, [copied]);

  async function handleCopy() {
    try {
      await navigator.clipboard?.writeText(value);
      setCopied(true);
    } catch {
      // Clipboard API pode estar indisponível em contextos sem permissão.
    }
  }

  return (
    <button
      type="button"
      className={`pc-id-badge ${className}`.trim()}
      onClick={handleCopy}
      title={`Copiar ID completo: ${value}`}
      aria-label={copied ? "ID copiado" : `Copiar ID completo ${value}`}
    >
      <span className="pc-id-badge__text">
        {prefix ? `${prefix} ` : ""}
        {shortenId(value)}
      </span>
      <span className="pc-id-badge__status" aria-live="polite">
        {copied ? "Copiado" : "Copiar"}
      </span>
    </button>
  );
}
