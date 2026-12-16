create or replace view view_gjennomforing_kompakt as
select gjennomforing.id,
       gjennomforing.gjennomforing_type,
       gjennomforing.lopenummer,
       gjennomforing.navn,
       gjennomforing.start_dato,
       gjennomforing.slutt_dato,
       gjennomforing.status,
       gjennomforing.avbrutt_aarsaker,
       gjennomforing.avbrutt_forklaring,
       gjennomforing.publisert,
       gjennomforing.avtale_id,
       gjennomforing.fts,
       tiltakstype.id               as tiltakstype_id,
       tiltakstype.navn             as tiltakstype_navn,
       tiltakstype.tiltakskode      as tiltakstype_tiltakskode,
       arrangor.id                  as arrangor_id,
       arrangor.organisasjonsnummer as arrangor_organisasjonsnummer,
       arrangor.navn                as arrangor_navn,
       nav_enheter_json,
       ansvarlig_enhet.enhetsnummer             as ansvarlig_enhet_enhetsnummer,
       ansvarlig_enhet.navn                     as ansvarlig_enhet_navn,
       ansvarlig_enhet.type                     as ansvarlig_enhet_type,
       ansvarlig_enhet_overordnet.enhetsnummer  as ansvarlig_enhet_overordnet_enhetsnummer,
       ansvarlig_enhet_overordnet.navn          as ansvarlig_enhet_overordnet_navn,
       ansvarlig_enhet_kodeverk.overordnet_enhet as ansvarlig_enhet_overordnet_gruppe_id,
       coalesce(ansvarlig_gruppe.navn, ansvarlig_enhet_overordnet.navn) as ansvarlig_enhet_overordnet_gruppe_navn,
       coalesce('GEOGRAFISK_ENHET' = any(ansvarlig_enhet_kodeverk.egenskaper), false) as ansvarlig_enhet_geografisk
from gjennomforing
         join tiltakstype on gjennomforing.tiltakstype_id = tiltakstype.id
         join arrangor on arrangor.id = gjennomforing.arrangor_id
         left join nav_enhet ansvarlig_enhet on ansvarlig_enhet.enhetsnummer = gjennomforing.ansvarlig_enhet
         left join nav_enhet_kodeverk ansvarlig_enhet_kodeverk on ansvarlig_enhet_kodeverk.enhetsnummer = gjennomforing.ansvarlig_enhet
         left join nav_enhet_kodeverk ansvarlig_gruppe on ansvarlig_gruppe.enhetsnummer = ansvarlig_enhet_kodeverk.overordnet_enhet
         left join nav_enhet ansvarlig_enhet_overordnet
                   on ansvarlig_enhet_overordnet.enhetsnummer = ansvarlig_enhet_kodeverk.overordnet_enhet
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
                            where gjennomforing_id = gjennomforing.id) on true;
