import { useEffect, useEffectEvent, useRef, type RefObject } from 'react';

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(', ');

/** Module-level stack ensuring only the topmost open dialog handles Escape and Tab. */
const dialogStack: symbol[] = [];
let previousOverflow = '';

function isElementVisibleAndEnabled(el: HTMLElement, root: HTMLElement): boolean {
  if (el.matches(':disabled, input[type="hidden"]')) {
    return false;
  }
  if (el.getAttribute('tabindex') === '-1' || el.tabIndex < 0) {
    return false;
  }

  let current: HTMLElement | null = el;
  while (current) {
    if (
      current.hasAttribute('hidden') ||
      current.hasAttribute('inert') ||
      current.getAttribute('aria-hidden') === 'true'
    ) {
      return false;
    }
    const style = window.getComputedStyle(current);
    if (style.display === 'none' || style.visibility === 'hidden') {
      return false;
    }
    if (current === root) {
      break;
    }
    current = current.parentElement;
  }

  return true;
}

function getFocusableElements(container: HTMLElement): HTMLElement[] {
  return Array.from(container.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)).filter((el) =>
    isElementVisibleAndEnabled(el, container)
  );
}

export interface UseDialogFocusOptions {
  open: boolean;
  onClose: () => void;
  closeOnEsc?: boolean;
  initialFocusRef?: RefObject<HTMLElement | null>;
}

/**
 * Manages dialog accessibility with a module-level dialog stack:
 * saves previous focus, moves focus inside on open, traps Tab / Shift+Tab
 * for the topmost dialog only, handles Escape, locks body scroll,
 * and restores focus when closed or unmounted.
 */
export function useDialogFocus({
  open,
  onClose,
  closeOnEsc = true,
  initialFocusRef,
}: UseDialogFocusOptions): RefObject<HTMLDivElement | null> {
  const panelRef = useRef<HTMLDivElement | null>(null);
  const handleEscape = useEffectEvent((event: KeyboardEvent) => {
    if (!closeOnEsc) return;
    event.preventDefault();
    event.stopPropagation();
    onClose();
  });

  useEffect(() => {
    if (!open) return;

    const dialogId = Symbol('dialog');
    if (!dialogStack.length) previousOverflow = document.body.style.overflow;
    dialogStack.push(dialogId);

    const previousFocus =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    document.body.style.overflow = 'hidden';

    const panel = panelRef.current;
    if (panel) {
      const target = initialFocusRef?.current;
      if (target && panel.contains(target) && isElementVisibleAndEnabled(target, panel)) {
        target.focus();
      } else {
        const focusables = getFocusableElements(panel);
        if (focusables.length > 0) {
          focusables[0].focus();
        } else {
          panel.focus();
        }
      }
    }

    const handleKeyDown = (event: KeyboardEvent) => {
      if (dialogStack[dialogStack.length - 1] !== dialogId) {
        return;
      }

      const currentPanel = panelRef.current;
      if (!currentPanel) return;

      if (event.key === 'Escape') {
        handleEscape(event);
        return;
      }

      if (event.key !== 'Tab') return;

      const focusables = getFocusableElements(currentPanel);
      if (focusables.length === 0) {
        event.preventDefault();
        currentPanel.focus();
        return;
      }

      event.preventDefault();
      const index = focusables.findIndex((element) => element === document.activeElement);
      const next = event.shiftKey
        ? (Math.max(0, index) - 1 + focusables.length) % focusables.length
        : (index + 1) % focusables.length;
      focusables[next].focus();
    };

    document.addEventListener('keydown', handleKeyDown);

    return () => {
      const stackIdx = dialogStack.lastIndexOf(dialogId);
      const wasTop = stackIdx === dialogStack.length - 1;
      if (stackIdx !== -1) {
        dialogStack.splice(stackIdx, 1);
      }
      document.removeEventListener('keydown', handleKeyDown);
      if (!dialogStack.length) document.body.style.overflow = previousOverflow;
      if (wasTop && previousFocus?.isConnected) {
        previousFocus.focus();
      }
    };
  }, [open, initialFocusRef]);

  return panelRef;
}
