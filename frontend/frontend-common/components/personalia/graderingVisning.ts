import { EarthIcon, EyeSlashIcon, ShieldLockIcon } from "@navikt/aksel-icons";
import type { AkselColor } from "@navikt/ds-react/types/theme";
import type { DataElementPersonaliaGradering } from "../datadriven/types";

export interface GraderingVisning {
  Ikon: typeof ShieldLockIcon;
  label: string;
  color: AkselColor;
}

export function graderingVisning(
  gradering: `${DataElementPersonaliaGradering}` | "UGRADERT" | null,
): GraderingVisning | null {
  switch (gradering) {
    case "STRENGT_FORTROLIG_ADRESSE":
      return { Ikon: ShieldLockIcon, label: "Strengt fortrolig adresse", color: "warning" };
    case "STRENGT_FORTROLIG_UTLAND":
      return { Ikon: ShieldLockIcon, label: "Strengt fortrolig utland", color: "warning" };
    case "FORTROLIG_ADRESSE":
      return { Ikon: ShieldLockIcon, label: "Fortrolig adresse", color: "warning" };
    case "SKJERMING":
      return { Ikon: EyeSlashIcon, label: "Skjermet", color: "warning" };
    case "GEOGRAFISK":
      return {
        Ikon: EarthIcon,
        label: "Du har ikke tilgang til brukerens geografiske område",
        color: "warning",
      };
    case "UGRADERT":
    case null:
      return null;
  }
}
