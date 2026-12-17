create or replace view view_tilsagn as
select tilsagn.id,
       tilsagn.valuta,
       tilsagn.belop_brukt,
       tilsagn.belop_beregnet,
       tilsagn.periode,
       tilsagn.lopenummer,
       tilsagn.bestillingsnummer,
       tilsagn.bestilling_status,
       tilsagn.kostnadssted,
       tilsagn.kommentar,
       tilsagn.beskrivelse,
       tilsagn.status,
       tilsagn.tilsagn_type,
       tilsagn.beregning_type,
       tilsagn.beregning_sats,
       tilsagn.beregning_antall_plasser,
       tilsagn.beregning_antall_timer_oppfolging_per_deltaker,
       tilsagn.beregning_prisbetingelser,
       tilsagn.beregning_stengte_perioder,
       tilsagn.created_at,
       tilsagn.bekreftelsesbrev_journalpost_id,
       tilsagn.bekreftelsesbrev_altinn_correspondence_id,
       tilsagn.fts,
       gjennomforing.id                  as gjennomforing_id,
       gjennomforing.lopenummer          as gjennomforing_lopenummer,
       gjennomforing.navn                as gjennomforing_navn,
       nav_enhet.navn                    as kostnadssted_navn,
       kodeverk.overordnet_enhet         as kostnadssted_overordnet_enhet,
       nav_enhet.type                    as kostnadssted_type,
       nav_enhet.status                  as kostnadssted_status,
       arrangor.id                       as arrangor_id,
       arrangor.organisasjonsnummer      as arrangor_organisasjonsnummer,
       arrangor.navn                     as arrangor_navn,
       arrangor.slettet_dato is not null as arrangor_slettet,
       tiltakstype.tiltakskode           as tiltakskode,
       tiltakstype.navn                  as tiltakstype_navn,
       deltakere,
       gjennomforing.gjennomforing_type  as gjennomforing_type
from tilsagn
         inner join nav_enhet on nav_enhet.enhetsnummer = tilsagn.kostnadssted
         left join nav_enhet_kodeverk kodeverk on kodeverk.enhetsnummer = tilsagn.kostnadssted
         inner join gjennomforing on gjennomforing.id = tilsagn.gjennomforing_id
         inner join arrangor on arrangor.id = gjennomforing.arrangor_id
         inner join tiltakstype on tiltakstype.id = gjennomforing.tiltakstype_id
         left join lateral (
             select coalesce(
                 jsonb_agg(
                     jsonb_build_object(
                         'deltakerId', td.deltaker_id,
                         'startDato', d.start_dato,
                         'sluttDato', d.slutt_dato,
                         'innholdAnnet', td.innhold_annet,
                         'status', d.status_type
                     )
                 ),
                 '[]'::jsonb
             ) as deltakere
             from tilsagn_deltaker td
             inner join deltaker d on d.id = td.deltaker_id
             where td.tilsagn_id = tilsagn.id
         ) deltakere on true;
