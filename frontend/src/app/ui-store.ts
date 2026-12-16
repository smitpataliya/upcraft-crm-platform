import { create } from 'zustand';

interface UiStoreState {
  isMobileSidebarOpen: boolean;
  setMobileSidebarOpen: (nextOpen: boolean) => void;
  toggleMobileSidebar: () => void;
}

/**
 * Minimal Zustand store for transient shell UI state (mobile/tablet sidebar drawer).
 */
export const useUiStore = create<UiStoreState>((setState) => ({
  isMobileSidebarOpen: false,
  setMobileSidebarOpen: (nextOpen: boolean) => setState({ isMobileSidebarOpen: nextOpen }),
  toggleMobileSidebar: () =>
    setState((previousState) => ({ isMobileSidebarOpen: !previousState.isMobileSidebarOpen })),
}));
