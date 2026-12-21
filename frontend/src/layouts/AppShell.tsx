import { ReactNode } from "react";
import { Link, NavLink, useNavigate } from "react-router-dom";
import { Button } from "@/components/ui/Button";
import { logout } from "@/lib/auth";
import "./AppShell.css";

type NavItem = { label: string; href: string };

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
            ProCoach
          </Link>
          <span className="app-shell__edition">DOSSIÊ</span>
        </div>

        {navItems.length > 0 && (
          <nav className="app-shell__nav" aria-label="Principal">
            {navItems.map((item) => (
              <NavLink
                key={item.href}
                to={item.href}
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
                <span className="app-shell__nav-label">{item.label}</span>
                <span className="app-shell__nav-dot" aria-hidden="true" />
              </NavLink>
            ))}
          </nav>
        )}

        <div className="app-shell__actions">
          {headerActions}
          <Button
            variant="ghost"
            fullWidth={false}
            onClick={() => navigate("/alterar-senha")}
          >
            Alterar senha
          </Button>
          <Button
            variant="ghost"
            fullWidth={false}
            className="app-shell__logout"
            onClick={handleLogout}
          >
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
