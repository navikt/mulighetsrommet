drop view if exists view_utbetaling;
drop view if exists view_arrangorflate_utbetaling;

alter table utbetaling
    add column kommentar_til_arrangor text;
