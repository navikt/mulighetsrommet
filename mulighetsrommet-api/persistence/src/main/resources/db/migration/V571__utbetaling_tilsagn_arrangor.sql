drop view if exists view_utbetaling;
drop view if exists view_arrangorflate_utbetaling;

create table utbetaling_tilsagn_innsending
(
    utbetaling_id uuid not null references utbetaling (id) on delete cascade,
    tilsagn_id    uuid not null references tilsagn (id),
    primary key (utbetaling_id, tilsagn_id)
);

create index utbetaling_tilsagn_innsending_tilsagn_id_idx on utbetaling_tilsagn_innsending (tilsagn_id);
