import { atomWithStorage, createJSONStorage } from "jotai/utils";

// sessionStorage finnes ikke under SSR. Da bruker jotai initialValue.
const getSessionStorage = () => (typeof window === "undefined" ? undefined : window.sessionStorage);

/** Atom som lagres i sessionStorage og lever til nettleserfanen lukkes. */
export function sessionAtom<T>(key: string, initialValue: T) {
  return atomWithStorage<T>(key, initialValue, createJSONStorage<T>(getSessionStorage), {
    getOnInit: true,
  });
}
