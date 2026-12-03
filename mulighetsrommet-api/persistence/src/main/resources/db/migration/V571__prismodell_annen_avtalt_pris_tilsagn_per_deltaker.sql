drop view if exists view_avtale;
drop view if exists view_gjennomforing;
drop view if exists view_arrangorflate_tiltak;

insert into prismodell_type (value)
values ('ANNEN_AVTALT_PRIS_TILSAGN_PER_DELTAKER');

update prismodell
set prismodell_type = 'ANNEN_AVTALT_PRIS_TILSAGN_PER_DELTAKER'
where prismodell_type = 'ANNEN_AVTALT_PRIS'
  and tilsagn_per_deltaker;

alter table prismodell
    drop column tilsagn_per_deltaker;
