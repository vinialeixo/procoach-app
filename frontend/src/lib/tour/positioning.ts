export type Rect = {
  top: number;
  left: number;
  width: number;
  height: number;
};

export type Viewport = {
  width: number;
  height: number;
};

export type CardPlacement = "bottom" | "top" | "right" | "left" | "center";

export type CardPosition = {
  top: number;
  left: number;
  placement: CardPlacement;
};

const EDGE_MARGIN = 16;

function clamp(value: number, min: number, max: number): number {
  if (max < min) return min;
  return Math.min(Math.max(value, min), max);
}

/** Expande o retângulo do elemento-alvo com padding de respiro para o spotlight. */
export function computeSpotlightRect(target: Rect, padding = 8): Rect {
  return {
    top: Math.max(0, target.top - padding),
    left: Math.max(0, target.left - padding),
    width: Math.max(0, target.width + padding * 2),
    height: Math.max(0, target.height + padding * 2),
  };
}

/**
 * Gera um `clip-path: path(evenodd, ...)` que cobre todo o viewport e recorta
 * um retângulo arredondado sobre o elemento em destaque, permitindo aplicar
 * `backdrop-filter: blur()` apenas fora do alvo.
 */
export function buildCutoutClipPath(
  viewport: Viewport,
  spotlight: Rect,
  radius = 12
): string {
  const vw = Math.max(1, Math.round(viewport.width));
  const vh = Math.max(1, Math.round(viewport.height));
  const x = Math.round(spotlight.left);
  const y = Math.round(spotlight.top);
  const w = Math.max(0, Math.round(spotlight.width));
  const h = Math.max(0, Math.round(spotlight.height));
  const r = Math.max(0, Math.min(radius, Math.floor(w / 2), Math.floor(h / 2)));

  // Retângulo externo (sentido horário) + furo arredondado interno (evenodd)
  const outer = `M 0 0 H ${vw} V ${vh} H 0 Z`;
  const inner =
    `M ${x + r} ${y} ` +
    `H ${x + w - r} ` +
    `A ${r} ${r} 0 0 1 ${x + w} ${y + r} ` +
    `V ${y + h - r} ` +
    `A ${r} ${r} 0 0 1 ${x + w - r} ${y + h} ` +
    `H ${x + r} ` +
    `A ${r} ${r} 0 0 1 ${x} ${y + h - r} ` +
    `V ${y + r} ` +
    `A ${r} ${r} 0 0 1 ${x + r} ${y} Z`;

  return `path(evenodd, "${outer} ${inner}")`;
}

/**
 * Calcula a posição ideal do cartão do passo tentando `bottom → top → right → left`,
 * com fallback centralizado e clamp dentro das margens do viewport.
 */
export function computeCardPosition(
  spotlight: Rect,
  cardSize: { width: number; height: number },
  viewport: Viewport,
  gap = 14
): CardPosition {
  const maxLeft = viewport.width - cardSize.width - EDGE_MARGIN;
  const maxTop = viewport.height - cardSize.height - EDGE_MARGIN;

  const centeredLeft = clamp(
    spotlight.left + spotlight.width / 2 - cardSize.width / 2,
    EDGE_MARGIN,
    maxLeft
  );
  const centeredTop = clamp(
    spotlight.top + spotlight.height / 2 - cardSize.height / 2,
    EDGE_MARGIN,
    maxTop
  );

  // 1. Abaixo do alvo
  const bottomTop = spotlight.top + spotlight.height + gap;
  if (bottomTop + cardSize.height + EDGE_MARGIN <= viewport.height) {
    return { top: bottomTop, left: centeredLeft, placement: "bottom" };
  }

  // 2. Acima do alvo
  const topCandidate = spotlight.top - gap - cardSize.height;
  if (topCandidate >= EDGE_MARGIN) {
    return { top: topCandidate, left: centeredLeft, placement: "top" };
  }

  // 3. À direita do alvo
  const rightLeft = spotlight.left + spotlight.width + gap;
  if (rightLeft + cardSize.width + EDGE_MARGIN <= viewport.width) {
    return { top: centeredTop, left: rightLeft, placement: "right" };
  }

  // 4. À esquerda do alvo
  const leftCandidate = spotlight.left - gap - cardSize.width;
  if (leftCandidate >= EDGE_MARGIN) {
    return { top: centeredTop, left: leftCandidate, placement: "left" };
  }

  // Fallback centralizado
  return {
    top: clamp((viewport.height - cardSize.height) / 2, EDGE_MARGIN, maxTop),
    left: clamp((viewport.width - cardSize.width) / 2, EDGE_MARGIN, maxLeft),
    placement: "center",
  };
}
