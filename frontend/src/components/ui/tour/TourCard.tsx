import { useEffect, useId, useRef } from "react";
import { BrandMark } from "@/components/ui/BrandMark";
import { Button } from "@/components/ui/Button";
import type { CardPosition } from "@/lib/tour/positioning";

const FOCUSABLE =
  'button:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])';

type TourCardBaseProps = {
  title: string;
  body: string;
  badge?: string;
  centered?: boolean;
  position?: CardPosition | null;
  onSkip: () => void;
};

type WelcomeCardProps = TourCardBaseProps & {
  mode: "welcome";
  duration: string;
  onStart: () => void;
};

type StepCardProps = TourCardBaseProps & {
  mode: "step";
  stepIndex: number;
  totalSteps: number;
  onPrev: () => void;
  onNext: () => void;
};

export type TourCardProps = WelcomeCardProps | StepCardProps;

export function TourCard(props: TourCardProps) {
  const titleId = useId();
  const bodyId = useId();
  const cardRef = useRef<HTMLDivElement>(null);
  const primaryRef = useRef<HTMLButtonElement>(null);
  const { title, body, badge, centered, position, onSkip } = props;

  // Foca o botão primário ao abrir/trocar de passo
  useEffect(() => {
    primaryRef.current?.focus({ preventScroll: true });
  }, [title, props.mode]);

  // Focus-trap interno + atalhos de teclado (Esc, Setas)
  useEffect(() => {
    const card = cardRef.current;
    if (!card) return;

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        event.preventDefault();
        onSkip();
        return;
      }

      if (props.mode === "step") {
        if (event.key === "ArrowRight") {
          event.preventDefault();
          props.onNext();
          return;
        }
        if (event.key === "ArrowLeft" && props.stepIndex > 0) {
          event.preventDefault();
          props.onPrev();
          return;
        }
      }

      if (event.key !== "Tab") return;
      const items = Array.from(card!.querySelectorAll<HTMLElement>(FOCUSABLE));
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => document.removeEventListener("keydown", handleKeyDown);
  }, [onSkip, props]);

  const isCentered = centered || props.mode === "welcome" || !position;
  const style =
    !isCentered && position
      ? { top: position.top, left: position.left }
      : undefined;

  const isLastStep =
    props.mode === "step" && props.stepIndex >= props.totalSteps - 1;

  return (
    <div
      ref={cardRef}
      className={isCentered ? "pc-tour-card pc-tour-card--center" : "pc-tour-card"}
      style={style}
      role="dialog"
      aria-modal="false"
      aria-labelledby={titleId}
      aria-describedby={bodyId}
      tabIndex={-1}
    >
      <div className="sr-only" aria-live="polite" aria-atomic="true">
        {props.mode === "step"
          ? `Passo ${props.stepIndex + 1} de ${props.totalSteps}: ${title}`
          : title}
      </div>

      {props.mode === "welcome" && (
        <div className="pc-tour-card__brand">
          <BrandMark size={28} variant="tile" />
          <span className="pc-tour-card__badge">{props.duration}</span>
        </div>
      )}

      <div className="pc-tour-card__head">
        <div>
          {props.mode === "step" && badge && (
            <span className="pc-tour-card__badge">{badge}</span>
          )}
          <h2 id={titleId} className="pc-tour-card__title" style={props.mode === "step" && badge ? { marginTop: 8 } : undefined}>
            {title}
          </h2>
        </div>
        <button
          type="button"
          className="pc-tour-card__close"
          aria-label="Fechar tour"
          onClick={onSkip}
        >
          ×
        </button>
      </div>

      <p id={bodyId} className="pc-tour-card__body">
        {body}
      </p>

      {props.mode === "step" && (
        <div className="pc-tour-card__progress">
          <span className="pc-tour-card__counter">
            Passo {props.stepIndex + 1} de {props.totalSteps}
          </span>
          <span className="pc-tour-card__dots" aria-hidden="true">
            {Array.from({ length: props.totalSteps }).map((_, idx) => (
              <span
                key={idx}
                className={
                  "pc-tour-card__dot" +
                  (idx === props.stepIndex
                    ? " pc-tour-card__dot--active"
                    : idx < props.stepIndex
                      ? " pc-tour-card__dot--done"
                      : "")
                }
              />
            ))}
          </span>
        </div>
      )}

      <div className="pc-tour-card__actions">
        <button type="button" className="pc-tour-card__skip" onClick={onSkip}>
          {props.mode === "welcome" ? "Agora não" : "Pular tour"}
        </button>

        <div className="pc-tour-card__nav">
          {props.mode === "step" && props.stepIndex > 0 && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={props.onPrev}
            >
              Voltar
            </Button>
          )}
          <Button
            ref={primaryRef}
            type="button"
            variant="primary"
            fullWidth={false}
            onClick={props.mode === "welcome" ? props.onStart : props.onNext}
          >
            {props.mode === "welcome"
              ? "Começar tour"
              : isLastStep
                ? "Concluir"
                : "Próximo"}
          </Button>
        </div>
      </div>
    </div>
  );
}
