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

  return (
    <div
      className={online ? "sr-only" : "pc-offline-banner"}
      role="status"
      aria-live="polite"
    >
      {!online && (
        <>
          <Icon name="alert-triangle" size={16} />
          <span>
            <strong>Modo offline:</strong> alguns dados podem vir do último cache salvo no dispositivo.
          </span>
        </>
      )}
    </div>
  );
}
