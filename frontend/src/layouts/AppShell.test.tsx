import { MemoryRouter } from "react-router-dom";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { AppShell } from "./AppShell";
import { ATHLETE_NAV } from "@/lib/athlete-nav";
import { COACH_NAV } from "@/lib/coach-nav";
import { ADMIN_NAV } from "@/lib/admin-nav";

vi.mock("@/lib/auth", () => ({
  logout: vi.fn(),
}));

describe("AppShell & navigation (#211)", () => {
  it("inclui link 'Início' (/athlete) em ATHLETE_NAV e wordmark ProCoach apontando para /athlete", () => {
    render(
      <MemoryRouter>
        <AppShell navItems={ATHLETE_NAV} homeHref="/athlete">
          <div>Conteúdo</div>
        </AppShell>
      </MemoryRouter>
    );

    expect(screen.getByRole("link", { name: "Início" })).toHaveAttribute("href", "/athlete");
    expect(screen.getByRole("link", { name: "ProCoach" })).toHaveAttribute("href", "/athlete");
  });

  it("aponta wordmark ProCoach para /coach na área do coach", () => {
    render(
      <MemoryRouter>
        <AppShell navItems={COACH_NAV}>
          <div>Conteúdo</div>
        </AppShell>
      </MemoryRouter>
    );

    expect(screen.getByRole("link", { name: "ProCoach" })).toHaveAttribute("href", "/coach");
  });

  it("aponta wordmark ProCoach para /admin na área administrativa", () => {
    render(
      <MemoryRouter>
        <AppShell navItems={ADMIN_NAV}>
          <div>Conteúdo</div>
        </AppShell>
      </MemoryRouter>
    );

    expect(screen.getByRole("link", { name: "ProCoach" })).toHaveAttribute("href", "/admin");
  });
});
