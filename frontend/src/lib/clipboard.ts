/**
 * Utilitários de área de transferência e compartilhamento nativo (Web Share API).
 * Sem dependências externas, com fallback em 3 camadas para texto e guarda
 * segura para ClipboardItem / navigator.canShare em navegadores sem suporte.
 */

export type CopyTextResult = {
  ok: boolean;
  method: "clipboard" | "execCommand" | "manual";
};

function copyViaExecCommand(text: string): boolean {
  if (typeof document === "undefined" || !document.body) return false;
  const textarea = document.createElement("textarea");
  textarea.value = text;
  textarea.setAttribute("readonly", "");
  textarea.style.position = "fixed";
  textarea.style.top = "-9999px";
  textarea.style.left = "-9999px";
  textarea.style.opacity = "0";
  document.body.appendChild(textarea);

  try {
    textarea.focus();
    textarea.select();
    if (typeof textarea.setSelectionRange === "function") {
      textarea.setSelectionRange(0, text.length);
    }
    return typeof document.execCommand === "function" && document.execCommand("copy");
  } catch {
    return false;
  } finally {
    document.body.removeChild(textarea);
  }
}

/**
 * Tenta copiar texto usando:
 * 1. `navigator.clipboard.writeText`
 * 2. `<textarea>` temporário + `document.execCommand("copy")`
 * 3. Retorna `{ ok: false, method: "manual" }` para seleção manual na UI.
 */
export async function copyTextWithFallback(text: string): Promise<CopyTextResult> {
  if (
    typeof navigator !== "undefined" &&
    navigator.clipboard &&
    typeof navigator.clipboard.writeText === "function"
  ) {
    try {
      await navigator.clipboard.writeText(text);
      return { ok: true, method: "clipboard" };
    } catch {
      // Continua para o fallback execCommand.
    }
  }

  if (copyViaExecCommand(text)) {
    return { ok: true, method: "execCommand" };
  }

  return { ok: false, method: "manual" };
}

/**
 * Copia um `Blob` PNG para a área de transferência usando `ClipboardItem`,
 * quando suportado pelo navegador. Retorna `false` caso não haja suporte ou
 * a permissão seja negada.
 */
export async function copyImageBlob(blob: Blob): Promise<boolean> {
  if (
    typeof navigator === "undefined" ||
    !navigator.clipboard ||
    typeof navigator.clipboard.write !== "function" ||
    typeof ClipboardItem === "undefined"
  ) {
    return false;
  }

  try {
    const mimeType = blob.type || "image/png";
    const item = new ClipboardItem({ [mimeType]: blob });
    await navigator.clipboard.write([item]);
    return true;
  } catch {
    return false;
  }
}

/**
 * Verifica com segurança se o navegador suporta compartilhamento nativo dos
 * arquivos informados (ex.: WhatsApp no mobile via Web Share API Level 2).
 */
export function canShareFiles(files: File[]): boolean {
  if (
    files.length === 0 ||
    typeof navigator === "undefined" ||
    typeof navigator.share !== "function" ||
    typeof navigator.canShare !== "function"
  ) {
    return false;
  }

  try {
    return navigator.canShare({ files });
  } catch {
    return false;
  }
}
