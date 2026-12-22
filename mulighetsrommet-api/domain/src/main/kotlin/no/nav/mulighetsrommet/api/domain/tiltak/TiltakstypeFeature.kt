package no.nav.mulighetsrommet.api.domain.tiltak

enum class TiltakstypeFeature {
    /**
     * Styrer om gjennomføringer vises i Tiltaksadministrasjon
     */
    VISES_I_TILTAKSADMINISTRASJON,

    /**
     * Styrer hvilke tiltak (typer og gjennomføringer) som vises i Modia.
     */
    VISES_I_MODIA,

    /**
     * Tiltakstypen ble tidligere forvaltet i Arena.
     * Vi publiserer fortsatt gjennomføringer til Arena, men oppdaterer bare Arena-metadata fra innkommende hendelser.
     */
    MIGRERT,

    /**
     * Kan fortsatt redigeres, men ikke opprettes nye.
     */
    UTFASET,
}
