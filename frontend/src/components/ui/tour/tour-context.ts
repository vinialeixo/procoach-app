import { createContext, useContext } from "react";

export type TourContextValue = {
  isOpen: boolean;
  startTour: (options?: { showWelcome?: boolean }) => void;
  closeTour: () => void;
};

export const TourContext = createContext<TourContextValue>({
  isOpen: false,
  startTour: () => {},
  closeTour: () => {},
});

export function useTour(): TourContextValue {
  return useContext(TourContext);
}
