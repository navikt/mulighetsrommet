import { EarthIcon, EyeSlashIcon, ShieldLockIcon } from "@navikt/aksel-icons";
import { describe, expect, it } from "vitest";
import { graderingVisning } from "./graderingVisning";
import { DataElementPersonaliaGradering } from "../datadriven/types";

describe("graderingVisning", () => {
  it.each([
    {
      gradering: DataElementPersonaliaGradering.STRENGT_FORTROLIG_ADRESSE,
      Ikon: ShieldLockIcon,
      label: "Strengt fortrolig adresse",
    },
    {
      gradering: DataElementPersonaliaGradering.STRENGT_FORTROLIG_UTLAND,
      Ikon: ShieldLockIcon,
      label: "Strengt fortrolig utland",
    },
    {
      gradering: DataElementPersonaliaGradering.FORTROLIG_ADRESSE,
      Ikon: ShieldLockIcon,
      label: "Fortrolig adresse",
    },
    {
      gradering: DataElementPersonaliaGradering.SKJERMING,
      Ikon: EyeSlashIcon,
      label: "Skjermet",
    },
    {
      gradering: DataElementPersonaliaGradering.GEOGRAFISK,
      Ikon: EarthIcon,
      label: "Du har ikke tilgang til brukerens geografiske område",
    },
  ])("maps $gradering", ({ gradering, Ikon, label }) => {
    expect(graderingVisning(gradering)).toEqual({ Ikon, label, color: "warning" });
  });

  it.each([null, "UGRADERT"] as const)("returns null for %s", (gradering) => {
    expect(graderingVisning(gradering)).toBeNull();
  });
});
