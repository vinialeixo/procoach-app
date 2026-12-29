import { useEffect, useState } from "react";
import { BrandMark } from "@/components/ui/BrandMark";
import { Button } from "@/components/ui/Button";
import "./PwaInstallBanner.css";

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed" }>;
}

const DISMISS_KEY = "procoach.pwa-install-dismissed";

function isStandalone(): boolean {
  if (typeof window === "undefined") return false;
  const mediaMatch =
    typeof window.matchMedia === "function" &&
    window.matchMedia("(display-mode: standalone)").matches;
  const iosStandalone =
    "standalone" in window.navigator &&
    Boolean((window.navigator as { standalone?: boolean }).standalone);
  return mediaMatch || iosStandalone;
}

/**
 * Convite discreto de instalação do PWA para o atleta.
 * Só aparece quando o navegador dispara `beforeinstallprompt`, fora do modo
 * standalone e se o usuário não tiver dispensado nesta sessão.
 */
export function PwaInstallBanner() {
  const [deferredPrompt, setDeferredPrompt] =
    useState<BeforeInstallPromptEvent | null>(null);
  const [dismissed, setDismissed] = useState<boolean>(() => {
    try {
      return sessionStorage.getItem(DISMISS_KEY) === "1";
    } catch {
      return false;
    }
  });

  useEffect(() => {
    if (isStandalone()) return;

    function handleBeforeInstall(event: Event) {
      event.preventDefault();
      setDeferredPrompt(event as BeforeInstallPromptEvent);
    }

    function handleInstalled() {
      setDeferredPrompt(null);
    }

    window.addEventListener("beforeinstallprompt", handleBeforeInstall);
    window.addEventListener("appinstalled", handleInstalled);
    return () => {
      window.removeEventListener("beforeinstallprompt", handleBeforeInstall);
      window.removeEventListener("appinstalled", handleInstalled);
    };
  }, []);

  if (!deferredPrompt || dismissed || isStandalone()) {
    return null;
  }

  async function handleInstall() {
    if (!deferredPrompt) return;
    const promptEvent = deferredPrompt;
    try {
      await promptEvent.prompt();
      const { outcome } = await promptEvent.userChoice;
      if (outcome !== "accepted") {
        handleDismiss();
      }
    } catch {
      handleDismiss();
    } finally {
      setDeferredPrompt(null);
    }
  }

  function handleDismiss() {
    setDismissed(true);
    try {
      sessionStorage.setItem(DISMISS_KEY, "1");
    } catch {
      // ignora erro de storage em modo privado
    }
  }

  return (
    <aside className="pc-pwa-banner" aria-label="Instalar aplicativo ProCoach">
      <div className="pc-pwa-banner__info">
        <BrandMark size={36} variant="tile" />
        <div className="pc-pwa-banner__text">
          <strong className="pc-pwa-banner__title">Instale o ProCoach</strong>
          <span className="pc-pwa-banner__desc">
            Acesse treino e dieta na tela inicial, mesmo com sinal fraco na academia.
          </span>
        </div>
      </div>
      <div className="pc-pwa-banner__actions">
        <Button type="button" variant="ghost" onClick={handleDismiss}>
          Agora não
        </Button>
        <Button type="button" variant="primary" onClick={() => void handleInstall()}>
          Instalar
        </Button>
      </div>
    </aside>
  );
}
