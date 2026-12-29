import { useEffect, useMemo, useRef, useState } from "react";
import { canShareFiles, copyImageBlob, copyTextWithFallback } from "@/lib/clipboard";
import {
  buildShareCardSvg,
  getShareCardFilename,
  renderShareCardPng,
  type ShareCardData,
} from "@/lib/share-card";
import { Button } from "./Button";
import { Icon } from "./Icon";
import { Modal } from "./Modal";
import "./CopySummaryButton.css";

export type SummaryLevelOption<T extends string = string> = {
  value: T;
  label: string;
};

export type SummaryWeekOption = {
  value: number | "all";
  label: string;
};

export type CopySummaryButtonProps<T extends string = string> = {
  title: string;
  versionTag?: string;
  triggerLabel?: string;
  levels: SummaryLevelOption<T>[];
  defaultLevel?: T;
  getText: (level: T, weekNumber: number | "all") => string;
  weekOptions?: SummaryWeekOption[];
  defaultWeek?: number | "all";
  getCardData?: (weekNumber: number | "all") => ShareCardData | null;
  className?: string;
};

function encodeSvgDataUrl(svg: string): string {
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
}

export function CopySummaryButton<T extends string = string>({
  title,
  versionTag,
  triggerLabel = "Copiar resumo",
  levels,
  defaultLevel,
  getText,
  weekOptions,
  defaultWeek = "all",
  getCardData,
  className = "",
}: CopySummaryButtonProps<T>) {
  const initialLevel = defaultLevel ?? levels[0]?.value;
  const [selectedLevel, setSelectedLevel] = useState<T>(initialLevel);
  const [selectedWeek, setSelectedWeek] = useState<number | "all">(defaultWeek);
  const [open, setOpen] = useState(false);
  const [activeTab, setActiveTab] = useState<"text" | "card">("text");
  const [copiedState, setCopiedState] = useState<"idle" | "copied" | "manual">("idle");
  const [cardStatus, setCardStatus] = useState<string | null>(null);
  const [cardError, setCardError] = useState<string | null>(null);
  const [cardBusy, setCardBusy] = useState(false);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  const safeLevel = levels.some((l) => l.value === selectedLevel)
    ? selectedLevel
    : initialLevel;

  const text = useMemo(
    () => getText(safeLevel, selectedWeek),
    [getText, safeLevel, selectedWeek]
  );
  const cardData = useMemo(
    () => (getCardData ? getCardData(selectedWeek) : null),
    [getCardData, selectedWeek]
  );
  const cardPreviewUrl = useMemo(() => {
    if (!cardData || !open || activeTab !== "card") return null;
    return encodeSvgDataUrl(buildShareCardSvg(cardData));
  }, [cardData, open, activeTab]);

  const charCount = text.length;
  const lineCount = text ? text.split("\n").length : 0;

  useEffect(() => {
    if (copiedState !== "copied") return;
    const timer = window.setTimeout(() => setCopiedState("idle"), 2000);
    return () => window.clearTimeout(timer);
  }, [copiedState]);

  useEffect(() => {
    if (open && copiedState === "manual") {
      textareaRef.current?.focus();
      textareaRef.current?.select();
    }
  }, [open, copiedState]);

  const shareSupported = useMemo(() => {
    if (!cardData) return false;
    try {
      const dummy = new File([""], getShareCardFilename(cardData), { type: "image/png" });
      return canShareFiles([dummy]);
    } catch {
      return false;
    }
  }, [cardData]);

  async function handleCopyText(openOnManual = true) {
    setCardError(null);
    const result = await copyTextWithFallback(text);
    if (result.ok) {
      setCopiedState("copied");
      return;
    }
    setCopiedState("manual");
    if (openOnManual) {
      setActiveTab("text");
      setOpen(true);
    }
    window.setTimeout(() => {
      textareaRef.current?.focus();
      textareaRef.current?.select();
    }, 0);
  }

  function handleSelectText() {
    textareaRef.current?.focus();
    textareaRef.current?.select();
  }

  async function handleCopyImage() {
    if (!cardData) return;
    setCardBusy(true);
    setCardStatus(null);
    setCardError(null);
    try {
      const blob = await renderShareCardPng(cardData);
      const ok = await copyImageBlob(blob);
      if (ok) {
        setCardStatus("Imagem PNG copiada para a área de transferência.");
      } else {
        setCardError("Seu navegador não permitiu copiar a imagem. Use Baixar PNG.");
      }
    } catch {
      setCardError("Não foi possível gerar o card PNG neste navegador.");
    } finally {
      setCardBusy(false);
    }
  }

  async function handleDownloadImage() {
    if (!cardData) return;
    setCardBusy(true);
    setCardStatus(null);
    setCardError(null);
    try {
      const blob = await renderShareCardPng(cardData);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = getShareCardFilename(cardData);
      document.body.appendChild(anchor);
      anchor.click();
      document.body.removeChild(anchor);
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      setCardStatus("Card PNG baixado com sucesso.");
    } catch {
      setCardError("Não foi possível baixar o card PNG neste navegador.");
    } finally {
      setCardBusy(false);
    }
  }

  async function handleShareCardAndText() {
    if (!cardData) return;
    setCardBusy(true);
    setCardStatus(null);
    setCardError(null);
    try {
      const blob = await renderShareCardPng(cardData);
      const file = new File([blob], getShareCardFilename(cardData), { type: "image/png" });
      if (canShareFiles([file])) {
        await navigator.share({
          files: [file],
          text,
          title,
        });
        setCardStatus("Compartilhamento iniciado.");
      } else {
        setCardError("Compartilhamento nativo indisponível neste dispositivo.");
      }
    } catch (error) {
      // Cancelamento do usuário no sheet de share não é erro real.
      if (error instanceof DOMException && error.name === "AbortError") {
        return;
      }
      setCardError("Não foi possível compartilhar o card com o texto.");
    } finally {
      setCardBusy(false);
    }
  }

  return (
    <div className={`pc-copy-summary no-print ${className}`.trim()}>
      <Button
        type="button"
        variant="ghost"
        fullWidth={false}
        className={`pc-copy-summary__trigger ${
          copiedState === "copied" ? "pc-copy-summary__trigger--copied" : ""
        }`.trim()}
        onClick={() => void handleCopyText(true)}
      >
        <Icon name={copiedState === "copied" ? "check" : "copy"} size={16} />
        <span>{copiedState === "copied" ? "Copiado!" : triggerLabel}</span>
      </Button>

      <Button
        type="button"
        variant="ghost"
        fullWidth={false}
        className="pc-copy-summary__preview-btn"
        aria-label={`Visualizar ${title}`}
        onClick={() => {
          setCardStatus(null);
          setCardError(null);
          setOpen(true);
        }}
      >
        <Icon name="file-text" size={16} />
        <span>Visualizar</span>
      </Button>

      <span className="sr-only" aria-live="polite">
        {copiedState === "copied"
          ? "Resumo copiado para a área de transferência."
          : copiedState === "manual"
            ? "Cópia automática indisponível. Selecione o texto manualmente."
            : ""}
      </span>

      <Modal
        open={open}
        title={title}
        onClose={() => setOpen(false)}
        className="pc-copy-summary__modal"
      >
        <div className="pc-copy-summary__header-meta">
          {versionTag && (
            <span className="pc-copy-summary__version-pill">{versionTag}</span>
          )}
          <span className="pc-copy-summary__stats">
            {charCount.toLocaleString("pt-BR")} caracteres · {lineCount}{" "}
            {lineCount === 1 ? "linha" : "linhas"}
          </span>
        </div>

        <div className="pc-copy-summary__controls">
          {levels.length > 1 && (
            <div
              className="pc-copy-summary__segmented"
              role="group"
              aria-label="Nível de detalhe do resumo"
            >
              {levels.map((level) => {
                const active = level.value === safeLevel;
                return (
                  <button
                    key={level.value}
                    type="button"
                    aria-pressed={active}
                    className={`pc-copy-summary__segment ${
                      active ? "pc-copy-summary__segment--active" : ""
                    }`.trim()}
                    onClick={() => {
                      setSelectedLevel(level.value);
                      if (copiedState === "copied") setCopiedState("idle");
                    }}
                  >
                    {level.label}
                  </button>
                );
              })}
            </div>
          )}

          {weekOptions && weekOptions.length > 1 && (
            <label className="pc-copy-summary__week-select">
              <span>Semana</span>
              <select
                value={String(selectedWeek)}
                onChange={(event) => {
                  const raw = event.target.value;
                  setSelectedWeek(raw === "all" ? "all" : Number(raw));
                  if (copiedState === "copied") setCopiedState("idle");
                }}
              >
                {weekOptions.map((opt) => (
                  <option key={String(opt.value)} value={String(opt.value)}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>

        {cardData && (
          <div
            className="pc-copy-summary__view-tabs"
            role="tablist"
            aria-label="Visualização da nota de entrega"
          >
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === "text"}
              className={`pc-copy-summary__view-tab ${
                activeTab === "text" ? "pc-copy-summary__view-tab--active" : ""
              }`.trim()}
              onClick={() => setActiveTab("text")}
            >
              <Icon name="file-text" size={16} />
              <span>Texto</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === "card"}
              className={`pc-copy-summary__view-tab ${
                activeTab === "card" ? "pc-copy-summary__view-tab--active" : ""
              }`.trim()}
              onClick={() => setActiveTab("card")}
            >
              <Icon name="image" size={16} />
              <span>Card Visual (4:5)</span>
            </button>
          </div>
        )}

        {copiedState === "manual" && (
          <p className="pc-copy-summary__notice" role="status">
            Não foi possível copiar automaticamente neste navegador. Use{" "}
            <strong>Selecionar texto</strong> e pressione Ctrl+C / Cmd+C.
          </p>
        )}

        {activeTab === "text" || !cardData ? (
          <textarea
            ref={textareaRef}
            className="pc-copy-summary__preview"
            value={text}
            readOnly
            aria-label="Prévia do resumo para WhatsApp"
          />
        ) : (
          <div className="pc-copy-summary__card-preview">
            <div className="pc-copy-summary__card-frame">
              {cardPreviewUrl && (
                <img
                  src={cardPreviewUrl}
                  alt={`Prévia do card visual ${title}`}
                  width={1080}
                  height={1350}
                />
              )}
            </div>
            <div className="pc-copy-summary__card-actions">
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                disabled={cardBusy}
                onClick={() => void handleCopyImage()}
              >
                <Icon name="copy" size={16} />
                <span>Copiar imagem</span>
              </Button>
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                disabled={cardBusy}
                onClick={() => void handleDownloadImage()}
              >
                <Icon name="download" size={16} />
                <span>Baixar PNG</span>
              </Button>
            </div>
            <span className="pc-copy-summary__stats">
              Template PNG 1080×1350 (4:5) pronto para colar ou anexar no WhatsApp.
            </span>
          </div>
        )}

        {cardStatus && (
          <p className="pc-copy-summary__feedback" role="status" aria-live="polite">
            {cardStatus}
          </p>
        )}
        {cardError && (
          <p className="pc-copy-summary__feedback pc-copy-summary__feedback--error" role="alert">
            {cardError}
          </p>
        )}

        <div className="pc-copy-summary__actions">
          {activeTab === "text" && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={handleSelectText}
            >
              Selecionar texto
            </Button>
          )}
          {cardData && shareSupported && (
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              disabled={cardBusy}
              onClick={() => void handleShareCardAndText()}
            >
              <Icon name="share" size={16} />
              <span>Compartilhar card + texto</span>
            </Button>
          )}
          <Button
            type="button"
            variant="ghost"
            fullWidth={false}
            onClick={() => setOpen(false)}
          >
            Fechar
          </Button>
          <Button
            type="button"
            variant="primary"
            fullWidth={false}
            onClick={() => void handleCopyText(false)}
          >
            <Icon name={copiedState === "copied" ? "check" : "copy"} size={16} />
            <span>{copiedState === "copied" ? "Copiado!" : "Copiar resumo"}</span>
          </Button>
        </div>
      </Modal>
    </div>
  );
}
