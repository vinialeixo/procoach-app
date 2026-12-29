import { beforeEach, describe, expect, it } from "vitest";
import {
  clearTourSeen,
  hasSeenTour,
  markTourSeen,
  readTourRecord,
  TOUR_VERSION,
} from "./persistence";
import {
  buildCutoutClipPath,
  computeCardPosition,
  computeSpotlightRect,
} from "./positioning";
import {
  isTourAutoEligible,
  navTourId,
  TOUR_STEPS_BY_ROLE,
} from "./definitions";

describe("tour persistence (#341)", () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it("marca como visto por usuário (sub) separando completed e dismissed", () => {
    expect(hasSeenTour("user-a")).toBe(false);
    expect(hasSeenTour(null)).toBe(false);

    markTourSeen("user-a", "dismissed");
    expect(hasSeenTour("user-a")).toBe(true);
    expect(hasSeenTour("user-b")).toBe(false);
    expect(readTourRecord("user-a")?.status).toBe("dismissed");
    expect(readTourRecord("user-a")?.version).toBe(TOUR_VERSION);

    markTourSeen("user-b", "completed");
    expect(readTourRecord("user-b")?.status).toBe("completed");

    clearTourSeen("user-a");
    expect(hasSeenTour("user-a")).toBe(false);
    expect(hasSeenTour("user-b")).toBe(true);
  });

  it("ignora registros corrompidos ou de outra versão", () => {
    localStorage.setItem(`procoach.tour.v${TOUR_VERSION}.user-x`, "{invalid");
    expect(hasSeenTour("user-x")).toBe(false);

    localStorage.setItem(
      `procoach.tour.v${TOUR_VERSION}.user-y`,
      JSON.stringify({ status: "completed", at: "2026-01-01", version: "0" })
    );
    expect(hasSeenTour("user-y")).toBe(false);
  });
});

describe("tour positioning (#341)", () => {
  const viewport = { width: 1280, height: 800 };
  const card = { width: 340, height: 200 };

  it("expande o retângulo do spotlight sem coordenadas negativas", () => {
    expect(
      computeSpotlightRect({ top: 4, left: 2, width: 100, height: 40 }, 8)
    ).toEqual({ top: 0, left: 0, width: 116, height: 56 });
  });

  it("gera clip-path evenodd válido com recorte arredondado", () => {
    const clip = buildCutoutClipPath(
      viewport,
      { top: 100, left: 200, width: 300, height: 80 },
      12
    );
    expect(clip).toMatch(/^path\(evenodd, "M 0 0 H 1280 V 800 H 0 Z M 212 100/);
  });

  it("posiciona abaixo por padrão e faz flip para cima quando não cabe embaixo", () => {
    const below = computeCardPosition(
      { top: 100, left: 400, width: 200, height: 60 },
      card,
      viewport
    );
    expect(below.placement).toBe("bottom");
    expect(below.top).toBe(174);

    const above = computeCardPosition(
      { top: 680, left: 400, width: 200, height: 60 },
      card,
      viewport
    );
    expect(above.placement).toBe("top");
    expect(above.top).toBe(466);
  });

  it("faz clamp horizontal dentro das margens do viewport", () => {
    const nearLeft = computeCardPosition(
      { top: 100, left: 4, width: 40, height: 40 },
      card,
      viewport
    );
    expect(nearLeft.left).toBe(16);

    const nearRight = computeCardPosition(
      { top: 100, left: 1220, width: 40, height: 40 },
      card,
      viewport
    );
    expect(nearRight.left).toBe(1280 - 340 - 16);
  });
});

describe("tour definitions (#341)", () => {
  it("libera disparo automático apenas na home do papel e bloqueia rotas sensíveis", () => {
    expect(isTourAutoEligible("/coach", "COACH", false)).toBe(true);
    expect(isTourAutoEligible("/athlete", "ATHLETE", false)).toBe(true);
    expect(isTourAutoEligible("/admin", "ADMIN", false)).toBe(true);

    expect(isTourAutoEligible("/admin", "ADMIN", true)).toBe(false);
    expect(isTourAutoEligible("/login", "COACH", false)).toBe(false);
    expect(isTourAutoEligible("/convite/abc", "ATHLETE", false)).toBe(false);
    expect(isTourAutoEligible("/alterar-senha", "COACH", false)).toBe(false);
    expect(isTourAutoEligible("/coach/athletes", "COACH", false)).toBe(false);
    expect(isTourAutoEligible("/coach", null, false)).toBe(false);
  });

  it("gera ids de nav consistentes e mantém roteiros para os 3 papéis", () => {
    expect(navTourId("/coach/athletes")).toBe("nav-coach-athletes");
    expect(navTourId("/athlete/dieta")).toBe("nav-athlete-dieta");
    expect(TOUR_STEPS_BY_ROLE.COACH.length).toBeGreaterThanOrEqual(5);
    expect(TOUR_STEPS_BY_ROLE.ATHLETE.length).toBeGreaterThanOrEqual(5);
    expect(TOUR_STEPS_BY_ROLE.ADMIN.length).toBeGreaterThanOrEqual(4);
  });
});
