import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import { AppShell } from "@/layouts/AppShell";
import { COACH_NAV } from "@/lib/coach-nav";
import { DataTable, Column } from "@/components/ui/DataTable";
import { AthleteAccessBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { Button } from "@/components/ui/Button";
import { ButtonLink } from "@/components/ui/ButtonLink";
import { Modal } from "@/components/ui/Modal";
import { StateMessage } from "@/components/ui/StateMessage";
import { TableSkeleton } from "@/components/ui/Skeleton";
import {
  getAthleteAccessStatus,
  GOAL_LABEL,
  useAthletes,
  Athlete,
  AthleteStatus,
} from "@/lib/athletes";
import { AthleteInvitesSection } from "./AthleteInvitesSection";
import { InviteAthleteModal } from "./InviteAthleteModal";
import "./AthleteList.css";

// T-022 — Listagem de atletas (US-003). Persona: Coach.
// Exibe nome, status e objetivo; filtro por status; só aparece o que a API
// retornar (isolamento multi-tenant é do backend — RN-01, o front não filtra
// por coach).

const STATUS_OPTIONS: { value: "" | AthleteStatus; label: string }[] = [
  { value: "", label: "Todos os status" },
  { value: "ACTIVE", label: "Ativo" },
  { value: "PAUSED", label: "Pausado" },
  { value: "FINISHED", label: "Finalizado" },
];

function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export function AthleteListPage() {
  const navigate = useNavigate();
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const [statusFilter, setStatusFilter] = useState<"" | AthleteStatus>("");
  const [search, setSearch] = useState("");
  const [sortBy, setSortBy] = useState<"name-asc" | "name-desc" | "status" | "goal">("name-asc");
  const [inviteAthleteId, setInviteAthleteId] = useState<string | null>(null);
  const [manageInvitesAthleteId, setManageInvitesAthleteId] = useState<string | null>(null);
  const { data: athletes, isLoading, isError, refetch } = useAthletes(
    statusFilter || undefined
  );

  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key !== "/" || event.ctrlKey || event.metaKey || event.altKey) return;
      const target = event.target as HTMLElement | null;
      const tag = target?.tagName?.toLowerCase();
      if (tag === "input" || tag === "textarea" || tag === "select" || target?.isContentEditable) {
        return;
      }
      event.preventDefault();
      searchInputRef.current?.focus();
    }
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);

  const inviteAthlete = useMemo(
    () => (athletes ?? []).find((a) => a.id === inviteAthleteId) ?? null,
    [athletes, inviteAthleteId]
  );
  const manageInvitesAthlete = useMemo(
    () => (athletes ?? []).find((a) => a.id === manageInvitesAthleteId) ?? null,
    [athletes, manageInvitesAthleteId]
  );

  const columns: Column<Athlete>[] = useMemo(
    () => [
      {
        key: "name",
        header: "Nome",
        render: (a) => (
          <span className="athlete-list__person">
            <span className="athlete-list__avatar" aria-hidden="true">
              {getInitials(a.name)}
            </span>
            <span className="athlete-list__person-name">{a.name}</span>
          </span>
        ),
      },
      { key: "status", header: "Status", render: (a) => <StatusBadge status={a.status} /> },
      { key: "access", header: "Acesso", render: (a) => <AthleteAccessBadge athlete={a} /> },
      { key: "goal", header: "Objetivo", render: (a) => GOAL_LABEL[a.goal] },
      {
        key: "actions",
        header: "Ações",
        render: (a) => {
          const accessStatus = getAthleteAccessStatus(a);
          if (accessStatus === "HAS_ACCESS") {
            return (
              <span className="athlete-list__open-hint">Abrir ficha &rarr;</span>
            );
          }
          if (accessStatus === "INVITE_PENDING") {
            return (
              <Button
                type="button"
                variant="ghost"
                className="athlete-list__row-action"
                onClick={(event) => {
                  event.stopPropagation();
                  setManageInvitesAthleteId(a.id);
                }}
              >
                Gerenciar convite
              </Button>
            );
          }
          return (
            <Button
              type="button"
              variant="ghost"
              className="athlete-list__row-action"
              onClick={(event) => {
                event.stopPropagation();
                setInviteAthleteId(a.id);
              }}
            >
              Convidar
            </Button>
          );
        },
      },
    ],
    []
  );

  const hasFilters = search.trim() !== "" || statusFilter !== "";
  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();
    const list = (athletes ?? []).filter((a) => a.name.toLowerCase().includes(query));
    return [...list].sort((a, b) => {
      if (sortBy === "name-desc") return b.name.localeCompare(a.name, "pt-BR");
      if (sortBy === "status") return a.status.localeCompare(b.status);
      if (sortBy === "goal") {
        return (GOAL_LABEL[a.goal] ?? a.goal).localeCompare(
          GOAL_LABEL[b.goal] ?? b.goal,
          "pt-BR"
        );
      }
      return a.name.localeCompare(b.name, "pt-BR");
    });
  }, [athletes, search, sortBy]);

  return (
    <AppShell navItems={COACH_NAV}>
      <div className="athlete-list">
        <div className="athlete-list__header">
          <h1 className="athlete-list__title">Atletas</h1>
          <ButtonLink to="/coach/athletes/new" className="athlete-list__new">Novo atleta</ButtonLink>
        </div>

        <div className="athlete-list__toolbar">
          <div className="athlete-list__search-wrap">
            <input
              ref={searchInputRef}
              type="search"
              className="athlete-list__search"
              placeholder="Buscar por nome (pressione /)"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Escape" && search !== "") {
                  e.stopPropagation();
                  setSearch("");
                }
              }}
              aria-label="Buscar por nome"
            />
            {search !== "" && (
              <button
                type="button"
                className="athlete-list__search-clear"
                onClick={() => {
                  setSearch("");
                  searchInputRef.current?.focus();
                }}
                aria-label="Limpar busca"
              >
                ×
              </button>
            )}
          </div>
          <select
            className="athlete-list__filter"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as "" | AthleteStatus)}
            aria-label="Filtrar por status"
          >
            {STATUS_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
          <select
            className="athlete-list__filter"
            value={sortBy}
            onChange={(e) =>
              setSortBy(e.target.value as "name-asc" | "name-desc" | "status" | "goal")
            }
            aria-label="Ordenar atletas"
          >
            <option value="name-asc">Nome (A–Z)</option>
            <option value="name-desc">Nome (Z–A)</option>
            <option value="status">Status</option>
            <option value="goal">Objetivo</option>
          </select>
          {hasFilters && (
            <Button
              type="button"
              variant="ghost"
              onClick={() => {
                setSearch("");
                setStatusFilter("");
              }}
            >
              Limpar filtros
            </Button>
          )}
        </div>
        {!isLoading && !isError && (
          <p className="athlete-list__count" aria-live="polite">
            Exibindo {filtered.length} de {athletes?.length ?? 0} atleta(s)
          </p>
        )}

        {isError ? (
          <StateMessage kind="error" description="Não foi possível carregar os atletas." onRetry={() => refetch()} />
        ) : isLoading ? (
          <TableSkeleton rows={6} columns={5} label="Carregando atletas…" />
        ) : (
          <DataTable
            columns={columns}
            rows={filtered}
            rowKey={(a) => a.id}
            caption="Atletas"
            empty={
              hasFilters ? (
                <>
                  <p>Nenhum atleta encontrado para este filtro.</p>
                  <Button
                    type="button"
                    variant="ghost"
                    onClick={() => {
                      setSearch("");
                      setStatusFilter("");
                    }}
                  >
                    Limpar filtros
                  </Button>
                </>
              ) : (
                <>
                  <p>Você ainda não cadastrou nenhum atleta.</p>
                  <Link to="/coach/athletes/new">Cadastrar primeiro atleta</Link>
                </>
              )
            }
            onRowClick={(a) => navigate(`/coach/athletes/${a.id}`)}
          />
        )}
      </div>

      <Modal
        open={Boolean(manageInvitesAthlete)}
        title={
          manageInvitesAthlete
            ? `Convite de ${manageInvitesAthlete.name}`
            : "Gerenciar convite"
        }
        onClose={() => setManageInvitesAthleteId(null)}
      >
        {manageInvitesAthlete && (
          <AthleteInvitesSection
            athlete={manageInvitesAthlete}
            onOpenInviteModal={() => {
              const id = manageInvitesAthlete.id;
              setManageInvitesAthleteId(null);
              setInviteAthleteId(id);
            }}
          />
        )}
      </Modal>

      <InviteAthleteModal
        open={Boolean(inviteAthlete)}
        athleteId={inviteAthlete?.id ?? ""}
        athleteName={inviteAthlete?.name ?? ""}
        defaultEmail={inviteAthlete?.email ?? inviteAthlete?.pendingInvite?.email}
        onClose={() => setInviteAthleteId(null)}
      />
    </AppShell>
  );
}
