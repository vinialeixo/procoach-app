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

  it("não renderiza nada quando o dispositivo está online", () => {
    setOnlineStatus(true);
    const { container } = render(<OfflineBanner />);
    expect(container).toBeEmptyDOMElement();
  });

  it("exibe aviso de modo offline quando a conexão cai e oculta ao retornar", () => {
    setOnlineStatus(false);
    render(<OfflineBanner />);
    expect(screen.getByRole("status")).toHaveTextContent(/Modo offline/i);

    act(() => {
      setOnlineStatus(true);
      window.dispatchEvent(new Event("online"));
    });
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });
});
