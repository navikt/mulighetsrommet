import { atomWithStorage, createJSONStorage } from "jotai/utils";

type StringStorage = Pick<Storage, "getItem" | "setItem" | "removeItem">;

// sessionStorage finnes ikke under SSR. Da gir getItem null, og jotai bruker initialValue.
const serverStorage: StringStorage = {
  getItem: () => null,
  setItem: () => {},
  removeItem: () => {},
};

function getSessionStorage(): StringStorage {
  return typeof window === "undefined" ? serverStorage : window.sessionStorage;
}

/** Atom som lagres i sessionStorage og lever til nettleserfanen lukkes. */
export function sessionAtom<T>(key: string, initialValue: T) {
  return atomWithStorage<T>(key, initialValue, createJSONStorage<T>(getSessionStorage), {
    getOnInit: true,
  });
}
