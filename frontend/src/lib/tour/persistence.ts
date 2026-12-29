export const TOUR_VERSION = "1";

export type TourSeenStatus = "completed" | "dismissed";

export type TourRecord = {
  status: TourSeenStatus;
  at: string;
  version: string;
};

export function tourStorageKey(userId: string): string {
  return `procoach.tour.v${TOUR_VERSION}.${userId}`;
}

export function readTourRecord(userId: string | null): TourRecord | null {
  if (!userId) return null;
  try {
    const raw = localStorage.getItem(tourStorageKey(userId));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<TourRecord>;
    if (
      (parsed.status === "completed" || parsed.status === "dismissed") &&
      typeof parsed.at === "string" &&
      parsed.version === TOUR_VERSION
    ) {
      return parsed as TourRecord;
    }
    return null;
  } catch {
    return null;
  }
}

export function hasSeenTour(userId: string | null): boolean {
  return readTourRecord(userId) !== null;
}

export function markTourSeen(
  userId: string | null,
  status: TourSeenStatus
): void {
  if (!userId) return;
  try {
    const record: TourRecord = {
      status,
      at: new Date().toISOString(),
      version: TOUR_VERSION,
    };
    localStorage.setItem(tourStorageKey(userId), JSON.stringify(record));
  } catch {
    // Ignora falha de storage em modo privado/restrito
  }
}

export function clearTourSeen(userId: string | null): void {
  if (!userId) return;
  try {
    localStorage.removeItem(tourStorageKey(userId));
  } catch {
    // Ignora falha de storage
  }
}
