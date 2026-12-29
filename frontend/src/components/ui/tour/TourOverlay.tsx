import { buildCutoutClipPath, type Rect, type Viewport } from "@/lib/tour/positioning";

type TourOverlayProps = {
  spotlight: Rect | null;
  viewport: Viewport;
  radius?: number;
  onBackdropClick?: () => void;
};

export function TourOverlay({
  spotlight,
  viewport,
  radius = 12,
  onBackdropClick,
}: TourOverlayProps) {
  const clipPath = spotlight
    ? buildCutoutClipPath(viewport, spotlight, radius)
    : undefined;

  return (
    <>
      <div
        className="pc-tour-scrim"
        aria-hidden="true"
        style={clipPath ? { clipPath, WebkitClipPath: clipPath } : undefined}
        onClick={onBackdropClick}
      />
      {spotlight && (
        <div
          className="pc-tour-ring"
          aria-hidden="true"
          style={{
            top: spotlight.top,
            left: spotlight.left,
            width: spotlight.width,
            height: spotlight.height,
            borderRadius: radius,
          }}
        />
      )}
    </>
  );
}
