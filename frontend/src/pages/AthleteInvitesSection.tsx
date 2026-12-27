import { useState } from "react";
import { type Athlete } from "@/lib/athletes";
import { AthleteAccessBadge } from "@/components/ui/StatusBadge";
import { Button } from "@/components/ui/Button";
import { Modal } from "@/components/ui/Modal";
import { StateMessage } from "@/components/ui/StateMessage";
import { Skeleton } from "@/components/ui/Skeleton";
import { copyTextWithFallback } from "@/lib/clipboard";
import { formatInviteNote } from "@/lib/whatsapp-summary";
import {
  formatInviteExpiration,
  getCachedInvitePath,
  inviteUrl,
  useAthleteInvites,
  useRevokeAthleteInvite,
  type AthleteInvite,
} from "@/lib/invites";
import "./AthleteInvitesSection.css";

type Props = {
  athlete: Athlete;
  onOpenInviteModal: () => void;
};

export function AthleteInvitesSection({ athlete, onOpenInviteModal }: Props) {
  const { data: serverInvites, isLoading } = useAthleteInvites(athlete.id);
  const revokeMutation = useRevokeAthleteInvite(athlete.id);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [copiedNoteId, setCopiedNoteId] = useState<string | null>(null);
  const [revokeError, setRevokeError] = useState<string | null>(null);
  const [revokingInvite, setRevokingInvite] = useState<AthleteInvite | null>(null);
  const [showReissueConfirm, setShowReissueConfirm] = useState(false);

  // A listagem do backend (T-077) já inclui os convites pendentes com status
  // PENDING; sem fallback defensivo — o contrato é a fonte de verdade.
  const pendingInvites: AthleteInvite[] = (serverInvites ?? []).filter(
    (inv) => inv.status === "PENDING"
  );

  const cachedPath = getCachedInvitePath(athlete.id);
  const hasPendingInviteButNoLink = pendingInvites.length > 0 && !cachedPath;

  async function handleCopy() {
    // O token nunca volta na listagem; o link só existe no momento da criação
    // (resposta do POST /auth/invites, guardada em sessionStorage).
    if (!cachedPath) return;
    const result = await copyTextWithFallback(inviteUrl({ invitePath: cachedPath }));
    if (result.ok) {
      setCopiedId(cachedPath);
      setCopiedNoteId(null);
      setTimeout(() => setCopiedId(null), 3000);
    } else {
      setCopiedId(null);
    }
  }

  async function handleCopyNote(invite: AthleteInvite) {
    if (!cachedPath) return;
    const note = formatInviteNote({
      athleteName: athlete.name,
      email: invite.email,
      invitePath: cachedPath,
      expiresAt: invite.expiresAt,
    });
    const result = await copyTextWithFallback(note);
    if (result.ok) {
      setCopiedNoteId(invite.id);
      setCopiedId(null);
      setTimeout(() => setCopiedNoteId(null), 3000);
    } else {
      setCopiedNoteId(null);
    }
  }

  function handleRequestRevoke(invite: AthleteInvite) {
    setRevokeError(null);
    setRevokingInvite(invite);
  }

  function handleCancelRevoke() {
    if (revokeMutation.isPending) return;
    setRevokingInvite(null);
    setRevokeError(null);
  }

  async function handleConfirmRevoke() {
    if (!revokingInvite) return;
    setRevokeError(null);
    try {
      await revokeMutation.mutateAsync(revokingInvite.id);
      setRevokingInvite(null);
    } catch {
      setRevokeError("Não foi possível revogar o convite. Tente novamente.");
    }
  }

  function handleReissueConfirm() {
    setShowReissueConfirm(true);
  }

  function handleReissueCancel() {
    setShowReissueConfirm(false);
  }

  function handleReissueProceed() {
    setShowReissueConfirm(false);
    onOpenInviteModal();
  }

  return (
    <section
      className={`athlete-invites${athlete.hasCredential ? " athlete-invites--compact" : ""}`}
      aria-labelledby="athlete-invites-title"
    >
      <div className="athlete-invites__header">
        <div className="athlete-invites__title-wrap">
          <h2 id="athlete-invites-title" className="athlete-invites__title">
            Acesso ao aplicativo
          </h2>
          {!athlete.hasCredential && <AthleteAccessBadge athlete={athlete} />}
        </div>
        {!athlete.hasCredential && (
          <Button
            type="button"
            variant="ghost"
            onClick={hasPendingInviteButNoLink ? handleReissueConfirm : onOpenInviteModal}
          >
            {pendingInvites.length > 0 ? "Gerar novo convite" : "Convidar para o app"}
          </Button>
        )}
      </div>

      <div className="athlete-invites__content">
        {athlete.hasCredential ? (
          <p className="athlete-invites__success">
            Atleta possui credencial ativa e acesso liberado ao aplicativo.
          </p>
        ) : isLoading ? (
          <div role="status" aria-busy="true">
            <span className="sr-only">Carregando estado de convites…</span>
            <Skeleton height={38} width="60%" />
          </div>
        ) : pendingInvites.length > 0 ? (
          <div className="athlete-invites__list">
            {hasPendingInviteButNoLink && (
              <StateMessage
                kind="info"
                title="Link do convite não disponível"
                description={
                  <>
                    O link de convite só é exibido uma vez — na criação. Após recarregar a
                    página ou trocar de sessão, o link não pode mais ser recuperado.
                    <br />
                    <br />
                    Use <strong>Gerar novo convite</strong> para emitir um novo link.
                    Isso revogará automaticamente o convite pendente atual.
                  </>
                }
              />
            )}
            {pendingInvites.map((inv) => {
              const canCopy = Boolean(cachedPath);
              return (
                <div key={inv.id} className="athlete-invites__active-card">
                  <div className="athlete-invites__item-info">
                    <span className="athlete-invites__item-email">
                      Convite pendente: {inv.email}
                    </span>
                    <span className="athlete-invites__item-meta">
                      Expira em: {formatInviteExpiration(inv.expiresAt)}
                    </span>
                  </div>
                  <div className="athlete-invites__item-actions">
                    <span className="sr-only" aria-live="polite">
                      {copiedId
                        ? "Link do convite copiado."
                        : copiedNoteId === inv.id
                          ? "Nota de convite copiada."
                          : ""}
                    </span>
                    {canCopy && (
                      <>
                        <Button
                          type="button"
                          variant="ghost"
                          onClick={() => void handleCopyNote(inv)}
                        >
                          {copiedNoteId === inv.id ? "Nota copiada!" : "Copiar nota de convite"}
                        </Button>
                        <Button
                          type="button"
                          variant="ghost"
                          onClick={() => void handleCopy()}
                        >
                          {copiedId ? "Link copiado!" : "Copiar link"}
                        </Button>
                      </>
                    )}
                    <Button
                      type="button"
                      variant="ghost"
                      onClick={() => handleRequestRevoke(inv)}
                      loading={revokeMutation.isPending && revokingInvite?.id === inv.id}
                    >
                      Revogar convite
                    </Button>
                  </div>
                </div>
              );
            })}
            {revokeError && !revokingInvite && (
              <p className="athlete-invites__error" role="alert">
                {revokeError}
              </p>
            )}

            {/* Confirmação de reemissão (reissue) em um passo — T-098 */}
            {showReissueConfirm && (
              <StateMessage
                kind="warning"
                title="Gerar novo convite?"
                description={
                  <>
                    Isso revogará o convite pendente atual e criará um novo link.
                    O atleta deverá usar o novo link — o anterior deixará de funcionar.
                    <br />
                    <br />
                    Tem certeza que deseja prosseguir?
                  </>
                }
                actions={
                  <div style={{ display: "flex", gap: "var(--space-2)", marginTop: "var(--space-3)" }}>
                    <Button type="button" variant="ghost" onClick={handleReissueCancel}>
                      Cancelar
                    </Button>
                    <Button type="button" onClick={handleReissueProceed}>
                      Sim, gerar novo convite
                    </Button>
                  </div>
                }
              />
            )}
          </div>
        ) : (
          <div className="athlete-invites__empty">
            <p>
              O atleta ainda não tem acesso nem convite pendente. Gere um convite para permitir
              que ele visualize treinos, dietas e avaliações.
            </p>
          </div>
        )}
      </div>
      <Modal
        open={Boolean(revokingInvite)}
        title="Revogar convite"
        onClose={handleCancelRevoke}
      >
        <p>
          Deseja realmente revogar o convite pendente para{" "}
          <strong>{revokingInvite?.email}</strong>? O link atual deixará de funcionar
          imediatamente.
        </p>
        {revokeError && (
          <p className="athlete-invites__error" role="alert">
            {revokeError}
          </p>
        )}
        <div className="pc-modal__actions">
          <Button
            type="button"
            variant="ghost"
            onClick={handleCancelRevoke}
            disabled={revokeMutation.isPending}
          >
            Cancelar
          </Button>
          <Button
            type="button"
            onClick={handleConfirmRevoke}
            loading={revokeMutation.isPending}
          >
            Revogar convite
          </Button>
        </div>
      </Modal>
    </section>
  );
}
