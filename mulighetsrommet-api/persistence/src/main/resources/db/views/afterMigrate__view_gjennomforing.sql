create or replace view view_gjennomforing as
select gjennomforing.id,
       gjennomforing.gjennomforing_type,
       gjennomforing.lopenummer,
       gjennomforing.arena_tiltaksnummer,
       gjennomforing.arena_ansvarlig_enhet as arena_nav_enhet_enhetsnummer,
       gjennomforing.navn,
       gjennomforing.start_dato,
       gjennomforing.slutt_dato,
       gjennomforing.status,
       gjennomforing.avbrutt_aarsaker,
       gjennomforing.avbrutt_forklaring,
       gjennomforing.deltidsprosent,
       gjennomforing.antall_plasser,
       gjennomforing.fts,
       gjennomforing.created_at            as opprettet_tidspunkt,
       gjennomforing.updated_at            as oppdatert_tidspunkt,
       gjennomforing.apent_for_pamelding,
       gjennomforing.oppstart,
       gjennomforing.pamelding_type,
       gjennomforing.beskrivelse,
       gjennomforing.faneinnhold,
       gjennomforing.estimert_ventetid_verdi,
       gjennomforing.estimert_ventetid_enhet,
       gjennomforing.oppmote_sted,
       gjennomforing.publisert,
       gjennomforing.tilgjengelig_for_arrangor_dato,
       gjennomforing.avtale_id,
       ansvarlig_enhet.enhetsnummer        as ansvarlig_enhet_enhetsnummer,
       ansvarlig_enhet.navn                as ansvarlig_enhet_navn,
       prismodell.id                       as prismodell_id,
       prismodell.valuta                   as prismodell_valuta,
        prismodell.prismodell_type          as prismodell_type,
        prismodell.prisbetingelser          as prismodell_prisbetingelser,
        prismodell.satser                   as prismodell_satser,
        prismodell.totalbelop               as prismodell_totalbelop,
       prismodell.tilskudd                 as prismodell_tilskudd,
       tiltakstype.id                      as tiltakstype_id,
       tiltakstype.navn                    as tiltakstype_navn,
       tiltakstype.tiltakskode             as tiltakstype_tiltakskode,
       gjennomforing.artskontokode,
       arrangor.id                         as arrangor_id,
       arrangor.organisasjonsnummer        as arrangor_organisasjonsnummer,
       arrangor.navn                       as arrangor_navn,
       arrangor.slettet_dato is not null   as arrangor_slettet,
       administratorer_json,
       nav_enheter_json,
       stengt_perioder_json
from gjennomforing
         join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
         join arrangor on arrangor.id = gjennomforing.arrangor_id
         left join prismodell on prismodell.id = gjennomforing.prismodell_id
         left join nav_enhet ansvarlig_enhet on ansvarlig_enhet.enhetsnummer = gjennomforing.ansvarlig_enhet
         left join lateral (select jsonb_agg(
                                           jsonb_build_object(
                                                   'enhetsnummer', gjennomforing_enhet.enhetsnummer,
                                                    'navn', coalesce(kodeverk.navn, norg.navn),
                                                    'utilgjengelig', kodeverk.enhetsnummer is null,
                                                   'egenskaper', coalesce(kodeverk.egenskaper, '{}'::text[]),
                                                    'overordnetEnhet', case when kodeverk.enhetsnummer is null then norg.overordnet_enhet else kodeverk.overordnet_enhet end
                                           )
                                   ) as nav_enheter_json
                            from gjennomforing_nav_enhet gjennomforing_enhet
                                      left join nav_enhet_kodeverk kodeverk on kodeverk.enhetsnummer = gjennomforing_enhet.enhetsnummer
                                      left join nav_enhet norg on norg.enhetsnummer = gjennomforing_enhet.enhetsnummer
                            where gjennomforing_id = gjennomforing.id) on true
         left join lateral (select jsonb_agg(
                                           jsonb_build_object(
                                                   'navIdent', ansatt.nav_ident,
                                                   'navn', concat(ansatt.fornavn, ' ', ansatt.etternavn)
                                           )
                                   ) as administratorer_json
                            from gjennomforing_administrator administrator
                                     join nav_ansatt ansatt on ansatt.nav_ident = administrator.nav_ident
                            where administrator.gjennomforing_id = gjennomforing.id) on true
         left join lateral (select json_agg(
                                           json_build_object(
                                                   'id', id,
                                                   'start', lower(periode),
                                                   'slutt', date(upper(periode) - interval '1 day'),
                                                   'beskrivelse', beskrivelse
                                           ) order by periode
                                   ) as stengt_perioder_json
                            from gjennomforing_stengt_hos_arrangor
                            where gjennomforing_id = gjennomforing.id) on true
