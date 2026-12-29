import { ReactNode } from "react";
import { Link, NavLink, useNavigate } from "react-router-dom";
import { BrandMark } from "@/components/ui/BrandMark";
import { Button } from "@/components/ui/Button";
import { Icon, type IconName } from "@/components/ui/Icon";
import { useTour } from "@/components/ui/tour/tour-context";
import { logout } from "@/lib/auth";
import { navTourId } from "@/lib/tour/definitions";
import "./AppShell.css";

type NavItem = { label: string; href: string; icon?: IconName };

function inferNavIcon(href: string): IconName {
  if (href.includes("athletes") || href.includes("coaches")) return "users";
  if (href.includes("admins")) return "shield";
  if (href.includes("training") || href.includes("treino")) return "dumbbell";
  if (href.includes("dieta")) return "utensils";
  if (href.includes("avaliacoes")) return "activity";
  if (href.includes("avisos")) return "bell";
  return "home";
}

export function AppShell({
  navItems,
  homeHref,
  headerActions,
  children,
}: {
  navItems: NavItem[];
  homeHref?: string;
  headerActions?: ReactNode;
  children: ReactNode;
}) {
  const navigate = useNavigate();
  const { startTour } = useTour();
  const resolvedHomeHref =
    homeHref ??
    (navItems[0]?.href.startsWith("/coach")
      ? "/coach"
      : navItems[0]?.href.startsWith("/athlete")
        ? "/athlete"
        : navItems[0]?.href.startsWith("/admin")
          ? "/admin"
          : "/");

  function handleLogout() {
    logout();
    navigate("/login", { replace: true });
  }

  return (
    <div className="app-shell">
      <a className="skip-link" href="#conteudo">
        Pular para o conteúdo
      </a>

      <aside className="app-shell__rail">
        <div className="app-shell__brand-row">
          <Link to={resolvedHomeHref} className="app-shell__wordmark">
            <BrandMark size={24} variant="on-dark" />
            ProCoach
          </Link>
          <span className="app-shell__edition">DOSSIÊ</span>
        </div>

        {navItems.length > 0 && (
          <nav className="app-shell__nav" aria-label="Principal">
            {navItems.map((item) => {
              const iconName = item.icon ?? inferNavIcon(item.href);
              return (
                <NavLink
                  key={item.href}
                  to={item.href}
                  data-tour={navTourId(item.href)}
                  end={
                    item.href === "/coach" ||
                    item.href === "/athlete" ||
                    item.href === "/admin"
                  }
                  className={({ isActive }) =>
                    isActive
                      ? "app-shell__nav-link app-shell__nav-link--active"
                      : "app-shell__nav-link"
                  }
                >
                  <span className="app-shell__nav-main">
                    <Icon name={iconName} size={17} className="app-shell__nav-icon" />
                    <span className="app-shell__nav-label">{item.label}</span>
                  </span>
                  <span className="app-shell__nav-dot" aria-hidden="true" />
                </NavLink>
              );
            })}
          </nav>
        )}

        <div className="app-shell__actions">
          {headerActions}
          <Button
            variant="ghost"
            fullWidth={false}
            data-tour="rail-tour-replay"
            className="app-shell__tour-btn"
            aria-label="Rever tour"
            onClick={() => startTour({ showWelcome: false })}
          >
            <Icon name="compass" size={16} />
            <span className="app-shell__tour-label">Rever tour</span>
          </Button>
          <Button
            variant="ghost"
            fullWidth={false}
            className="app-shell__password-btn"
            aria-label="Alterar senha"
            onClick={() => navigate("/alterar-senha")}
          >
            <Icon name="key" size={16} className="app-shell__password-icon" />
            <span className="app-shell__password-label">Alterar senha</span>
          </Button>
          <Button
            variant="ghost"
            fullWidth={false}
            className="app-shell__logout"
            onClick={handleLogout}
          >
            <Icon name="log-out" size={16} />
            Sair
          </Button>
        </div>
      </aside>

      <main id="conteudo" className="app-shell__content">
        {children}
      </main>
    </div>
  );
}
