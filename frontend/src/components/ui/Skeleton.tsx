import "./Skeleton.css";

export function Skeleton({
  width = "100%",
  height = 16,
  variant = "light",
  circle = false,
  className,
}: {
  width?: number | string;
  height?: number | string;
  variant?: "light" | "dark";
  circle?: boolean;
  className?: string;
}) {
  const classes = [
    "pc-skeleton",
    variant === "dark" ? "pc-skeleton--dark" : "",
    circle ? "pc-skeleton--circle" : "",
    className ?? "",
  ]
    .filter(Boolean)
    .join(" ");

  return (
    <span
      aria-hidden="true"
      className={classes}
      style={{
        width: typeof width === "number" ? `${width}px` : width,
        height: typeof height === "number" ? `${height}px` : height,
      }}
    />
  );
}

export function TableSkeleton({
  rows = 5,
  columns = 5,
  label = "Carregando dados…",
}: {
  rows?: number;
  columns?: number;
  label?: string;
}) {
  const template = `repeat(${columns}, minmax(0, 1fr))`;

  return (
    <div className="pc-skel-table" role="status" aria-busy="true" aria-label={label}>
      <span className="sr-only">{label}</span>
      <div className="pc-skel-table__head" style={{ gridTemplateColumns: template }}>
        {Array.from({ length: columns }).map((_, idx) => (
          <Skeleton key={idx} height={12} width={idx === 0 ? "55%" : "45%"} />
        ))}
      </div>
      {Array.from({ length: rows }).map((_, rowIdx) => (
        <div
          key={rowIdx}
          className="pc-skel-table__row"
          style={{ gridTemplateColumns: template }}
        >
          {Array.from({ length: columns }).map((_, colIdx) => (
            <Skeleton
              key={colIdx}
              height={colIdx === columns - 1 ? 22 : 16}
              width={colIdx === 0 ? "78%" : colIdx === columns - 1 ? "64px" : "60%"}
            />
          ))}
        </div>
      ))}
    </div>
  );
}

export function DetailSkeleton({
  label = "Carregando ficha…",
}: {
  label?: string;
}) {
  return (
    <div className="pc-skel-detail" role="status" aria-busy="true" aria-label={label}>
      <span className="sr-only">{label}</span>
      <Skeleton width={160} height={14} />
      <div className="pc-skel-detail__head">
        <div className="pc-skel-detail__title">
          <Skeleton width={240} height={28} />
          <Skeleton width={180} height={16} />
        </div>
        <div className="pc-skel-detail__actions">
          <Skeleton width={92} height={34} />
          <Skeleton width={120} height={44} />
        </div>
      </div>
      <div className="pc-skel-detail__grid">
        {Array.from({ length: 4 }).map((_, idx) => (
          <div key={idx} className="pc-skel-detail__cell">
            <Skeleton width="45%" height={11} />
            <Skeleton width="72%" height={20} />
          </div>
        ))}
      </div>
      <div className="pc-skel-detail__tabs">
        {Array.from({ length: 4 }).map((_, idx) => (
          <Skeleton key={idx} width={96} height={36} />
        ))}
      </div>
      <div className="pc-skel-card">
        <Skeleton width="35%" height={18} />
        <Skeleton width="90%" height={14} />
        <Skeleton width="78%" height={14} />
        <Skeleton width="60%" height={14} />
      </div>
    </div>
  );
}

export function CardsSkeleton({
  count = 3,
  label = "Carregando conteúdo…",
}: {
  count?: number;
  label?: string;
}) {
  return (
    <div className="pc-skel-cards" role="status" aria-busy="true" aria-label={label}>
      <span className="sr-only">{label}</span>
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="pc-skel-card">
          <div className="pc-skel-card__row">
            <Skeleton width="42%" height={18} />
            <Skeleton width={76} height={22} />
          </div>
          <Skeleton width="88%" height={14} />
          <Skeleton width="64%" height={14} />
        </div>
      ))}
    </div>
  );
}

export function FormSkeleton({
  fields = 4,
  label = "Carregando formulário…",
}: {
  fields?: number;
  label?: string;
}) {
  return (
    <div className="pc-skel-form" role="status" aria-busy="true" aria-label={label}>
      <span className="sr-only">{label}</span>
      {Array.from({ length: fields }).map((_, idx) => (
        <div key={idx} className="pc-skel-form__field">
          <Skeleton width="30%" height={13} />
          <Skeleton width="100%" height={44} />
        </div>
      ))}
      <Skeleton width={160} height={44} />
    </div>
  );
}
