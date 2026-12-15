create or replace view view_utbetaling_dto as
select utbetaling.id,
       utbetaling.gjennomforing_id,
       utbetaling.periode,
       utbetaling.status,
       utbetaling.valuta,
       utbetaling.belop_beregnet,
       utbetaling.tilskuddstype,
       utbetaling.innsendt_av_arrangor_tidspunkt,
       utbetaling.utbetales_tidligst_tidspunkt,
       utbetaling.kontonummer,
       utbetaling.betalingsreferanse_kid,
       utbetaling.betalingsreferanse_melding,
       utbetaling.iban,
       utbetaling.bic,
       utbetaling.bank_land_kode,
       utbetaling.bank_navn,
       utbetaling.journalpost_id,
       utbetaling.kommentar,
       utbetaling.kommentar_avvik,
       utbetaling.begrunnelse_mindre_betalt,
       utbetaling.avbrutt_begrunnelse,
       utbetaling.korreksjon_gjelder_utbetaling_id,
       utbetaling.korreksjon_begrunnelse,
       utbetaling.created_at,
       utbetaling_avbrytelse.totrinnskontroll_id as utbetaling_avbrytelse_totrinnskontroll_id,
       blokkeringer,
       case
           when utbetaling.status = 'GENERERT' and cardinality(blokkeringer) > 0 then 'BLOKKERT_FOR_INNSENDING'
           when utbetaling.status = 'GENERERT' then 'VENTER_PA_ARRANGOR'
           when utbetaling.status = 'TIL_BEHANDLING' then 'KLAR_TIL_BEHANDLING'
           when utbetaling.status = 'TIL_GODKJENNING' then 'TIL_GODKJENNING'
           when utbetaling.status = 'RETURNERT' then 'RETURNERT'
           when utbetaling.status = 'FERDIG_BEHANDLET' then 'OVERFORT_TIL_UTBETALING'
           when utbetaling.status = 'DELVIS_UTBETALT' then 'DELVIS_UTBETALT'
           when utbetaling.status = 'UTBETALT' then 'UTBETALT'
           when utbetaling.status = 'TIL_AVBRYTELSE' then 'TIL_AVBRYTELSE'
           when utbetaling.status = 'AVBRUTT' and avbrytelse.status = 'GODKJENT' then 'AVBRUTT_AV_NAV'
           when utbetaling.status = 'AVBRUTT' then 'AVBRUTT_AV_ARRANGOR'
       end as status_type,
       case
           when utbetaling.korreksjon_gjelder_utbetaling_id is not null then 'KORRIGERING'
           when utbetaling.tilskuddstype = 'TILTAK_INVESTERINGER' then 'INVESTERING'
           else 'INNSENDING'
       end as utbetaling_type,
       case
           when utbetaling.status in ('FERDIG_BEHANDLET', 'DELVIS_UTBETALT', 'UTBETALT')
               then coalesce(linjer.sum_belop, 0)
       end as belop_utbetalt,
       coalesce(kostnadssteder.kostnadssteder_json, '[]') as kostnadssteder_json
from utbetaling
         left join utbetaling_avbrytelse on utbetaling.id = utbetaling_avbrytelse.utbetaling_id
         left join totrinnskontroll avbrytelse on avbrytelse.id = utbetaling_avbrytelse.totrinnskontroll_id
         left join lateral (select coalesce(array_agg(blokkering), '{}') as blokkeringer
                            from utbetaling_blokkering
                            where utbetaling_id = utbetaling.id) blokkeringer on true
         left join lateral (select sum(utbetaling_linje.belop) as sum_belop
                            from utbetaling_linje
                            where utbetaling_linje.utbetaling_id = utbetaling.id) linjer on true
         left join lateral (select jsonb_agg(jsonb_build_object(
                                           'enhetsnummer', kostnadssted.enhetsnummer,
                                           'navn', kostnadssted.navn
                                   ) order by kostnadssted.navn, kostnadssted.enhetsnummer) as kostnadssteder_json
                            from (select distinct nav_enhet.enhetsnummer, nav_enhet.navn
                                  from utbetaling_linje
                                           join tilsagn on tilsagn.id = utbetaling_linje.tilsagn_id
                                           join nav_enhet on nav_enhet.enhetsnummer = tilsagn.kostnadssted
                                  where utbetaling_linje.utbetaling_id = utbetaling.id) kostnadssted) kostnadssteder on true;
