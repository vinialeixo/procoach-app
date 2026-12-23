// Navegação única da área do administrador (T-107).
import type { IconName } from "@/components/ui/Icon";

export const ADMIN_NAV: { label: string; href: string; icon: IconName }[] = [
  { label: "Painel", href: "/admin", icon: "home" },
  { label: "Coaches", href: "/admin/coaches", icon: "users" },
  { label: "Administradores", href: "/admin/admins", icon: "shield" },
];
