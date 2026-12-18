create table ekspertbistand_deltakelse
(
    deltakelse_id       uuid primary key,
    norsk_ident         text        not null,
    organisasjonsnummer text        not null,
    start_dato          date        not null,
    slutt_dato          date        not null,
    status              text        not null,
    opprettet_tidspunkt timestamptz not null,
    oppdatert_tidspunkt timestamptz not null
);

create index ekspertbistand_deltakelse_norsk_ident_idx on ekspertbistand_deltakelse (norsk_ident);
