import { useEffect, useRef, useState } from "react";

function prefersReducedMotion(): boolean {
  if (typeof window === "undefined" || typeof window.matchMedia !== "function") {
    return true;
  }
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

/**
 * Interpola um inteiro até `target` com ease-out exponencial suave.
 * Respeita `prefers-reduced-motion: reduce` e atualiza de forma segura em testes/SSR.
 */
export function useAnimatedNumber(target: number, durationMs = 420): number {
  const reduced = prefersReducedMotion();
  const [display, setDisplay] = useState<number>(reduced ? target : 0);
  const fromRef = useRef<number>(reduced ? target : 0);

  useEffect(() => {
    if (reduced || typeof requestAnimationFrame !== "function") {
      fromRef.current = target;
      return;
    }

    const startValue = fromRef.current;
    const delta = target - startValue;
    if (delta === 0) {
      return;
    }

    const start = performance.now();
    let frameId = 0;

    function tick(now: number) {
      const progress = Math.min(1, (now - start) / durationMs);
      const eased = 1 - Math.pow(1 - progress, 3);
      const next = Math.round(startValue + delta * eased);
      fromRef.current = next;
      setDisplay(next);

      if (progress < 1) {
        frameId = requestAnimationFrame(tick);
      } else {
        fromRef.current = target;
      }
    }

    frameId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frameId);
  }, [target, durationMs, reduced]);

  return reduced || typeof requestAnimationFrame !== "function" ? target : display;
}
