create table nav_enhet_kodeverk (
    enhetsnummer text primary key check (enhetsnummer ~ '^\d{4}$'),
    overordnet_enhet text references nav_enhet_kodeverk(enhetsnummer) on delete restrict deferrable initially deferred,
    navn text not null,
    egenskaper text[] not null default '{}'::text[],
    created_at timestamp not null default current_timestamp,
    updated_at timestamp not null default current_timestamp,
    check (egenskaper <@ array['TILGJENGELIG_I_MODIA', 'KOSTNADSSTED', 'GEOGRAFISK_ENHET']::text[]),
    check (array_position(egenskaper, null) is null),
    check (coalesce(array_ndims(egenskaper), 1) = 1),
    check (enhetsnummer <> '9999' or
           (overordnet_enhet is null and cardinality(egenskaper) = 0)),
    check (overordnet_enhet is null or overordnet_enhet <> enhetsnummer)
);

create index nav_enhet_kodeverk_overordnet_enhet_idx on nav_enhet_kodeverk(overordnet_enhet);

create function nav_enhet_kodeverk_updated_at() returns trigger language plpgsql as $$
begin
    new.updated_at = current_timestamp;
    return new;
end;
$$;

create trigger nav_enhet_kodeverk_updated_at before update on nav_enhet_kodeverk
    for each row execute function nav_enhet_kodeverk_updated_at();
