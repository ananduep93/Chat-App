import { useSyncExternalStore, useRef } from "react";

/** A tiny shared state holder that React screens can follow. */
export function createStore(initial) {
  let state = initial;
  const subs = new Set();
  return {
    get: () => state,
    set(next) {
      const value = typeof next === "function" ? next(state) : next;
      if (Object.is(value, state)) return;
      state = value;
      subs.forEach((f) => f());
    },
    patch(part) { this.set({ ...state, ...part }); },
    subscribe(f) { subs.add(f); return () => subs.delete(f); },
  };
}

function shallowEqual(a, b) {
  if (Object.is(a, b)) return true;
  if (!a || !b || typeof a !== "object" || typeof b !== "object") return false;
  const ka = Object.keys(a), kb = Object.keys(b);
  if (ka.length !== kb.length) return false;
  return ka.every((k) => Object.is(a[k], b[k]));
}

export function useStore(store, selector = (s) => s) {
  const last = useRef();
  return useSyncExternalStore(store.subscribe, () => {
    const v = selector(store.get());
    if (last.current !== undefined && shallowEqual(last.current, v)) return last.current;
    last.current = v;
    return v;
  });
}
