import type { IconName } from "@/components/ui/Icon";

export const ATHLETE_NAV: { label: string; href: string; icon: IconName }[] = [
  { label: "Início", href: "/athlete", icon: "home" },
  { label: "Dieta", href: "/athlete/dieta", icon: "utensils" },
  { label: "Treino", href: "/athlete/treino", icon: "dumbbell" },
  { label: "Avaliações", href: "/athlete/avaliacoes", icon: "activity" },
  { label: "Preferências", href: "/athlete/avisos", icon: "bell" },
];
