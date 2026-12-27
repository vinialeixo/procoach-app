import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { PwaInstallBanner } from "./PwaInstallBanner";

function dispatchInstallPrompt(
  promptImpl: () => Promise<void> = vi.fn().mockResolvedValue(undefined),
  outcome: "accepted" | "dismissed" = "accepted"
) {
  const event = new Event("beforeinstallprompt", { cancelable: true }) as Event & {
    prompt: () => Promise<void>;
    userChoice: Promise<{ outcome: "accepted" | "dismissed" }>;
  };
  event.prompt = promptImpl;
  event.userChoice = Promise.resolve({ outcome });
  act(() => {
    window.dispatchEvent(event);
  });
  return event;
}

describe("PwaInstallBanner (#155)", () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    Object.defineProperty(window, "matchMedia", {
      configurable: true,
      value: undefined,
    });
  });

  it("não exibe banner sem evento beforeinstallprompt", () => {
    const { container } = render(<PwaInstallBanner />);
    expect(container).toBeEmptyDOMElement();
  });

  it("exibe banner quando beforeinstallprompt dispara e permite dispensar", () => {
    render(<PwaInstallBanner />);
    dispatchInstallPrompt();

    expect(screen.getByRole("complementary", { name: /Instalar aplicativo ProCoach/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Agora não" }));
    expect(screen.queryByRole("complementary", { name: /Instalar aplicativo ProCoach/i })).not.toBeInTheDocument();
    expect(sessionStorage.getItem("procoach.pwa-install-dismissed")).toBe("1");
  });

  it("não exibe banner em modo standalone", () => {
    Object.defineProperty(window, "matchMedia", {
      configurable: true,
      value: vi.fn().mockReturnValue({ matches: true }),
    });
    const { container } = render(<PwaInstallBanner />);
    dispatchInstallPrompt();
    expect(container).toBeEmptyDOMElement();
  });

  it("limpa o prompt quando prompt() lança erro", async () => {
    const failingPrompt = vi.fn().mockRejectedValue(new Error("blocked"));
    render(<PwaInstallBanner />);
    dispatchInstallPrompt(failingPrompt);

    fireEvent.click(screen.getByRole("button", { name: "Instalar" }));

    await waitFor(() => {
      expect(failingPrompt).toHaveBeenCalledTimes(1);
      expect(screen.queryByRole("complementary", { name: /Instalar aplicativo ProCoach/i })).not.toBeInTheDocument();
    });
  });
});
