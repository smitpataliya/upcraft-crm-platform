import { useState } from 'react';

/**
 * Radix returns focus after closing only to its own Trigger, and our dialogs open from state, so
 * without this focus would drop to the top of the page. Call it in a component that mounts when
 * the dialog opens (the opener still has focus during that first render), and pass the result as
 * `onCloseAutoFocus`. If the opener is gone by then (for example its table row was removed),
 * focus goes to the main content so a keyboard user does not start again from the page top.
 */
export function useFocusReturn(callerHandler?: (event: Event) => void): (event: Event) => void {
  const [opener] = useState<Element | null>(() => document.activeElement);

  return (event: Event) => {
    callerHandler?.(event);
    if (event.defaultPrevented) {
      return;
    }
    event.preventDefault();
    if (opener instanceof HTMLElement && opener.isConnected && opener !== document.body) {
      opener.focus();
      return;
    }
    document.getElementById('main-content')?.focus();
  };
}
