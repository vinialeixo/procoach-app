import { useEffect, useState } from "react";
import { Icon } from "@/components/ui/Icon";
import "./OfflineBanner.css";

function readOnline(): boolean {
  if (typeof navigator === "undefined" || typeof navigator.onLine !== "boolean") {
    return true;
  }
  return navigator.onLine;
}

/**
 * Faixa discreta para atletas em academias/locais sem sinal:
 * indica que os dados exibidos vêm do cache offline do PWA (sw.js).
 */
export function OfflineBanner() {
  const [online, setOnline] = useState<boolean>(readOnline);

  useEffect(() => {
    const handleOnline = () => setOnline(true);
    const handleOffline = () => setOnline(false);

    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
    return () => {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, []);

  if (online) return null;

  return (
    <div className="pc-offline-banner" role="status" aria-live="polite">
      <Icon name="alert-triangle" size={16} />
      <span>
        <strong>Modo offline:</strong> exibindo o último treino e dieta salvos no dispositivo.
      </span>
    </div>
  );
}
