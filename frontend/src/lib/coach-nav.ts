// Navegação única da área do coach: todas as páginas usam a mesma lista,
// para que nenhum link (ex.: Treinos) desapareça ao navegar entre telas.
import type { IconName } from "@/components/ui/Icon";

export const COACH_NAV: { label: string; href: string; icon: IconName }[] = [
  { label: "Painel", href: "/coach", icon: "home" },
  { label: "Atletas", href: "/coach/athletes", icon: "users" },
  { label: "Treinos e biblioteca", href: "/coach/training", icon: "dumbbell" },
];
