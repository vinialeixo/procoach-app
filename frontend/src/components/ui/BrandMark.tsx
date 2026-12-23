import type { SVGProps } from "react";

interface BrandMarkProps extends Omit<SVGProps<SVGSVGElement>, "children"> {
  size?: number;
  variant?: "on-dark" | "on-light" | "tile";
}

/**
 * ProCoach Brand Mark — direção 01 ("Linhagem / Pista"):
 * Letra "P" em traço contínuo de pista com ponto terracota marcando a versão/foco ativo.
 */
export function BrandMark({
  size = 24,
  variant = "on-dark",
  className,
  ...props
}: BrandMarkProps) {
  const strokeColor = variant === "on-light" ? "#0f1b2d" : "#f4f6f9";

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 96 96"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      focusable="false"
      className={className}
      {...props}
    >
      {variant === "tile" && <rect width="96" height="96" rx="22" fill="#0f1b2d" />}
      <path
        d="M28 72V34c0-7.7 6.3-14 14-14h11c11.6 0 21 8.8 21 20s-9.4 20-21 20H39"
        stroke={strokeColor}
        strokeWidth={variant === "tile" ? 9 : 11}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <circle cx="53" cy="40" r={variant === "tile" ? 6.5 : 7.5} fill="#c84b22" />
    </svg>
  );
}
