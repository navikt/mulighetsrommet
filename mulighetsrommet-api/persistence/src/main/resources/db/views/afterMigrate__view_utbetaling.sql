create or replace view view_utbetaling as
select utbetaling.id,
       utbetaling.beregning_type,
       utbetaling.utbetales_tidligst_tidspunkt,
       utbetaling.kontonummer,
       utbetaling.betalingsreferanse_kid,
       utbetaling.betalingsreferanse_melding,
       utbetaling.iban,
       utbetaling.bic,
       utbetaling.bank_land_kode,
       utbetaling.bank_navn,
       utbetaling.journalpost_id,
       utbetaling.created_at,
       utbetaling.updated_at,
       utbetaling.begrunnelse_mindre_betalt,
       utbetaling.periode,
       utbetaling.tilskuddstype,
       utbetaling.status,
       utbetaling.belop_beregnet,
       utbetaling.valuta,
       utbetaling.avbrutt_begrunnelse,
       utbetaling.avbrutt_tidspunkt,
       utbetaling.kommentar,
       utbetaling.kommentar_til_arrangor,
       utbetaling.korreksjon_gjelder_utbetaling_id,
       utbetaling.korreksjon_begrunnelse,
       utbetaling.innsendt_av_arrangor_tidspunkt,
       utbetaling_avbrytelse.totrinnskontroll_id as utbetaling_avbrytelse_totrinnskontroll_id,
       utbetaling_avbrytelse.returnert as utbetaling_avbrytelse_returnert,
       blokkeringer,
       gjennomforing.id                  as gjennomforing_id,
       gjennomforing.lopenummer          as gjennomforing_lopenummer,
       arrangor.id                       as arrangor_id,
       arrangor.organisasjonsnummer      as arrangor_organisasjonsnummer,
       arrangor.navn                     as arrangor_navn,
       arrangor.slettet_dato is not null as arrangor_slettet,
       tiltakstype.navn                  as tiltakstype_navn,
       tiltakstype.id                    as tiltakstype_id,
       tiltakstype.tiltakskode,
       gjennomforing.gjennomforing_type  as gjennomforing_type,
       array(select tilsagn_id
             from utbetaling_tilsagn_innsending
             where utbetaling_id = utbetaling.id) as valgt_tilsagn_innsending
from utbetaling
         inner join gjennomforing on gjennomforing.id = utbetaling.gjennomforing_id
         inner join arrangor on gjennomforing.arrangor_id = arrangor.id
         inner join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
         left join utbetaling_avbrytelse on utbetaling.id = utbetaling_avbrytelse.utbetaling_id
         left join lateral (select coalesce(array_agg(blokkering), '{}') as blokkeringer
                            from utbetaling_blokkering
                            where utbetaling_id = utbetaling.id) blokkeringer on true;
