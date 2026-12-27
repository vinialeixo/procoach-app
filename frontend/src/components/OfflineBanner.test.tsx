import { act, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { OfflineBanner } from "./OfflineBanner";

const originalOnLine = navigator.onLine;

function setOnlineStatus(value: boolean) {
  Object.defineProperty(window.navigator, "onLine", {
    configurable: true,
    value,
  });
}

describe("OfflineBanner (#155)", () => {
  afterEach(() => {
    setOnlineStatus(originalOnLine);
  });

  it("mantém a região viva vazia quando o dispositivo está online", () => {
    setOnlineStatus(true);
    render(<OfflineBanner />);
    const status = screen.getByRole("status");
    expect(status).toBeEmptyDOMElement();
  });

  it("exibe aviso de modo offline quando a conexão cai e limpa ao retornar", () => {
    setOnlineStatus(false);
    render(<OfflineBanner />);
    expect(screen.getByRole("status")).toHaveTextContent(/Modo offline/i);
    expect(screen.getByRole("status")).toHaveTextContent(/último cache salvo no dispositivo/i);

    act(() => {
      setOnlineStatus(true);
      window.dispatchEvent(new Event("online"));
    });
    expect(screen.getByRole("status")).toBeEmptyDOMElement();
  });
});
