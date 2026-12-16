import { atomWithStorage, createJSONStorage } from "jotai/utils";

/** Atom som lagres i sessionStorage og lever til nettleserfanen lukkes. */
export function sessionAtom<T>(key: string, initialValue: T) {
  return atomWithStorage<T>(
    key,
    initialValue,
    createJSONStorage<T>(() => sessionStorage),
    { getOnInit: true },
  );
}
