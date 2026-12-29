import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { createPortal } from "react-dom";
import { useLocation } from "react-router-dom";
import { getCurrentUserId, getRole, mustChangePassword, type Role } from "@/lib/auth";
import {
  isTourAutoEligible,
  TOUR_STEPS_BY_ROLE,
  TOUR_WELCOME_COPY,
  type TourStep,
} from "@/lib/tour/definitions";
import { hasSeenTour, markTourSeen } from "@/lib/tour/persistence";
import {
  computeCardPosition,
  computeSpotlightRect,
  type CardPosition,
  type Rect,
  type Viewport,
} from "@/lib/tour/positioning";
import { TourCard } from "./TourCard";
import { TourOverlay } from "./TourOverlay";
import { TourContext, type TourContextValue } from "./tour-context";
import "./tour.css";

function readViewport(): Viewport {
  if (typeof window === "undefined") return { width: 1280, height: 800 };
  const docW = document.documentElement?.clientWidth || window.innerWidth;
  const docH = document.documentElement?.clientHeight || window.innerHeight;
  return {
    width: Math.min(window.innerWidth, docW),
    height: Math.min(window.innerHeight, docH),
  };
}

function prefersReducedMotion(): boolean {
  if (typeof window === "undefined" || typeof window.matchMedia !== "function") {
    return false;
  }
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

function findTargetElement(targetId: string | undefined): HTMLElement | null {
  if (!targetId || typeof document === "undefined") return null;
  const el = document.querySelector<HTMLElement>(`[data-tour="${targetId}"]`);
  if (!el) return null;
  const rect = el.getBoundingClientRect();
  if (rect.width === 0 && rect.height === 0) return null;
  return el;
}

function filterAvailableSteps(role: Role): TourStep[] {
  return TOUR_STEPS_BY_ROLE[role].filter(
    (step) => !step.target || findTargetElement(step.target) !== null
  );
}

function getBorderRadius(el: HTMLElement): number {
  if (typeof window === "undefined") return 12;
  const raw = window.getComputedStyle(el).borderRadius;
  const parsed = Number.parseFloat(raw);
  if (!Number.isFinite(parsed) || parsed <= 0) return 12;
  return Math.min(20, Math.round(parsed));
}

export function TourProvider({ children }: { children: ReactNode }) {
  const { pathname } = useLocation();
  const [phase, setPhase] = useState<"closed" | "welcome" | "active">("closed");
  const [openedPathname, setOpenedPathname] = useState<string | null>(null);
  const [activeRole, setActiveRole] = useState<Role | null>(null);
  const [steps, setSteps] = useState<TourStep[]>([]);
  const [stepIndex, setStepIndex] = useState(0);
  const [viewport, setViewport] = useState<Viewport>(readViewport);
  const [spotlight, setSpotlight] = useState<Rect | null>(null);
  const [spotlightRadius, setSpotlightRadius] = useState(12);
  const [cardPosition, setCardPosition] = useState<CardPosition | null>(null);

  const openerRef = useRef<HTMLElement | null>(null);
  const autoCheckedKeyRef = useRef<string | null>(null);
  const pathnameRef = useRef(pathname);

  useEffect(() => {
    pathnameRef.current = pathname;
  }, [pathname]);

  // Se o usuário navegar para outra rota, o tour fecha automaticamente sem effect síncrono
  const isOpen = phase !== "closed" && openedPathname === pathname;
  const currentStep = isOpen && phase === "active" ? (steps[stepIndex] ?? null) : null;

  const restoreFocus = useCallback(() => {
    const opener = openerRef.current;
    openerRef.current = null;
    if (opener && document.body.contains(opener)) {
      opener.focus({ preventScroll: true });
      return;
    }
    const heading = document.querySelector<HTMLElement>("main h1");
    if (heading) {
      if (!heading.hasAttribute("tabindex")) heading.setAttribute("tabindex", "-1");
      heading.focus({ preventScroll: true });
    }
  }, []);

  const finish = useCallback(
    (status: "completed" | "dismissed") => {
      markTourSeen(getCurrentUserId(), status);
      setPhase("closed");
      setOpenedPathname(null);
      setSpotlight(null);
      setCardPosition(null);
      setStepIndex(0);
      setTimeout(restoreFocus, 0);
    },
    [restoreFocus]
  );

  const startTour = useCallback(
    (options?: { showWelcome?: boolean }) => {
      const role = getRole();
      if (!role) return;
      openerRef.current = document.activeElement as HTMLElement | null;
      setActiveRole(role);
      setOpenedPathname(pathnameRef.current);
      setStepIndex(0);
      setSpotlight(null);
      setCardPosition(null);

      if (options?.showWelcome) {
        setPhase("welcome");
        return;
      }

      const available = filterAvailableSteps(role);
      if (available.length === 0) return;
      setSteps(available);
      setPhase("active");
    },
    []
  );

  const handleStartFromWelcome = useCallback(() => {
    if (!activeRole) return;
    const available = filterAvailableSteps(activeRole);
    if (available.length === 0) {
      finish("completed");
      return;
    }
    setSteps(available);
    setStepIndex(0);
    setSpotlight(null);
    setCardPosition(null);
    setPhase("active");
  }, [activeRole, finish]);

  const handleNext = useCallback(() => {
    if (stepIndex >= steps.length - 1) {
      finish("completed");
      return;
    }
    setStepIndex((idx) => idx + 1);
  }, [finish, stepIndex, steps.length]);

  const handlePrev = useCallback(() => {
    setStepIndex((idx) => Math.max(0, idx - 1));
  }, []);

  // Marca o conteúdo de fundo (#root) como `inert` enquanto o tour estiver ativo
  useEffect(() => {
    if (!isOpen || typeof document === "undefined") return;
    const root = document.getElementById("root");
    if (!root) return;
    const hadInert = root.hasAttribute("inert");
    root.setAttribute("inert", "");
    return () => {
      if (!hadInert) root.removeAttribute("inert");
    };
  }, [isOpen]);

  // Gatilho automático no primeiro acesso da home elegível
  useEffect(() => {
    const role = getRole();
    const userId = getCurrentUserId();
    const mustChange = mustChangePassword();
    if (!isTourAutoEligible(pathname, role, mustChange) || !userId || !role) {
      return;
    }
    const key = `${userId}:${pathname}`;
    if (autoCheckedKeyRef.current === key) return;
    autoCheckedKeyRef.current = key;
    if (hasSeenTour(userId)) return;

    let fired = false;
    const timer = window.setTimeout(() => {
      fired = true;
      if (isTourAutoEligible(pathnameRef.current, getRole(), mustChangePassword())) {
        startTour({ showWelcome: true });
      }
    }, 500);
    return () => {
      window.clearTimeout(timer);
      if (!fired) {
        autoCheckedKeyRef.current = null;
      }
    };
  }, [pathname, startTour]);

  // Mede e acompanha o elemento-alvo do passo atual (atualizações em callbacks externos)
  useLayoutEffect(() => {
    if (!isOpen || phase !== "active" || !currentStep?.target) {
      return;
    }

    const targetEl = findTargetElement(currentStep.target);
    if (!targetEl) {
      return;
    }

    if (typeof targetEl.scrollIntoView === "function") {
      targetEl.scrollIntoView({
        block: "center",
        inline: "nearest",
        behavior: prefersReducedMotion() ? "auto" : "smooth",
      });
    }

    const measure = () => {
      const vp = readViewport();
      setViewport(vp);
      const raw = targetEl.getBoundingClientRect();
      const spot = computeSpotlightRect(
        { top: raw.top, left: raw.left, width: raw.width, height: raw.height },
        8
      );
      setSpotlight(spot);
      setSpotlightRadius(getBorderRadius(targetEl));
      setCardPosition(
        computeCardPosition(spot, { width: Math.min(360, vp.width - 32), height: 230 }, vp)
      );
    };

    const raf = window.requestAnimationFrame(measure);
    window.addEventListener("resize", measure);
    window.addEventListener("scroll", measure, true);
    return () => {
      window.cancelAnimationFrame(raf);
      window.removeEventListener("resize", measure);
      window.removeEventListener("scroll", measure, true);
    };
  }, [isOpen, phase, currentStep]);

  const contextValue = useMemo<TourContextValue>(
    () => ({
      isOpen,
      startTour,
      closeTour: () => finish("dismissed"),
    }),
    [finish, isOpen, startTour]
  );

  const welcomeCopy = activeRole ? TOUR_WELCOME_COPY[activeRole] : null;
  const activeSpotlight =
    phase === "active" && currentStep?.target ? spotlight : null;
  const activeCardPosition =
    phase === "active" && currentStep?.target ? cardPosition : null;

  return (
    <TourContext.Provider value={contextValue}>
      {children}
      {isOpen &&
        typeof document !== "undefined" &&
        createPortal(
          <div className="pc-tour-overlay">
            <TourOverlay
              spotlight={activeSpotlight}
              viewport={viewport}
              radius={spotlightRadius}
              onBackdropClick={() => finish("dismissed")}
            />
            {phase === "welcome" && welcomeCopy && (
              <TourCard
                mode="welcome"
                title={welcomeCopy.title}
                body={welcomeCopy.body}
                duration={welcomeCopy.duration}
                centered
                onStart={handleStartFromWelcome}
                onSkip={() => finish("dismissed")}
              />
            )}
            {phase === "active" && currentStep && (
              <TourCard
                mode="step"
                title={currentStep.title}
                body={currentStep.body}
                badge={currentStep.badge}
                centered={!currentStep.target || !activeSpotlight}
                position={activeCardPosition}
                stepIndex={stepIndex}
                totalSteps={steps.length}
                onPrev={handlePrev}
                onNext={handleNext}
                onSkip={() => finish("dismissed")}
              />
            )}
          </div>,
          document.body
        )}
    </TourContext.Provider>
  );
}
